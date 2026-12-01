package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The return landmarks' structure (B-0023 S4): a door home in a log frame with a lantern on its lintel, a lamp post in
 * front of it, and a short winding dirt path leading out of the clearing the way the door faces. The same layout
 * builds the landmark and says which positions are protected.
 */
final class WoodlandLandmarks {
	private WoodlandLandmarks() { }

	/** Every block of the landmark, the path's surface included. */
	static Map<BlockPos, BlockState> blocks(WoodlandLayout.Landmark landmark) {
		var result = new LinkedHashMap<BlockPos, BlockState>();
		Direction front = landmark.facing(), side = front.getClockWise();
		int y = WoodlandLayout.column(landmark.x(), landmark.z()).top() + 1;
		BlockPos door = new BlockPos(landmark.x(), y, landmark.z());
		var post = Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState();
		var lintel = post.setValue(RotatedPillarBlock.AXIS, side.getAxis());
		var doorState = ArboretumBlocks.RETURN_DOOR.defaultBlockState().setValue(DoorBlock.FACING, front.getOpposite())
			.setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
		result.put(door.below(), Blocks.PODZOL.defaultBlockState());
		result.put(door, doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		result.put(door.above(), doorState.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		for (int dy = 0; dy <= 2; dy++) {
			result.put(door.relative(side).above(dy), dy == 2 ? lintel : post);
			result.put(door.relative(side.getOpposite()).above(dy), dy == 2 ? lintel : post);
		}
		result.put(door.above(2), lintel);
		result.put(door.above(3), Blocks.LANTERN.defaultBlockState());
		BlockPos lamp = door.relative(front, 3);
		int lampY = WoodlandLayout.column(lamp.getX(), lamp.getZ()).top() + 1;
		lamp = lamp.atY(lampY);
		result.put(lamp, post);
		result.put(lamp.above(), post);
		result.put(lamp.above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false));
		// A short path wanders out from the clearing's edge, a step aside now and then.
		long h = (long) landmark.x() * 31 + landmark.z();
		BlockPos step = door.relative(front, WoodlandLayout.CLEARING + 1);
		for (int i = 0; i < 9; i++) {
			int top = WoodlandLayout.column(step.getX(), step.getZ()).top();
			result.put(new BlockPos(step.getX(), top, step.getZ()), Blocks.DIRT_PATH.defaultBlockState());
			step = step.relative(front);
			int turn = (int) Math.floorMod(h >>> (i * 3), 5);
			if (turn == 0) step = step.relative(side);
			else if (turn == 1) step = step.relative(side.getOpposite());
		}
		return result;
	}

	/** Builds the landmark whose door stands in this chunk, while the woodland's chunks are decorated. */
	static void build(WorldGenLevel level, int chunkMinX, int chunkMinZ) {
		var landmark = WoodlandLayout.landmarkAt(chunkMinX + 8, chunkMinZ + 8);
		if (landmark == null || landmark.x() >> 4 != chunkMinX >> 4 || landmark.z() >> 4 != chunkMinZ >> 4) return;
		blocks(landmark).forEach((pos, state) -> {
			// The path keeps its plants off: whatever grew on it goes.
			if (state.is(Blocks.DIRT_PATH) && !level.getBlockState(pos.above()).isAir()) level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		});
	}

	/** Whether a woodland position is part of a landmark, which nothing may break. */
	static boolean isLandmark(BlockPos pos) {
		var landmark = WoodlandLayout.landmarkAt(pos.getX(), pos.getZ());
		if (landmark == null || Math.abs(pos.getX() - landmark.x()) > 24 || Math.abs(pos.getZ() - landmark.z()) > 24) return false;
		return blocks(landmark).containsKey(pos);
	}
}
