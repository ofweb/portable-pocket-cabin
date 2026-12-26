package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;

/** Run after a player purchases a real grove, using both installed dimensions. */
final class CatGroveClientTest {
	private static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }

	static void run(ClientGameTestContext context,TestSingleplayerContext world,UUID cabinId) {
		var id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var pocket = player.level();
			var c = CabinRegistry.get(server).find(cabinId).orElseThrow();
			var outside = server.overworld();
			var original = EntityTypes.CAT.create(outside,EntitySpawnReason.COMMAND);
			original.snapTo(new BlockPos(0,200,0),0,0);
			outside.getChunkAt(original.blockPosition());
			original.setTame(true,true);
			original.setOwner(player);
			check(outside.addFreshEntity(original) && HouseCats.get(server).adopt(pocket,c,original),"Adopt");
			check(HouseCats.get(server).active.containsKey(original.getUUID()),"Adopted cat active before entering grove");
			check(CabinArboretum.enter(player,CabinArboretum.door(c)).consumesAction(),"Enter");
			check(HouseCats.get(server).grove.visiting(original.getUUID()),"Cat follows owner through the grove door");
			return original.getUUID();
		});
		context.waitTicks(70);
		world.getServer().runOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
			var c = CabinRegistry.get(server).find(cabinId).orElseThrow();
			var grove = player.level();
			var data = HouseCats.get(server);
			var guest = (Cat)grove.getEntity(id);
			check(data.grove.visiting(id) && guest != null && pocket.getEntity(id) == null,"One visiting cat, grove=" + data.grove.visiting(id) + ", active=" + data.active.containsKey(id) + ", player=" + player.blockPosition() + ", entity=" + guest + ", home=" + pocket.getEntity(id));
			check(HouseCats.protectedCat(guest) && !guest.canUsePortal(false),"Protected in grove");
			var center = PocketDimension.cellCenter(c.cellIndex());
			var saved = new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
			for (var p : BlockPos.betweenClosed(center.offset(-3,1,-3),center.offset(3,5,3))) {
				if (!PocketDimension.isWithinUsable(c.cellIndex(),5,p)) continue;
				saved.put(p.immutable(),pocket.getBlockState(p));
				pocket.setBlockAndUpdate(p,Blocks.STONE.defaultBlockState());
			}
			check(HouseCats.command(player,"recall") == 0 && data.grove.visiting(id),"Defer blocked return");
			saved.forEach(pocket::setBlockAndUpdate);
			check(HouseCats.command(player,"recall") == 1 && data.active.containsKey(id),"Recall original cat");
			var exit = CabinArboretum.world(c,CabinArboretum.EXIT);
			check(CabinArboretum.leave(player,exit).consumesAction(),"Player exits");
			check(CabinArboretum.enter(player,CabinArboretum.door(c)).consumesAction() && data.grove.visiting(id),"Follow again");
			check(CabinArboretum.leave(player,exit).consumesAction(),"Player leaves again");
		});
		context.waitTicks(30);
		world.getServer().runOnServer(server -> {
			var data = HouseCats.get(server);
			var cat = data.active.get(id);
			var c = CabinRegistry.get(server).find(cabinId).orElseThrow();
			check(cat != null && HouseCats.inside(c,cat.cat.blockPosition()) && !data.grove.visiting(id)
				&& CabinArboretum.level(server).getEntity(id) == null,"Owner exit returns the same cat");
		});
	}
}
