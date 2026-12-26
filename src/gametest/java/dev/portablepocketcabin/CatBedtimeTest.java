package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BedPart;

import java.util.UUID;

/** Real sleep in a disposable pocket. Check the roll guard rather than random loot. */
final class CatBedtimeTest {
	private static void check(boolean ok,String message) { if (!ok) throw new AssertionError(message); }

	static void run(ClientGameTestContext ctx,TestSingleplayerContext world,UUID cabin,UUID id) {
		var bed = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var level = player.level();
			var c = CabinRegistry.get(server).find(cabin).orElseThrow();
			var center = PocketDimension.cellCenter(c.cellIndex()).above();
			var head = center.east();
			var state = Blocks.BED.red().defaultBlockState().setValue(BedBlock.FACING,Direction.NORTH);
			level.setBlock(head.south(),state.setValue(BedBlock.PART,BedPart.FOOT),2);
			level.setBlock(head,state.setValue(BedBlock.PART,BedPart.HEAD),2);
			server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set midnight");
			var goal = HouseCats.get(server).active.get(id);
			check(goal.place(c,center),"A clear bedside for a cat");
			check(player.startSleepInBed(head).right().isPresent(),"Start a short sleep");
			return head;
		});
		ctx.waitTicks(45);
		world.getServer().runOnServer(server -> {
			var owner = world.getConnection().getServerPlayer();
			var goal = HouseCats.get(server).active.get(id);
			check(owner.isSleeping() && goal.cat.isLying() && goal.bedtime != null,"Join a sleeping owner");
			HouseCatClientTest.expectAction(goal.cat,CatMotion.Action.SIDE);
			owner.stopSleepInBed(true,true);
		});
		ctx.waitTicks(20);
		world.getServer().runOnServer(server -> {
			var goal = HouseCats.get(server).active.get(id);
			check(goal.bedtime == null && CatBedtime.lastNight(goal.cat) == Long.MIN_VALUE,"Interrupted sleep has no roll");
			check(world.getConnection().getServerPlayer().startSleepInBed(bed).right().isPresent(),"Sleep through the night");
		});
		ctx.waitTicks(125);
		world.getServer().runOnServer(server -> {
			var owner = world.getConnection().getServerPlayer();
			var cat = HouseCats.get(server).active.get(id).cat;
			var night = CatBedtime.lastNight(cat);
			check(!owner.isSleeping() && night != Long.MIN_VALUE,"Completed sleep makes a gift roll");
			check(!CatBedtime.claim(cat,night*24000+18000),"No repeated roll on the same night");
			check(!CatBedtime.claim(cat,(night+1)*24000+6000),"No daytime rolls");
			owner.level().removeBlock(bed,false);
			owner.level().removeBlock(bed.south(),false);
		});
	}
}
