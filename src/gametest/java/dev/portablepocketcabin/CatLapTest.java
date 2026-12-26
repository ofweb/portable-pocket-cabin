package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

final class CatLapTest {
	private static void check(boolean ok,String message) {
		if (!ok) throw new AssertionError(message);
	}

	static void run(ServerPlayer owner,CabinRecord home,HouseCatGoal goal,BlockPos center) {
		var level = owner.level();
		var cat = goal.cat;
		long now = Livestock.clock(level);
		var lap = goal.lap;
		var history = CatCareMemory.recent(cat);
		check(lap.continuing(owner,now),"First contact begins a stroke");
		for (int i=0; i<10; i++) {
			check(goal.interact(owner,ItemStack.EMPTY).consumesAction(),"Repeated empty-hand stroke");
		}
		check(history.equals(CatCareMemory.recent(cat)),"One care event per hold");
		check(!lap.continuing(owner,now+20),"Letting go ends the stroke");
		check(!lap.invite(cat,home,owner,now),"Standing players cannot seat cats");
		var seat = center.south();
		var old = level.getBlockState(seat);
		var chair = CabinFurniture.ARMCHAIR.defaultBlockState();
		var previous = owner.position();
		try {
			level.setBlockAndUpdate(seat,chair);
			owner.setPos(Vec3.atBottomCenterOf(center.west()));
			check(FurnitureSeat.sit(chair,level,seat,owner).consumesAction(),"Sit in chair");
			check(goal.place(home,center),"Settle on the floor after petting");
			cat.setOrderedToSit(true);
			check(!lap.invite(cat,home,owner,now),"Stay command takes priority");
			cat.setOrderedToSit(false);
			check(lap.invite(cat,home,owner,now),"Invite cat onto lap");
			goal.tick();
			HouseCatClientTest.expectAction(cat,CatMotion.Action.LAP);
			check(cat.isInSittingPose() && !cat.isPassenger() && cat.distanceToSqr(owner) < 1,"One seated cat");
			owner.stopRiding();
			check(!lap.tick(level,home,cat,now+1),"Standing up ends lap time");
			lap.leave(cat,home);
			check(!lap.occupied() && !cat.isInSittingPose() && HouseCats.inside(home,cat.blockPosition()),"Cat returns to floor");
		} finally {
			if (owner.isPassenger()) owner.stopRiding();
			lap.leave(cat,home);
			level.setBlockAndUpdate(seat,old);
			owner.setPos(previous);
			cat.setPos(Vec3.atBottomCenterOf(center));
		}
	}
}
