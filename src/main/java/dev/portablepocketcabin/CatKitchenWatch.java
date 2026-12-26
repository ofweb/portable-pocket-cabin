package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;

/** A short visit to a counter beside a cook. Never opens a menu or takes food. */
record CatKitchenWatch(BlockPos station, BlockPos perch) {
	static CatKitchenWatch start(ServerLevel level, CabinRecord cabin, Cat cat, ServerPlayer cook) {
		if (!(cook.containerMenu instanceof CookingMenu menu) || !CabinKitchen.contains(cabin,menu.pos())
			|| !CabinKitchen.contains(cabin,cook.blockPosition()) || !cat.blockPosition().closerThan(menu.pos(),16)) return null;
		var station = menu.pos();
		var choices = new HashSet<BlockPos>();
		for (var p : BlockPos.withinManhattan(station,3,1,3)) {
			if (!CabinKitchen.contains(cabin,p) || !CabinKitchen.contains(cabin,p.above())
				|| !available(level,cat,p,station)) continue;
			// Leave the line between the cook and the active station clear.
			var eyes = cook.getEyePosition();
			var box = cat.getDimensions(cat.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(p.above()));
			if (box.inflate(.15).clip(eyes,Vec3.atCenterOf(station)).isEmpty()) choices.add(p.above().immutable());
		}
		if (choices.isEmpty()) return null;
		if (choices.contains(cat.blockPosition())) return new CatKitchenWatch(station,cat.blockPosition());
		var path = cat.getNavigation().createPath(choices,0);
		if (path == null || !path.canReach() || !choices.contains(path.getTarget())
			|| !cat.getNavigation().moveTo(path,.9)) return null;
		return new CatKitchenWatch(station,path.getTarget());
	}

	static boolean available(ServerLevel level, Cat cat, BlockPos counter, BlockPos station) {
		if (counter.equals(station) || !level.isLoaded(counter) || !level.isEmptyBlock(counter.above())
			|| !HouseCats.safe(level,cat,counter.above())) return false;
		var state = level.getBlockState(counter);
		if (state.is(CabinFurniture.DINING_TABLE)) return true;
		if (!state.is(CookingBlocks.PREP_COUNTER)
			|| !(level.getBlockEntity(counter) instanceof CookingStationBlockEntity surface) || !surface.isEmpty()) return false;
		return level.players().stream().noneMatch(p -> p.containerMenu instanceof CookingMenu menu && counter.equals(menu.pos()));
	}

	// Leave room for a new job on this counter, even when the cook closes the menu.
	void stepDown(ServerLevel level, CabinRecord cabin, Cat cat) {
		if (!cat.blockPosition().equals(perch)) return;
		for (var side : Direction.Plane.HORIZONTAL) {
			var floor = perch.below().relative(side);
			if (!CabinKitchen.contains(cabin,floor) || !HouseCats.safe(level,cat,floor)) continue;
			var path = cat.getNavigation().createPath(floor,0);
			if (path != null && path.canReach() && cat.getNavigation().moveTo(path,.9)) return;
		}
	}

	boolean tick(ServerLevel level, Cat cat, ServerPlayer cook, long now) {
		if (!(cook.containerMenu instanceof CookingMenu menu) || !station.equals(menu.pos())
			|| !level.isLoaded(station) || !menu.stillValid(cook) || !available(level,cat,perch.below(),station)) return false;
		if (cat.position().distanceToSqr(Vec3.atBottomCenterOf(perch)) > .64) return !cat.getNavigation().isDone();
		cat.getNavigation().stop();
		cat.setInSittingPose(true);
		// Follow the cook's hands, then glance up at them during a pause.
		if (menu.data(CookingMenu.DATA_PROGRESS) > 0 || now % 60 < 30)
			cat.getLookControl().setLookAt(Vec3.atCenterOf(station));
		else cat.getLookControl().setLookAt(cook);
		return true;
	}
}
