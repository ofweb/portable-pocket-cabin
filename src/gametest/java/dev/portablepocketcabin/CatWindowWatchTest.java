package dev.portablepocketcabin;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import static dev.portablepocketcabin.WindowScene.*;

/** Exercise the three wall orientations in a real pocket with no exterior viewer. */
final class CatWindowWatchTest {
	static void run(ServerLevel level, CabinRecord c, Cat cat) {
		var original = cat.position();
		boolean sitting = cat.isInSittingPose();
		long before = WindowScene.sampleCount;
		for (var wall : CabinWindowState.Wall.values()) {
			var windows = CabinWindowState.EMPTY.install(new CabinWindowState.Identity(wall, 0), 0,
				List.of(new ItemStack(Items.GLASS)));
			var home = new CabinRecord(c.uuid(),c.owner(),c.cellIndex(),c.lifecycle(),c.exterior(),c.lastExterior(),
				c.interiorGenerated(),c.packedItemGeneration(),c.exteriorCleanupPending(),c.palette(),c.lastDeploymentItemId(),
				c.deploymentItemDeliveryPending(),c.residents(),c.progression(),c.upgrades().withWindows(windows));
			var pane = WindowScene.openings(home).getFirst();
			var seat = pane.lower().relative(pane.outward().getOpposite());
			var old = level.getBlockState(pane.lower());
			var upper = level.getBlockState(pane.lower().above());
			var originalSeat = level.getBlockState(seat);
			try {
				level.setBlockAndUpdate(pane.lower(), CabinWindows.block(CabinWindows.Profile.DAY, 0).defaultBlockState());
				cat.setPos(Vec3.atBottomCenterOf(seat));
				var watch = CatWindowWatch.start(level,home,cat);
				if (watch == null || !watch.tick(level,home,cat) || !cat.isInSittingPose())
					throw new AssertionError("Cat failed to settle at " + wall);
				var glass = Vec3.atCenterOf(pane.lower());
				if (!watch.lookPoint(null).equals(glass)) throw new AssertionError("Incorrect viewing side");
				var still = new Animal(new Vec3(-2,0,-6),WindowCreatures.Monster.SPIDER,false,0,0,0,0,0);
				var moving = new Animal(new Vec3(2,0,-6),WindowCreatures.Monster.SPIDER,false,0,0,0,1,.7f);
				var scene = new Scene(Direction.EAST,List.of(),List.of(still,moving),0,1,0,Weather.CLEAR);
				var offset = watch.lookPoint(WindowNetwork.movingAnimal(scene)).subtract(glass);
				if (offset.dot(Vec3.ZERO.relative(pane.outward().getClockWise(),1)) <= 0)
					throw new AssertionError("Cat should track moving creature towards pane right");
				level.setBlockAndUpdate(pane.lower(), Blocks.STONE.defaultBlockState());
				if (watch.tick(level,home,cat) || CatWindowWatch.start(level,home,cat) != null)
					throw new AssertionError("Removed pane must stop attracting the cat");
				level.setBlockAndUpdate(pane.lower(), CabinWindows.block(CabinWindows.Profile.DAY, 0).defaultBlockState());
				level.setBlockAndUpdate(pane.lower().above(), CabinWindows.block(CabinWindows.Profile.DAY, 0).defaultBlockState());
				level.setBlockAndUpdate(seat, CatFurniture.HAMMOCK.defaultBlockState());
				cat.setPos(Vec3.atBottomCenterOf(seat).add(0,10.0/16,0));
				var hammock = CatWindowWatch.start(level,home,cat);
				if (hammock == null || !hammock.tick(level,home,cat)) throw new AssertionError("Watch from a hammock");
			} finally {
				level.setBlockAndUpdate(seat,originalSeat);
				level.setBlockAndUpdate(pane.lower().above(),upper);
				level.setBlockAndUpdate(pane.lower(), old);
				cat.setInSittingPose(sitting);
				cat.setPos(original);
			}
		}
		if (WindowScene.sampleCount != before) throw new AssertionError("A cat may not sample exterior chunks");
	}
}
