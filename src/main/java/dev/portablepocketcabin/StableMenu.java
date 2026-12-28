package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.*;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import java.util.*;
import static dev.portablepocketcabin.StableState.*;

final class StableMenu extends ChestMenu {
	static final MenuType<ChestMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("stable"),
		new ExtendedMenuType<>((id,inventory,cabin)->new StableMenu(id,inventory,cabin,false,0),UUIDUtil.STREAM_CODEC));
	static void register(){}
	static boolean open(ServerPlayer user,UUID cabin,boolean outside,int index){
		var c=CabinRegistry.get(user.level().getServer()).find(cabin).orElse(null);
		if(!(outside?Stable.atPost(user,c):Livestock.allowed(user,c)) || !user.containerMenu.getCarried().isEmpty() || index<0 || index>=13)return false;
		return user.openMenu(new ExtendedMenuProvider<UUID>(){
			public UUID getScreenOpeningData(ServerPlayer player){return cabin;}
			public Component getDisplayName(){return Component.literal("Stable • Mounts");}
			public ChestMenu createMenu(int id,Inventory inventory,Player player){return new StableMenu(id,inventory,cabin,outside,index);}
		}).isPresent();
	}
	private final ServerPlayer player;
	private final UUID cabin;
	static boolean open(ServerPlayer user,UUID cabin,boolean outside){return open(user,cabin,outside,0);}
	private int selected,partner=-1,confirm=-1,ticks;
	private StableState shown;
	private final boolean outside;
	private StableMenu(int id,Inventory inventory,UUID cabin,boolean outside,int index){
		super(TYPE,id,inventory,new SimpleContainer(54),6);
		this.cabin=cabin;this.outside=outside;
		player=inventory.player instanceof ServerPlayer server?server:null;
		selected=index;
		if(player!=null)refresh();
	}
	private CabinRecord record(){return CabinRegistry.get(player.level().getServer()).find(cabin).orElse(null);}
	@Override public boolean stillValid(Player user){return player==null || player==user && (outside?Stable.atPost(player,record()):Livestock.allowed(player,record()));}
	@Override public ItemStack quickMoveStack(Player user,int slot){return ItemStack.EMPTY;}
	@Override public void broadcastChanges(){
		if(player!=null && ++ticks%20==0 && stillValid(player))refresh();
		super.broadcastChanges();
	}
	private void icon(int slot,Item item,String label,String... details){
		var stack=new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME,Component.literal(confirm==slot?"Confirm "+label:label));
		stack.set(DataComponents.LORE,new ItemLore(Arrays.stream(details).map(s->(Component)Component.literal(s)).toList()));
		if(slot==selected || slot==confirm || label.endsWith(" • on"))stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
		getContainer().setItem(slot,stack);
	}
	private net.minecraft.server.level.ServerLevel pocket(){
		return player.level().getServer().getLevel(PocketDimension.LEVEL_KEY);
	}
	private void refresh(){
		var c=record();
		var s=of(c);
		if(!s.equals(shown)){confirm=-1;partner=-1;}
		shown=s;
		getContainer().clearContent();
		for(int i=0;i<13;i++){
			int w=wing(i);
			if(i-first(w)>=s.capacity(w))continue;
			var r=s.at(i);
			if(r==null){icon(i,Items.OAK_FENCE,StableRoom.NAMES[w]+" • "+(i+1),"Vacant");continue;}
			var a=Stable.loaded(pocket(),r);
			String status=r.away()?a!=null && a.isVehicle()?"Being ridden":"Outside":"Stabled";
			if(a==null){icon(i,Items.COMPASS,r.name(),status+" • unloaded","Stall reserved");continue;}
			var gear=a.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.SADDLE);
			var armour=a.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.BODY);
			icon(i,Items.SADDLE,r.name()+" • "+status,a.getType().getDescription().getString()+" • "+a.blockPosition().toShortString(),
				"Health "+(int)a.getHealth()+"/"+(int)a.getMaxHealth()+" • "+MountCare.mood(a)+"% happy",
				"Speed "+Math.round(a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*1000)/1000.0+
				" • Jump "+Math.round(a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH)*100)/100.0,
				(gear.isEmpty()?"No saddle":gear.getHoverName().getString())+" • "+(armour.isEmpty()?"No armour":armour.getHoverName().getString()),
				"Bond "+MountCare.bond(a)+"/5 • "+MountCare.points(a,"distance")+" m trained",
				MountCare.meal(a)<0?"No active feed":MountCare.MEALS[MountCare.meal(a)]+" • "+MountCare.points(a,"time")+" s riding left");
		}
		var r=s.at(selected);
		var a=Stable.loaded(pocket(),r);
		if(outside){
			var candidate=Stable.candidate(player);
			icon(18,Items.LEAD,"Stable mount",candidate==null?"Ride or lead a mount here":candidate.getName().getString());
			if(r!=null && !r.away())icon(20,Items.SADDLE,"Bring out "+r.name(),"Your stall stays reserved.");
			if(r!=null && r.away())icon(26,Items.SHEARS,"Release reservation","The animal stays outside. Click twice.");
			return;
		}
		if(s.level()<5)icon(45,Items.HAY_BLOCK,"Build stall "+(s.level()+1),"Stable Book • 5×5 cabin • owner only",
			"32 oak planks, 8 iron ingots, 8 hay bales","Confirm twice • uses central storage");
		if(s.level()==0)return;
		for(int w=1;w<=3;w++)if(s.capacity(w)==0)
			icon(45+w,w==1?Items.PRISMARINE:w==2?Items.MAGMA_BLOCK:Items.LEAD,"Build "+StableRoom.NAMES[w],
				"32 oak planks and 8 iron ingots",w==1?"8 prismarine":w==2?"8 magma blocks and 1 stored lava":"8 hay bales");
		if(s.level()==5)icon(49,Items.WHEAT,"Automatic care"+(s.care()?" • on":" • off"),"Requires Feeding Automation Book","Uses wheat, pufferfish or warped fungus");
		icon(53,Items.COMPASS,"West wing • shroomlight door","Outside, use the outer front post on the mailbox side.","Ride or lead your mount to it.");
		if(a==null || r.away() || !MountCare.owner(a,player))return;
		icon(18,Items.BRUSH,"Groom "+r.name(),"Requires a brush in inventory","Five minute cooldown");
		icon(19,Items.WHEAT,"Feed from storage","Wheat, pufferfish or warped fungus","Rest "+MountCare.points(a,"rest")+" s");
		if(s.level()>=2)icon(20,Items.GOLDEN_CARROT,partner<0?"Select first parent":"Breed with stall "+(partner+1),
			"Choose another stall, then click here again.","70% happiness, 2 golden carrots and a free stall");
		if(MountCargo.capacity(a)>0)icon(21,MountCargo.BAGS,MountCargo.has(a)?"Open saddlebags":"Equip saddlebags from storage",
			MountCargo.capacity(a)+" extra slots • stand near your mount to open");
		if(a instanceof net.minecraft.world.entity.animal.equine.Llama)
			icon(22,Items.LEAD,"Join caravan"+(MountCare.flag(a,"caravan")?" • on":" • off"),"Follow your ridden llama when nearby.");
		if(a instanceof net.minecraft.world.entity.animal.equine.Donkey){
			icon(22,Items.HOPPER,"Gather nearby items"+(MountCare.flag(a,"pickup")?" • on":" • off"),"Requires saddlebags");
			icon(23,Items.CHEST,"Unload on return"+(MountCare.flag(a,"unload")?" • on":" • off"),"Requires bond 5 and saddlebags");
		}
		if(s.level()>=4)icon(24,Items.TARGET,"Training drill","1 apple • 5 minute cooldown","+250 m and 3 jumps");
		for(int i=0;i<7;i++)if(MountCare.skeleton(a)==(i==6))
			icon(27+i,MountCare.FOOD.get(i),MountCare.MEALS[i],MountCare.EFFECTS[i],"One bonus at a time • only counts riding time");
		if(!(a instanceof net.minecraft.world.entity.animal.equine.Llama)){
			icon(36,Items.SADDLE,"Saddle","Equip from storage or return current saddle");
			icon(37,MountCargo.RACING,"Racing saddle","+8% speed • requires empty saddle slot");
			icon(38,MountCargo.TRAIL,"Trail saddle","15% less fall damage • requires empty saddle slot");
		}
	}
	@Override public void clicked(int slot,int button,ContainerInput input,Player user){
		if(player==null || user.containerMenu!=this || !stillValid(user) || input!=ContainerInput.PICKUP || button!=0
			|| slot<0 || slot>=54 || getSlot(slot).getItem().isEmpty() || !getCarried().isEmpty())return;
		var c=record();var s=of(c);
		boolean confirmed=confirm==slot;confirm=-1;
		if(s.equals(shown)){
			if(slot<13)selected=slot;
			else if(!confirmed && (slot==26 || slot>=45 && slot<=48))confirm=slot;
			else if(!act(c,s,slot))Livestock.tell(player,"Check ownership, supplies, room capacity and readiness.");
		}
		if(user.containerMenu==this)refresh();
	}
	private boolean act(CabinRecord c,StableState s,int slot){
		var r=s.at(selected);
		var a=Stable.loaded(pocket(),r);
		var storage=c.upgrades().storage();
		if(outside){
			if(slot==18){Stable.store(player,c,Stable.candidate(player));return true;}
			if(slot==20 && r!=null && a!=null && MountCare.owner(a,player)){Stable.retrieve(player,c,selected);return true;}
			if(slot==26 && r!=null && r.away() && (player.getUUID().equals(c.owner()) || a!=null && MountCare.owner(a,player))){
				Stable.save(player.level(),c,s.replace(selected,null),storage);return true;
			}
			return false;
		}
		if(slot>=45 && slot<=48)return StableRoom.buy(player,c,slot-45);
		if(slot==49 && s.level()==5 && c.owner().equals(player.getUUID()) && storage.automation().unlocked().contains("FARM_FEEDING")){
			Stable.save(pocket(),c,new StableState(s.level(),s.wings(),!s.care(),s.stalls()),storage);return true;
		}
		if(a==null || !MountCare.owner(a,player) || r.away() || !a.isAlive())return false;
		if(slot==18){
			for(int i=0;i<player.getInventory().getContainerSize();i++)
				if(player.getInventory().getItem(i).is(Items.BRUSH))return MountCare.groom(a);
			return false;
		}
		if(slot==20){
			if(partner<0){partner=selected;return true;}
			int old=partner;partner=-1;return MountCare.breed(player,c,old,selected);
		}
		if(slot==21 && MountCargo.has(a))return MountCargo.open(player,a);
		if(slot==22 || slot==23){
			var d=MountCare.data(a).copy();String key=a instanceof net.minecraft.world.entity.animal.equine.Llama?"caravan":slot==22?"pickup":"unload";
			d.putBoolean(key,!MountCare.flag(a,key));a.setAttached(MountCare.DATA,d);return true;
		}
		var saddle=net.minecraft.world.entity.EquipmentSlot.SADDLE;
		if(slot==36 && !a.getItemBySlot(saddle).isEmpty()){
			var next=RoomJobs.put(storage,a.getItemBySlot(saddle));
			if(next==null)return false;
			a.setItemSlot(saddle,ItemStack.EMPTY);
			Stable.save(pocket(),c,s,next);return true;
		}
		if(slot>=36 && (a.isBaby() || !a.getItemBySlot(saddle).isEmpty()))return false;
		if(slot==24 && MountCare.data(a).getLongOr("drill",0)>Livestock.clock(pocket()))return false;
		if(slot==19 && (MountCare.skeleton(a) || MountCare.points(a,"rest")>0) || slot>=27 && slot<=33 && MountCare.meal(a)>=0)return false;
		Item item=switch(slot){
			case 19->Stable.group(a)==1?Items.PUFFERFISH:Stable.group(a)==2?Items.WARPED_FUNGUS:Items.WHEAT;
			case 21->MountCargo.BAGS;
			case 24->Items.APPLE;
			case 36->Items.SADDLE;
			case 37->MountCargo.RACING;
			case 38->MountCargo.TRAIL;
			default->MountCare.FOOD.get(slot-27);
		};
		var paid=AlchemicalGarden.pay(storage,List.of(new AlchemicalGarden.Cost(item,1)));
		if(paid==null)return false;
		if(slot==21)MountCargo.equip(a);
		else if(slot==24){
			var d=MountCare.data(a).copy();
			d.putInt("distance",Math.min(20000,MountCare.points(a,"distance")+250));
			d.putInt("jumps",Math.min(150,MountCare.points(a,"jumps")+3));
			d.putLong("drill",Livestock.clock(pocket())+6000);a.setAttached(MountCare.DATA,d);
		}else if(slot>=36)a.setItemSlot(saddle,new ItemStack(item));
		else MountCare.feed(a,slot==19?-1:slot-27);
		Stable.save(pocket(),c,s,paid);return true;
	}
}
