package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;

final class CatCuriosityTest {
	static void run(ServerPlayer owner, CabinRecord home, HouseCatGoal goal, BlockPos center) {
		var level = owner.level();
		var cat = goal.cat;
		var old = cat.position();
		var object = center.east();
		var chair = CabinFurniture.ARMCHAIR.defaultBlockState();
		var interest = goal.curiosity;
		long now = Livestock.clock(level);
		try {
			cat.setPos(Vec3.atBottomCenterOf(center));
			level.setBlockAndUpdate(object,chair);
			if (interest.approach(level,home,cat,now+20) != null) throw new AssertionError("Existing furniture ignored");
			level.gameEvent(GameEvent.BLOCK_PLACE,object,GameEvent.Context.of(owner,chair));
			if (interest.approach(level,home,cat,now) != null ||
				!center.equals(interest.approach(level,home,cat,now+20))) throw new AssertionError("Approach new furniture");
			if (!interest.inspect(level,cat,center,now+30) || cat.getLookControl().getWantedX() != object.getX()+.5
				|| level.getBlockState(object) != chair) throw new AssertionError("Inspect without altering furniture");
			HouseCatClientTest.expectAction(cat,CatMotion.Action.SNIFF);
			level.setBlockAndUpdate(object,Blocks.AIR.defaultBlockState());
			if (interest.inspect(level,cat,center,now+40)) throw new AssertionError("Stop after removal");
			interest.finish();
			level.setBlockAndUpdate(object,chair);
			level.gameEvent(GameEvent.BLOCK_PLACE,object,GameEvent.Context.of(owner,chair));
			if (interest.approach(level,home,cat,now+50) != null) throw new AssertionError("Respect placement cooldown");
		} finally {
			level.removeBlock(object,false);
			cat.setPos(old);
		}
	}
}
