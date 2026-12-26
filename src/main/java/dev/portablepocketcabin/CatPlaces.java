package dev.portablepocketcabin;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntUnaryOperator;
import java.util.function.Predicate;

/** Each successful nap earns one vote. Old votes age out without timers or work in packed cabins. */
final class CatPlaces {
	static final int LIMIT = 8;
	private static final AttachmentType<List<BlockPos>> NAPS = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("cat_naps"), BlockPos.CODEC.listOf(0,LIMIT));

	private CatPlaces() {}
	static void register() {}

	static boolean warm(BlockState state) {
		return (state.is(CatFurniture.HEAT) || state.getBlock() instanceof AbstractFurnaceBlock || state.is(Blocks.CAMPFIRE))
			&& state.getValueOrElse(BlockStateProperties.LIT,true);
	}

	// A bed, hammock or rug occupies part of the block below the navigation target.
	static boolean softLanding(ServerLevel level, BlockPos target) {
		if (!level.isLoaded(target) || !level.getWorldBorder().isWithinBounds(target)
			|| !level.isEmptyBlock(target) || !level.getFluidState(target.below()).isEmpty()) return false;
		var surface = level.getBlockState(target.below());
		return CatFurniture.soft(surface) && !CatFurniture.hazard(surface)
			&& !surface.getCollisionShape(level,target.below()).isEmpty();
	}

	static boolean comfortable(ServerLevel level, Cat cat, BlockPos pos) {
		if (softLanding(level,pos)) return true;
		if (!HouseCats.safe(level,cat,pos)) return false;
		for (var side : Direction.Plane.HORIZONTAL) {
			var source = pos.relative(side);
			if (level.isLoaded(source) && warm(level.getBlockState(source))) return true;
		}
		return false;
	}

	static List<BlockPos> history(Cat cat, Optional<BlockPos> legacy) {
		return cat.getAttachedOrElse(NAPS,legacy.stream().toList());
	}

	static void remember(Cat cat, Optional<BlockPos> legacy, BlockPos pos) {
		var next = new ArrayList<>(history(cat,legacy));
		if (next.size() == LIMIT) next.removeFirst();
		next.add(pos.immutable());
		cat.setAttached(NAPS,List.copyOf(next));
	}

	static BlockPos choose(ServerLevel level, Cat cat, Optional<BlockPos> legacy, Predicate<BlockPos> inside, IntUnaryOperator random) {
		var previous = history(cat,legacy);
		if (previous.isEmpty()) return null;
		var eligible = new ArrayList<BlockPos>();
		var retained = new ArrayList<BlockPos>();
		for (var p : previous) {
			if (!inside.test(p)) continue;
			if (level.isLoaded(p)) {
				if (!comfortable(level,cat,p)) continue;
				eligible.add(p);
			}
			retained.add(p);
		}
		if (retained.size() != previous.size()) cat.setAttached(NAPS,List.copyOf(retained));
		// Still let the local search discover other spots on one out of three naps.
		return eligible.isEmpty() || random.applyAsInt(3) == 0 ? null : eligible.get(random.applyAsInt(eligible.size()));
	}
}
