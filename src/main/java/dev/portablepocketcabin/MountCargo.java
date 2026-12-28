package dev.portablepocketcabin;

import dev.portablepocketcabin.mixin.ItemTargetAccessor;
import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import java.util.*;

final class MountCargo {
	static final Item BAGS=Butchery.item("saddlebags",new Item.Properties().stacksTo(1));
	static final Item RACING=saddle("racing_saddle"), TRAIL=saddle("trail_saddle");
	private static Item saddle(String id){
		return Butchery.item(id,new Item.Properties().stacksTo(1)
			.component(DataComponents.EQUIPPABLE,net.minecraft.world.item.equipment.Equippable.saddle()));
	}
	private static final AttachmentType<List<ItemStack>> CONTENTS=AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("mount_bags"),ItemStack.OPTIONAL_CODEC.listOf(0,54));
	private static final AttachmentType<Bag> OPEN=AttachmentRegistry.create(PortablePocketCabin.id("open_bags"));
	static void register(){}
	static int capacity(Animal a){
		return a.getType()==EntityTypes.DONKEY?54:a.getType()==EntityTypes.MULE?36:a.getType()==EntityTypes.LLAMA?27:0;
	}
	static boolean has(Animal a){return a.getAttached(CONTENTS)!=null;}
	static boolean busy(Animal a){return a.getAttached(OPEN)!=null;}
	static void equip(Animal a){a.setAttached(CONTENTS,Collections.nCopies(capacity(a),ItemStack.EMPTY));}
	static InteractionResult interact(ServerPlayer p,Animal a,InteractionHand hand){
		if(!MountCare.owner(a,p) || p.isSpectator())return InteractionResult.PASS;
		var stack=p.getItemInHand(hand);
		if(stack.is(BAGS) && capacity(a)>0 && !has(a)){
			equip(a);stack.consume(1,p);
			return InteractionResult.SUCCESS_SERVER;
		}
		if(has(a) && p.isShiftKeyDown() && stack.isEmpty()){
			open(p,a);
			return InteractionResult.SUCCESS_SERVER;
		}
		return InteractionResult.PASS;
	}
	// Only one editable inventory exists per animal. Save every slot mutation, including shift-clicks.
	private static final class Bag extends SimpleContainer {
		final Animal mount;
		Bag(Animal a){
			super(capacity(a));
			var list=a.getAttached(CONTENTS);
			for(int i=0;i<list.size();i++)setItem(i,list.get(i).copy());
			mount=a;
		}
		@Override public void setChanged(){
			super.setChanged();
			if(mount==null || !mount.isAlive())return;
			var next=new ArrayList<ItemStack>();
			for(int i=0;i<getContainerSize();i++)next.add(getItem(i).copy());
			mount.setAttached(CONTENTS,List.copyOf(next));
		}
		@Override public boolean stillValid(Player p){
			return mount.isAlive() && mount.level()==p.level() && mount.distanceToSqr(p)<64 && mount.getAttached(OPEN)==this;
		}
		@Override public void stopOpen(net.minecraft.world.entity.ContainerUser user){
			if(mount.getAttached(OPEN)==this)mount.removeAttached(OPEN);
		}
	}
	static boolean open(ServerPlayer p,Animal a){
		if(!has(a) || busy(a) || !MountCare.owner(a,p) || a.distanceToSqr(p)>=64 || a.level()!=p.level())return false;
		var bag=new Bag(a);
		a.setAttached(OPEN,bag);
		var menu=p.openMenu(new SimpleMenuProvider((id,inv,user)->switch(capacity(a)){
			case 54->ChestMenu.sixRows(id,inv,bag);
			case 36->new ChestMenu(MenuType.GENERIC_9x4,id,inv,bag,4);
			default->ChestMenu.threeRows(id,inv,bag);
		},Component.literal(a.getName().getString()+" • Saddlebags")));
		if(menu.isEmpty())a.removeAttached(OPEN);
		return menu.isPresent();
	}
	static void collect(ServerPlayer p,Animal a){
		if(!has(a) || busy(a) || !MountCare.owner(a,p))return;
		var drops=p.level().getEntitiesOfClass(ItemEntity.class,a.getBoundingBox().inflate(2),drop->{
			var target=((ItemTargetAccessor)drop).ppcTarget();
			return !drop.hasPickUpDelay() && (target==null || target.equals(p.getUUID())) &&
				(drop.getOwner()==null || drop.getOwner()==p) && !ProductionPolicy.special(drop.getItem());
		});
		if(drops.isEmpty())return;
		var bag=new Bag(a);
		for(var item:drops){
			var left=bag.addItem(item.getItem().copy());
			if(left.isEmpty())item.discard();else item.setItem(left);
		}
		bag.setChanged();
	}
	static CabinStorageState unload(Animal a,CabinRecord c,ServerLevel level){
		var s=c.upgrades().storage();
		if(!has(a) || busy(a) || a.getType()!=EntityTypes.DONKEY || MountCare.bond(a)<5 ||
			!MountCare.flag(a,"unload") || !CabinAutomation.ready(level.getServer(),c))return s;
		var bag=new Bag(a);
		for(int i=0;i<capacity(a);i++){
			var stack=bag.getItem(i);
			if(stack.isEmpty() || s.automation().policy().held(s.automation(),stack,false)>0)continue;
			var next=RoomJobs.put(s,stack);
			if(next!=null){s=next;bag.setItem(i,ItemStack.EMPTY);}
		}
		return s;
	}
	static void drop(ServerLevel level,Animal a){
		if(!has(a))return;
		for(var stack:a.removeAttached(CONTENTS))if(!stack.isEmpty())a.spawnAtLocation(level,stack);
		a.spawnAtLocation(level,BAGS);
	}
}
