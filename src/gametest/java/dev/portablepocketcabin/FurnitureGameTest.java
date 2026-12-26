package dev.portablepocketcabin;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

public final class FurnitureGameTest {
	@GameTest
	public void dropsAndSurfaces(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = helper.absolutePos(new BlockPos(1, 2, 1));
		var beds = TagKey.create(Registries.BLOCK, PortablePocketCabin.id("furniture_bedding"));
		var perches = TagKey.create(Registries.BLOCK, PortablePocketCabin.id("furniture_perches"));
		level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(pos.south(), Blocks.STONE.defaultBlockState());
		for (Block piece : CabinFurniture.ALL) {
			var state = piece.defaultBlockState();
			level.setBlockAndUpdate(pos, state);
			var drops = Block.getDrops(state, level, pos, null);
			helper.assertTrue(drops.size() == 1 && drops.getFirst().is(piece.asItem()) && drops.getFirst().getCount() == 1,
				"Single " + piece + " recovered");
			helper.assertTrue(state.is(beds) || state.is(perches), "Missing cat tags for " + piece);
			if (state.is(perches) && piece != CabinFurniture.BENCH) {
				helper.assertTrue(Block.canSupportCenter(level, pos, Direction.UP), "Decoration support on " + piece);
			}
		}
		level.setBlockAndUpdate(pos, CabinFurniture.WALL_SHELF.defaultBlockState());
		helper.assertTrue(level.getBlockState(pos).canSurvive(level, pos), "Sturdy wall");
		level.removeBlock(pos.south(), false);
		helper.assertTrue(level.isEmptyBlock(pos), "Shelf comes down if wall removed");
		helper.succeed();
	}

	@GameTest
	public void sofaLinks(GameTestHelper helper) {
		var level = helper.getLevel();
		var p = helper.absolutePos(new BlockPos(1, 2, 1));
		for (Direction front : Direction.Plane.HORIZONTAL) {
			var state = CabinFurniture.SOFA.defaultBlockState().setValue(FurnitureBlock.FACING, front);
			var right = p.relative(front.getClockWise());
			var left = p.relative(front.getCounterClockWise());
			level.setBlockAndUpdate(p, state);
			level.setBlockAndUpdate(right, state);
			var end = level.getBlockState(p);
			helper.assertTrue(end.getValue(SofaBlock.RIGHT) && !end.getValue(SofaBlock.LEFT), "Right join");
			helper.assertTrue(end.mirror(Mirror.LEFT_RIGHT).getValue(SofaBlock.LEFT), "Mirroring swaps arms");
			level.setBlockAndUpdate(left, state);
			helper.assertTrue(level.getBlockState(p).getValue(SofaBlock.LEFT), "Middle section");
			level.setBlockAndUpdate(left, state.setValue(FurnitureBlock.FACING, front.getOpposite()));
			helper.assertTrue(!level.getBlockState(p).getValue(SofaBlock.LEFT), "Ignore other orientations");
			level.removeBlock(left, false);
			level.removeBlock(right, false);
			helper.assertTrue(level.getBlockState(p).equals(state), "Restore arms");
		}
		helper.succeed();
	}

	@GameTest
	public void seatRefusesUnsafeMount(GameTestHelper helper) {
		var level = helper.getLevel();
		var p = helper.absolutePos(new BlockPos(1, 2, 1));
		var player = FakePlayer.get(level);
		player.getInventory().clearContent();
		var hit = new BlockHitResult(Vec3.atCenterOf(p), Direction.NORTH, p, false);
		var seat = CabinFurniture.ARMCHAIR.defaultBlockState();
		level.setBlockAndUpdate(p, seat);
		for (var side : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(p.relative(side), Blocks.STONE.defaultBlockState());
		seat.useWithoutItem(level, player, hit);
		helper.assertTrue(!player.isPassenger(), "No seat with blocked exits");
		level.removeBlock(p.north(), false);
		level.setBlockAndUpdate(p.north().below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(p.above(), Blocks.STONE.defaultBlockState());
		seat.useWithoutItem(level, player, hit);
		helper.assertTrue(!player.isPassenger(), "No seat with blocked headroom");
		helper.succeed();
	}
}
