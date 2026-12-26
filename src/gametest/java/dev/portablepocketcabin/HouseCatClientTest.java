package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** The integrated server loads the pocket dimension. Fabric's server-only GameTest world does not. */
final class HouseCatClientTest {
	private static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }

	static void expectAction(Cat cat, CatMotion.Action action) {
		var cue = CatSignal.get(cat);
		check(cue != null && cue.action() == action && cat.level().getGameTime() - cue.start() < cue.duration(),
			"Expected current " + action + " cue on " + cat.getName().getString() + ", got " + cue);
	}
	private static CabinRecord install(CabinRegistry registry,ServerLevel level,CabinRecord c) {
		var target = CabinUpgradeState.Target.lounge();
		var attunement = new WorldAttunement(1,CabinPalette.DEFAULT.walls().profileId());
		var defs = CabinUpgradeDefinitions.current();
		c = registry.expandGeneralSpace(c.uuid(),c.owner(),3,5,21);
		PocketDimension.ensureCabinInterior(level,c.cellIndex(),c.palette(),5);
		var requirements = CabinUpgradeCatalog.offer(c,target,attunement,defs).orElseThrow().requirements();
		var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(),r.count())).toList();
		var install = new CabinUpgradeState.Installation(UUID.randomUUID(),target,0,1);
		registry.updateUpgradeState(c.uuid(),c.upgrades().withFund(new CabinUpgradeState.Fund(target,requirements,stacks)).withInstallation(install));
		return registry.completeUpgradeInstallation(c.uuid(),install.operationId());
	}

	static void run(ClientGameTestContext ctx,TestSingleplayerContext world,UUID cabin) {
		ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == PocketDimension.LEVEL_KEY);
		var dest = new BlockPos(0,200,0);
		var id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var outside = server.overworld();
			var level = player.level();
			var registry = CabinRegistry.get(server);
			var c = install(registry,level,registry.find(cabin).orElseThrow());
			var b = registry.create(UUID.randomUUID());
			registry.beginDeployment(b.uuid(),b.owner(),new CabinExterior(Level.OVERWORLD,new BlockPos(80,100,0),Direction.NORTH));
			ExteriorCabin.place(outside, registry.find(b.uuid()).orElseThrow().exterior().orElseThrow(), b.palette());
			registry.markInteriorGenerated(b.uuid());
			b = install(registry,level,registry.finishDeployment(b.uuid()));
			var lounge = CabinLoungeData.get(server);
			check(lounge.invite(cabin,b.uuid(),0) && lounge.accept(cabin,"One",b.uuid(),"Two",1)>=0,"Connected homes");
			var data = HouseCats.get(server);
			outside.setChunkForced(0,0,true);
			outside.getChunkAt(dest);
			outside.setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());
			var original = EntityTypes.CAT.create(outside,EntitySpawnReason.COMMAND);
			original.snapTo(dest,0,0);
			original.setCustomName(Component.literal("Nutmeg"));
			original.setTame(true,true);
			original.setOwnerReference(EntityReference.of(UUID.randomUUID()));
			check(outside.addFreshEntity(original),"Spawn");
			check(!data.adopt(level,c,original),"Different owner rejected");
			original.setOwner(player);
			check(data.adopt(level,c,original),"Cat transferred");
			var friend = EntityTypes.CAT.create(outside,EntitySpawnReason.COMMAND);
			friend.snapTo(dest,0,0);
			friend.setTame(true,true);
			friend.setOwnerReference(EntityReference.of(b.owner()));
			check(outside.addFreshEntity(friend) && data.adopt(level,b,friend),"Second cat");
			return original.getUUID();
		});
		ctx.waitTicks(15);
		CatBedtimeTest.run(ctx,world,cabin,id);
		world.getServer().runOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var registry = CabinRegistry.get(server);
			var resident = net.fabricmc.fabric.api.entity.FakePlayer.get(player.level(),
				new com.mojang.authlib.GameProfile(UUID.randomUUID(), "cat_feeder"));
			var goal = HouseCats.get(server).active.get(id);
			var fish = new ItemStack(net.minecraft.world.item.Items.COD);
			check(goal != null && CatCareMemory.recent(goal.cat).isEmpty(), "New home starts without a care history");
			check(!goal.interact(resident,fish).consumesAction() && CatCareMemory.recent(goal.cat).isEmpty(),
				"Rejected guest feeding earns no familiarity");
			check(CatSignal.get(goal.cat).action() != CatMotion.Action.EAT,"Rejected feeding cannot start chewing");
			registry.addResident(cabin,player.getUUID(),resident.getUUID());
			check(goal.interact(resident,fish).consumesAction()
				&& CatCareMemory.recent(goal.cat).equals(java.util.List.of(resident.getUUID())), "Remember direct feeding");
			expectAction(goal.cat,CatMotion.Action.EAT);
			registry.removeResident(cabin,player.getUUID(),resident.getUUID());
		});
		ctx.waitTicks(30);
		int playing = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var goal = HouseCats.get(server).active.get(id);
			var home = CabinRegistry.get(server).find(cabin).orElseThrow();
			var center = PocketDimension.cellCenter(home.cellIndex()).above();
			check(goal.place(home,center),"Play from a clear spot");
			player.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(center.south()));
			check(goal.interact(player,new ItemStack(CatFurniture.WAND)).consumesAction(),"Start a wand game");
			return goal.cat.getId();
		});
		for (var action : java.util.List.of(CatMotion.Action.STALK,CatMotion.Action.WIGGLE,CatMotion.Action.POUNCE,CatMotion.Action.BAT)) {
			ctx.waitFor(mc -> mc.level.getEntity(playing) instanceof Cat pet
				&& CatSignal.get(pet) != null && CatSignal.get(pet).action() == action);
		}
		world.getServer().runOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var outside = server.overworld();
			var level = player.level();
			var c = CabinRegistry.get(server).find(cabin).orElseThrow();
			var data = HouseCats.get(server);
			var cat = (Cat)level.getEntity(id);
			check(cat != null && cat.getName().getString().equals("Nutmeg") && outside.getEntity(id)==null,"Exactly one live named cat");
			check(data.active.containsKey(id),"House AI installed");
			float hp = cat.getHealth();
			cat.hurtServer(level,level.damageSources().generic(),2);
			check(cat.getHealth()==hp && !cat.canUsePortal(false),"Cat protected");
			check(!data.active.get(id).visit(c),"Visits off by default");
			var goal = data.active.get(id);
			var center = PocketDimension.cellCenter(c.cellIndex()).above();
			var heater = center.east();
			level.setBlockAndUpdate(heater,Blocks.FURNACE.defaultBlockState()
				.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING,Direction.WEST)
				.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT,true));
			check(center.equals(goal.find(c,HouseCatGoal.Mood.NAP)),"Prefer the front of a lit furnace");
			level.setBlockAndUpdate(heater,Blocks.AIR.defaultBlockState());
			CatHomeComfortTest.run(level,c,goal,center);
			CatWindowWatchTest.run(level,c,cat);
			CatCuriosityTest.run(player,c,goal,center);
			CatRequestTest.run(player,c,cat,center);
			player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,ItemStack.EMPTY);
			check(goal.interact(player,net.minecraft.world.item.ItemStack.EMPTY).consumesAction(),"Pet the cat");
			expectAction(cat,CatMotion.Action.PET);
			var stroke = CatStroke.get(player);
			check(stroke != null && stroke.target() == cat.getId() && stroke.start() == level.getGameTime(),
				"The owner's empty hand starts stroking the same cat");
			check(CatCareMemory.recent(cat).equals(java.util.List.of(player.getUUID())),"Petting records the carer");
			CatLapTest.run(player,c,goal,center);
			player.setShiftKeyDown(true);
			check(goal.interact(player,net.minecraft.world.item.ItemStack.EMPTY).consumesAction() && goal.carried,"Pick up");
			expectAction(cat,CatMotion.Action.HELD);
			player.setShiftKeyDown(false);
			check(!goal.place(c,center.above(8)) && goal.place(c,center) && !goal.carried,"Only set down safely");
			expectAction(cat,CatMotion.Action.IDLE);
			check(HouseCats.command(player,"visits")==1 && !goal.visit(c),"Consent must be mutual");
			var other = data.homes.values().stream().filter(h -> !h.cabin().equals(cabin)).findFirst().orElseThrow();
			var second = CabinRegistry.get(server).find(other.cabin()).orElseThrow();
			data.save(new HouseCats.Home(other.cabin(),other.cat(),other.bed(),true,other.favourite(),other.lastSeen()));
			// The separate sleep fixture gives the host time to start a random nap.
			// Exercise both outcomes deliberately, with an awake host for the role-swap test.
			var host = data.active.get(other.cat());
			host.cat.setLying(true);
			check(goal.visit(c) && HouseCats.inside(second,cat.blockPosition()),"Visit a sleeping cat");
			check(host.cat.isLying() && goal.chase == null && host.chase == null,"Visitor respects the host's nap");
			check(goal.home(c) && host.home(second),"Ready both cats for play");
			check(goal.visit(c) && HouseCats.inside(second,cat.blockPosition()),"Visit the awake cat");
			CatChaseTest.run(level,data,goal,host);
			CabinLoungeData.get(server).leave(second.uuid());
			goal.checkVisit();
			check(HouseCats.inside(c,cat.blockPosition()),"Return when disconnected");
			var lounge = CabinLoungeData.get(server);
			check(lounge.invite(cabin,second.uuid(),10) && lounge.accept(cabin,"One",second.uuid(),"Two",11)>=0,"Reconnect");
			check(goal.visit(c),"Visit again");
			CabinRegistry.get(server).beginPacking(second.uuid(),second.owner());
			goal.checkVisit();
			check(HouseCats.inside(c,cat.blockPosition()),"Return before host packs");
			var home = data.homes.get(c.uuid());
			outside.setBlockAndUpdate(dest.below(),Blocks.MAGMA_BLOCK.defaultBlockState());
			check(!data.release(home,cat,outside,dest) && data.homes.containsKey(c.uuid()),"Blocked release keeps home");
			outside.setBlockAndUpdate(dest.below(),Blocks.STONE.defaultBlockState());
			check(data.release(home,cat,outside,dest),"Safe release");
			check(!data.homes.containsKey(c.uuid()),"Home cleared");
		});
		ctx.waitTicks(15);
		world.getServer().runOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var freed = (Cat)server.overworld().getEntity(id);
			check(freed != null,"Released cat visible in the ticking exterior chunk");
			check(freed.getOwnerReference().getUUID().equals(player.getUUID()),"Owner kept");
			check(!freed.entityTags().contains(HouseCats.MARK),"Protection removed");
			check(CatSignal.get(freed) == null,"Released cat returns to ordinary animation");
			check(player.level().getEntity(id)==null,"No duplicate");
			server.overworld().setChunkForced(0,0,false);
		});
	}
}
