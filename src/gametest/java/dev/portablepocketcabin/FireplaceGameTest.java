package dev.portablepocketcabin;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import static dev.portablepocketcabin.GrandFireplace.*;
import static net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT;

public final class FireplaceGameTest {
	@GameTest
	public void fireplaceSwitch(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = helper.absolutePos(new BlockPos(1, 2, 1));
		var player = FakePlayer.get(level);
		player.getInventory().clearContent();
		for (var front : Direction.Plane.HORIZONTAL) {
			var state = FireplaceBlock.FIREPLACE.defaultBlockState().setValue(FireplaceBlock.FACING, front);
			level.setBlockAndUpdate(pos, state);
			level.setBlockAndUpdate(pos.above(), Blocks.FLOWER_POT.defaultBlockState());
			var hit = new BlockHitResult(Vec3.atCenterOf(pos), front, pos, false);
			helper.assertTrue(state.getLightEmission() == 14, "Warm hearth");
			state.useWithoutItem(level, player, hit);
			helper.assertTrue(level.getBlockState(pos).getLightEmission() == 0, "Put fire out");
			level.getBlockState(pos).useWithoutItem(level, player, hit);
			helper.assertTrue(level.getBlockState(pos).equals(state), "Relight without rotating");
			helper.assertTrue(level.getBlockState(pos.above()).is(Blocks.FLOWER_POT), "Mantel retains decorations");
		}
		helper.succeed();
	}

	private static BlockHitResult hit(BlockPos pos) {
		return new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
	}

	private static BlockPos base(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = helper.absolutePos(new BlockPos(1, 1, 1));
		for (var dir : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(pos.relative(dir).below(), Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
		var p = FakePlayer.get(level);
		p.setYRot(180);
		p.getInventory().clearContent();
		return pos;
	}

	private static boolean place(GameTestHelper helper, BlockPos pos, ItemStack stack) {
		var context = new BlockPlaceContext(FakePlayer.get(helper.getLevel()), InteractionHand.MAIN_HAND, stack, hit(pos.below()));
		return ((BlockItem)stack.getItem()).place(context).consumesAction();
	}

	@GameTest
	public void grandPlacement(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = base(helper);
		var item = new ItemStack(HEARTH);
		for (var section : Section.values()) {
			var obstacle = section.at(pos, Direction.SOUTH);
			level.setBlockAndUpdate(obstacle, Blocks.GLASS.defaultBlockState());
			helper.assertTrue(!place(helper, pos, item) && !item.isEmpty() && level.isEmptyBlock(pos), "Blocked " + section);
			helper.assertTrue(level.getBlockState(obstacle).is(Blocks.GLASS), "Keep obstacle");
			level.removeBlock(obstacle, false);
		}
		for (var front : Direction.Plane.HORIZONTAL) {
			var player = FakePlayer.get(level);
			player.setYRot(front.getOpposite().toYRot());
			helper.assertTrue(place(helper, pos, new ItemStack(HEARTH)), "Placed facing " + front);
			helper.assertTrue(level.getBlockState(pos).getValue(FACING) == front, "Correct facing");
			for (var section : Section.values())
				helper.assertTrue(matches(level.getBlockState(section.at(pos, front)), front, section), "Attached " + section);
			var decor = Section.LEFT_BEAM.at(pos, front).above();
			level.setBlockAndUpdate(decor, Blocks.FLOWER_POT.defaultBlockState());
			var rack = (Firewood) level.getBlockEntity(pos);
			rack.changeFinish();
			helper.assertTrue(level.getBlockState(decor).is(Blocks.FLOWER_POT), "Mantel keeps items");
			level.removeBlock(pos, false);
			for (var section : Section.values())
				helper.assertTrue(level.isEmptyBlock(section.at(pos, front)), "Removed " + section);
		}
		helper.succeed();
	}

	@GameTest
	public void grandStoking(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = base(helper);
		var p = FakePlayer.get(level);
		helper.assertTrue(place(helper, pos, new ItemStack(HEARTH)), "Placed hearth");
		var rack = (Firewood) level.getBlockEntity(pos);
		var side = Section.LEFT.at(pos, Direction.SOUTH);
		var stack = new ItemStack(Blocks.OAK_LOG, 9);
		for (int i = 0; i < 9; i++) level.getBlockState(side).useItemOn(stack, level, p, InteractionHand.MAIN_HAND, hit(side));
		helper.assertTrue(stack.getCount() == 1 && level.getBlockState(side).getValue(STACKED), "Holds eight logs");
		level.getBlockState(side).useWithoutItem(level, p, hit(side));
		helper.assertTrue(p.getInventory().countItem(Blocks.OAK_LOG.asItem()) == 1, "Withdrew one log");
		rack.toggleStoking(p);
		helper.assertTrue(level.getBlockState(pos).getLightEmission() == 15, "High fire");
		var saved = rack.saveWithFullMetadata(level.registryAccess());
		var fresh = (Firewood) BlockEntity.loadStatic(pos, level.getBlockState(pos), saved, level.registryAccess());
		level.setBlockEntity(fresh);
		fresh.toggleStoking(p);
		helper.assertTrue(fresh.getBlockState().getTicker(level, FIREWOOD) == null, "Gentle fire never consumes logs");
		fresh.toggleStoking(p);
		helper.assertTrue(fresh.getBlockState().getTicker(level, FIREWOOD) != null, "High fire consumes wood");
		fresh.toggleFire();
		helper.assertTrue(fresh.getBlockState().getTicker(level, FIREWOOD) == null, "Extinguishing pauses fuel");
		fresh.toggleFire();
		for (int i = 0; i < Firewood.LOG_SECONDS * 7 - 1; i++) fresh.elapseSecond(level);
		helper.assertTrue(level.getBlockState(pos).getValue(LIT), "Keeps remaining burn time through reload and switching");
		fresh.elapseSecond(level);
		helper.assertTrue(!level.getBlockState(pos).getValue(LIT) && !level.getBlockState(side).getValue(STACKED), "Spent all seven logs");
		helper.succeed();
	}

	@GameTest
	public void grandSideBreak(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = base(helper);
		var p = FakePlayer.get(level);
		helper.assertTrue(place(helper, pos, new ItemStack(HEARTH)), "Hearth placed");
		var rack = (Firewood) level.getBlockEntity(pos);
		rack.store(new ItemStack(Blocks.SPRUCE_LOG), p);
		level.destroyBlock(pos.above(2), true);
		helper.assertTrue(level.isEmptyBlock(pos), "Breaking flue removes hearth");
		for (var section : Section.values())
			helper.assertTrue(level.isEmptyBlock(section.at(pos, Direction.SOUTH)), "Breaking flue removes " + section);
		var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).stream().map(ItemEntity::getItem).toList();
		helper.assertTrue(drops.size() == 2 && drops.stream().anyMatch(s -> s.is(HEARTH.asItem()) && s.getCount() == 1)
			&& drops.stream().anyMatch(s -> s.is(Blocks.SPRUCE_LOG.asItem()) && s.getCount() == 1), "Exactly one hearth and one log " + drops);
		helper.succeed();
	}
}
