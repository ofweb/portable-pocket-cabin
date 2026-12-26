package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Use actual registered tags and the server's target finder in a deployed cabin. */
final class CatHomeComfortTest {
	static void run(ServerLevel level, CabinRecord cabin, HouseCatGoal goal, BlockPos center) {
		for (var seat : java.util.List.of(CabinFurniture.ARMCHAIR, CabinFurniture.SOFA, CabinFurniture.RUG))
			if (!CatFurniture.soft(seat.defaultBlockState())) throw new AssertionError("Missing soft surface " + seat);
		for (var heat : java.util.List.of(FireplaceBlock.FIREPLACE, GrandFireplace.HEARTH)) {
			var pos = center.east();
			var original = level.getBlockState(pos);
			var lit = heat.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST);
			try {
				level.setBlockAndUpdate(pos, lit);
				if (!center.equals(goal.find(cabin, HouseCatGoal.Mood.NAP)))
					throw new AssertionError("Expected nap in front of " + heat);
				level.setBlockAndUpdate(pos, lit.setValue(BlockStateProperties.LIT, false));
				if (center.equals(goal.find(cabin, HouseCatGoal.Mood.NAP)))
					throw new AssertionError("Unlit fireplace still attracts cat " + heat);
			} finally {
				level.setBlockAndUpdate(pos, original);
			}
		}
	}
}
