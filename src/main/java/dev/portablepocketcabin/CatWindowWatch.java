package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;

import static dev.portablepocketcabin.WindowScene.Opening;

/** A short, interruptible stop at a real pane. A cat never subscribes to an exterior view. */
record CatWindowWatch(Opening pane, BlockPos seat, int roomSize) {
	static CatWindowWatch start(ServerLevel level, CabinRecord cabin, Cat cat) {
		if (cabin.upgrades().windows().windows().isEmpty()
			|| !PocketDimension.isWithinUsable(cabin.cellIndex(), cabin.progression().generalSize(), cat.blockPosition()))
			return null;
		return approach(level, cabin, cat, WindowScene.openings(cabin));
	}

	static CatWindowWatch approach(ServerLevel level, CabinRecord cabin, Cat cat, List<Opening> openings) {
		// At most six destinations and one path search. Reachable central columns avoid corner frames.
		var choices = new HashMap<BlockPos, CatWindowWatch>();
		int size = cabin.progression().generalSize();
		for (var pane : openings) {
			var glass = BlockPos.containing(pane.center()).atY(pane.lower().getY());
			var seat = glass.relative(pane.outward().getOpposite());
			if (!level.isLoaded(seat) || !level.isLoaded(glass)) continue;
			var furniture = level.getBlockState(seat);
			if (furniture.is(CatFurniture.PERCH) || CatFurniture.soft(furniture)) seat = seat.above();
			var choice = new CatWindowWatch(pane, seat, size);
			if (choice.clear(level, cabin, cat)) choices.put(seat, choice);
		}
		if (choices.isEmpty()) return null;
		// Rugs and hammocks put the paws below the next whole block.
		var here = choices.get(BlockPos.containing(cat.getX(),cat.getY() - .02,cat.getZ()).above());
		if (here != null) return here;
		var path = cat.getNavigation().createPath(choices.keySet(), 0);
		if (path == null || !path.canReach()) return null;
		var choice = choices.get(path.getTarget());
		return choice != null && cat.getNavigation().moveTo(path, .85) ? choice : null;
	}

	private boolean clear(ServerLevel level, CabinRecord cabin, Cat cat) {
		var glass = seat.relative(pane.outward());
		return level.isLoaded(glass) && pane.contains(glass)
			&& CabinWindows.isManagedWindowBlock(level.getBlockState(glass).getBlock())
			&& PocketDimension.isWithinUsable(cabin.cellIndex(), roomSize, seat)
			&& (HouseCats.safe(level, cat, seat) || CatPlaces.softLanding(level,seat));
	}

	boolean tick(ServerLevel level, CabinRecord cabin, Cat cat) {
		var identity = new CabinWindowState.Identity(CabinWindowState.Wall.values()[pane.wall()], pane.id() % 2);
		if (roomSize != cabin.progression().generalSize() || cabin.upgrades().windows().tier(identity) != pane.tier()
			|| !clear(level, cabin, cat)) return false;
		var floor = seat.below();
		double top = level.getBlockState(floor).getCollisionShape(level,floor).max(net.minecraft.core.Direction.Axis.Y);
		if (cat.position().distanceToSqr(Vec3.atBottomCenterOf(seat).add(0,top-1,0)) > .49)
			return !cat.getNavigation().isDone();
		cat.getNavigation().stop();
		cat.setInSittingPose(true);
		var moving = WindowNetwork.movingOutside(cabin, pane.wall());
		if (moving != null && cat.getRandom().nextInt(12) == 0) CatSignal.show(cat,CatMotion.Action.CHATTER,24);
		cat.getLookControl().setLookAt(lookPoint(moving));
		return true;
	}

	// Scene coordinates are local to the outward normal. Follow lateral movement within the glass.
	Vec3 lookPoint(Vec3 moving) {
		var center = Vec3.atCenterOf(seat.relative(pane.outward()));
		if (moving == null) return center;
		double side = Math.clamp(moving.x / Math.max(1, -moving.z), -.38, .38);
		return center.relative(pane.outward().getClockWise(), side).add(0, .14, 0);
	}
}
