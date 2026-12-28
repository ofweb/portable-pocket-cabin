package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.*;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.equine.*;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

final class StableClientTest {
	static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
	static void click(ServerPlayer p,int... slots){
		for(int slot:slots)p.containerMenu.clicked(slot,0,ContainerInput.PICKUP,p);
	}
	static void checkBerth(ServerLevel level,CabinRecord c){
		var origin=StableRoom.origin(c,1);
		check(StableState.of(c).capacity(1)==2,"Two aquatic reservations");
		for(int x=0;x<=12;x++)for(int z=0;z<=12;z++)for(int y=0;y<3;y++){
			var pos=origin.offset(x,y,z);
			boolean pool=x>=1 && x<=7 && z%6!=0;
			check(StableRoom.inside(c,pos),"Berth outside stable footprint at "+pos);
			if(pool)check(level.getBlockState(pos).is(Blocks.WATER) && level.getFluidState(pos).isSource(),"Dry pool at "+pos);
			else check(level.getFluidState(pos).isEmpty(),"Leaking pool at "+pos);
		}
		for(int x:new int[]{-1,13})check(!StableRoom.inside(c,origin.offset(x,0,3)),"Wings must remain separate");
	}
	static void checkNautilus(ServerPlayer p,CabinRecord c){
		var level=p.level();
		var registry=CabinRegistry.get(level.getServer());
		var pocket=level.getServer().getLevel(PocketDimension.LEVEL_KEY);
		var mount=EntityTypes.NAUTILUS.create(level,EntitySpawnReason.COMMAND);
		mount.snapTo(-3.5,100,-3.5);
		mount.setTame(true,true);
		mount.setOwner(p);
		check(level.addFreshEntity(mount),"Spawn nautilus");
		var id=mount.getUUID();
		mount.setLeashedTo(p,true);
		int slot=StableState.first(1);
		var pool=StableRoom.stall(c,slot);
		// Leave the centre wet for wider mounts to exercise the full-body check.
		var dry=mount.getBbWidth()>1?pool.east():pool;
		pocket.setBlock(dry,Blocks.AIR.defaultBlockState(),CabinCorridorSnapshot.FLAGS);
		check(!Stable.store(p,c,mount) && mount.getLeashHolder()==p && level.getEntity(id)==mount,"Dry berth keeps lead and mount outside");
		pocket.setBlock(dry,Blocks.WATER.defaultBlockState(),CabinCorridorSnapshot.FLAGS);
		check(Stable.store(p,c,mount),"Store tamed nautilus");
		c=registry.find(c.uuid()).orElseThrow();
		var entry=StableState.of(c).at(slot);
		check(entry!=null && entry.id().equals(id) && !entry.away() && level.getEntity(id)==null,"Reserve first aquatic slot");
		check(!Stable.retrieve(p,c,slot) && pocket.getEntity(id)!=null,"No water outside keeps mount inside");
		var landing=ExteriorCabin.local(c.exterior().orElseThrow(),4,-8,0);
		for(var pos:BlockPos.betweenClosed(landing.offset(-2,0,-2),landing.offset(2,2,2)))
			level.setBlock(pos,Blocks.WATER.defaultBlockState(),CabinCorridorSnapshot.FLAGS);
		check(Stable.retrieve(p,c,slot),"Release into open water");
		var out=level.getEntity(id);
		check(out!=null && out.getType()==EntityTypes.NAUTILUS && level.getBlockState(out.blockPosition()).is(Blocks.WATER)
			&& pocket.getEntity(id)==null && StableState.of(registry.find(c.uuid()).orElseThrow()).at(slot).away(),
			"One released nautilus with its original identity and reserved berth");
	}
	static void run(ClientGameTestContext ctx,TestSingleplayerContext world,UUID id){
		world.getServer().runOnServer(server->{
			var r=CabinRegistry.get(server);
			var p=world.getConnection().getServerPlayer();
			p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
			var c=r.find(id).orElseThrow();
			PocketDimension.applyGeneralSpaceExpansion(p.level(),c,5);
			c=r.expandGeneralSpace(id,c.owner(),3,5,21);
			var supply=new ArrayList<>(List.of(new ItemStack(Items.IRON_INGOT,64),new ItemStack(Items.HAY_BLOCK,64),
				new ItemStack(Items.PRISMARINE,8),new ItemStack(Items.MAGMA_BLOCK,8),new ItemStack(MountCare.FOOD.get(1)),
				new ItemStack(Items.WHEAT),new ItemStack(Items.GOLDEN_CARROT,2),new ItemStack(MountCargo.RACING),new ItemStack(MountCargo.BAGS)));
			for(int i=0;i<4;i++)supply.add(new ItemStack(Items.OAK_PLANKS,64));
			var storage=new CabinStorageState(true,1,supply);
			c=r.updateUpgradeState(id,c.upgrades().withStorage(storage));
			check(!StableRoom.buy(p,c,0),"Book required");
			storage=storage.withAutomation(CabinAutomationState.EMPTY.install("STABLE").install(LiquidStorage.BOOK));
			storage=LiquidStorage.change(storage,LiquidStorage.find(new ItemStack(Items.LAVA_BUCKET)),1,false);
			r.updateUpgradeState(id,c.upgrades().withStorage(storage));
			check(AutomationMenu.open(p,id,AutomationMenu.GARDEN,Items.WHEAT),"Farm tab");
			check(p.containerMenu.clickMenuButton(p,AutomationMenu.STABLE),"Stable menu");
			click(p,45,45,45,45,45,45,45,45,45,45);
			c=r.find(id).orElseThrow();
			var obstruction=StableRoom.origin(c,1).offset(12,5,12);
			p.level().setBlockAndUpdate(obstruction,Blocks.DIAMOND_BLOCK.defaultBlockState());
			check(!StableRoom.buy(p,c,1) && p.level().getBlockState(obstruction).is(Blocks.DIAMOND_BLOCK)
				&& StableState.of(r.find(id).orElseThrow()).capacity(1)==0,"Obstructed berth leaves world and upgrade intact");
			p.level().setBlockAndUpdate(obstruction,Blocks.AIR.defaultBlockState());
			// Supplies cover exactly eight purchases. A charge on failure prevents completing the wings.
			click(p,46,46,47,47,48,48);
			c=r.find(id).orElseThrow();
			check(StableState.of(c).level()==5 && StableState.of(c).wings()==7,"All rooms installed "+StableState.of(c));
			p.closeContainer();
			var d=StableRoom.door(c,0);
			p.teleportTo(p.level(),d.getX()+.5,d.getY(),d.getZ()+1.5,Set.of(),180,0,false);
			check(StableRoom.use(p,d).consumesAction(),"Enter stable");
			for(int i=1;i<=3;i++){
				check(StableRoom.use(p,StableRoom.door(c,i)).consumesAction(),"Enter specialist "+i);
				check(StableRoom.use(p,StableRoom.exit(c,i)).consumesAction(),"Return "+i);
			}
			var pos=StableRoom.exit(c,0);
			p.teleportTo(p.level(),pos.getX()+.5,pos.getY(),pos.getZ()+1.5,Set.of(),23,8,false);
		});
		ctx.waitTicks(24);
		ctx.runOnClient(mc->{if(!mc.gui.hud.isHidden())mc.gui.hud.toggle();});
		ctx.waitTicks(4);
		ctx.takeScreenshot(TestScreenshotOptions.of("stable").disableCounterPrefix());
		world.getServer().runOnServer(server->{
			var r=CabinRegistry.get(server);var c=r.find(id).orElseThrow();
			var p=world.getConnection().getServerPlayer();
			var level=server.overworld();
			for(var pos:BlockPos.betweenClosed(-9,99,-12,9,99,-1))level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
			p.teleportTo(level,-2.5,100,-1.5,Set.of(),0,0,false);
		});
		ctx.waitTicks(35);
		var uuid=world.getServer().computeOnServer(server->{
			var r=CabinRegistry.get(server);var c=r.find(id).orElseThrow();
			var p=world.getConnection().getServerPlayer();
			var level=server.overworld();
			var horse=EntityTypes.DONKEY.create(level,EntitySpawnReason.COMMAND);
			horse.snapTo(-3.5,100,-3.5);horse.setTamed(true);horse.setOwner(p);
			horse.setCustomName(net.minecraft.network.chat.Component.literal("Thistle"));
			check(level.addFreshEntity(horse),"Spawn donkey");horse.setLeashedTo(p,true);
			check(Stable.candidate(p)==horse,"Leash visible to server "+horse.getLeashHolder());
			var post=Stable.post(c.exterior().orElseThrow());
			var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(post),net.minecraft.core.Direction.NORTH,post,false);
			check(net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(p,level,
				net.minecraft.world.InteractionHand.MAIN_HAND,hit).consumesAction() && p.containerMenu instanceof StableMenu,"Outdoor post menu");
			click(p,18);
			c=r.find(id).orElseThrow();
			var entry=StableState.of(c).at(0);
			check(entry!=null && entry.id().equals(horse.getUUID()) && !entry.away(),"Leashed animal moved");
			p.closeContainer();
			var mate=EntityTypes.HORSE.create(level,EntitySpawnReason.COMMAND);
			mate.snapTo(-3.5,100,-3.5);mate.setOwner(p);mate.setTamed(true);mate.setHealth(mate.getMaxHealth());
			check(level.addFreshEntity(mate),"Spawn breeding partner");
			mate.setLeashedTo(p,true);
			check(Stable.store(p,c,mate),"Second stall");
			c=r.find(id).orElseThrow();
			var pocket=server.getLevel(PocketDimension.LEVEL_KEY);
			checkBerth(pocket,c);
			var pos=StableRoom.stall(c,0);
			p.teleportTo(pocket,pos.getX()+6.5,pos.getY(),pos.getZ()+.5,Set.of(),90,0,false);
			check(StableMenu.open(p,id,false),"Care board");
			click(p,21,22,28,37);
			Stable.loaded(pocket,entry).setHealth(Stable.loaded(pocket,entry).getMaxHealth());
			click(p,20,1,19,20,0);
			c=r.find(id).orElseThrow();
			check(StableState.of(c).at(2)!=null && Stable.loaded(pocket,StableState.of(c).at(2)) instanceof Mule,"Cross-bred mule in third stall");
			var a=Stable.loaded(pocket,entry);
			check(MountCargo.has(a) && MountCare.meal(a)==1 && MountCare.flag(a,"pickup") && a.getItemBySlot(EquipmentSlot.SADDLE).is(MountCargo.RACING),"Feed and equipment");
			click(p,21);
			check(MountCargo.busy(a),"Open bags");
			p.containerMenu.getSlot(0).set(new ItemStack(Items.DIAMOND,3));p.closeContainer();
			check(!MountCargo.busy(a),"Close bags");
			p.teleportTo(level,-2.5,100,-1.5,Set.of(),0,0,false);
			for(var block:BlockPos.betweenClosed(-9,100,-10,9,103,-3))level.setBlockAndUpdate(block,Blocks.STONE.defaultBlockState());
			check(!Stable.retrieve(p,c,0) && Stable.loaded(pocket,entry)!=null,"Blocked exit keeps mount safe");
			for(var block:BlockPos.betweenClosed(-9,100,-10,9,103,-3))level.setBlockAndUpdate(block,Blocks.AIR.defaultBlockState());
			check(StableMenu.open(p,id,true),"Post");
			click(p,20);p.closeContainer();
			var out=(Donkey)level.getEntity(entry.id());
			check(out!=null && out.getName().getString().equals("Thistle") && MountCargo.has(out) && MountCare.meal(out)==1,"Identity, gear and meal travel");
			check(MountCargo.open(p,out) && p.containerMenu.getSlot(0).getItem().getCount()==3,"Bag contents survive");
			p.closeContainer();
			check(p.startRiding(out,true,true),"Ride out");
			check(Stable.store(p,r.find(id).orElseThrow(),out),"Store mounted");
			check(Stable.retrieve(p,r.find(id).orElseThrow(),0),"Retrieve again");
			checkNautilus(p,r.find(id).orElseThrow());
			check(CabinPacking.request(p)==1,"Start packing with free mount");
			return entry.id();
		});
		ctx.waitTicks(120);
		world.getServer().runOnServer(server->{
			var c=CabinRegistry.get(server).find(id).orElseThrow();
			check(c.lifecycle()==CabinLifecycle.PACKED,"Packing complete "+c.lifecycle());
			check(StableState.of(c).at(0).away() && server.overworld().getEntity(uuid) instanceof Donkey,"Outside mount remains outside");
		});
	}
}
