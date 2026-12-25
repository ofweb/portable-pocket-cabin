package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/** Use world drops, keeping crop and tree changes out of the shared inventory transaction. */
final class GardenJobs {
	static boolean work(MinecraftServer server,CabinRecord c,String room) {
		if (room.equals("grove")) {
			if (server.getLevel(CabinArboretum.LEVEL_KEY) == null || CabinGreenhouseGrowth.hasGrovePending(server,c.uuid())) return false;
			var grove = server.getLevel(CabinArboretum.LEVEL_KEY);
			for (var spot : CabinArboretum.grid(c.upgrades().arboretum().level()))
				if (fell(grove,CabinArboretum.world(c,spot))) return true;
			return false;
		}
		if (CabinGreenhouseGrowth.hasPending(server,c.uuid())) return false;
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		var space = CabinGreenhouse.space(c,c.upgrades().greenhouse().level());
		for (var pos : space.volume(c.cellIndex())) {
			if (!level.isLoaded(pos) || CabinGreenhouse.paused(c,pos)) continue;
			if (harvest(level,pos,room.equals("replant"))) return true;
		}
		return false;
	}

	static boolean harvest(ServerLevel level,BlockPos pos,boolean replant) {
		var state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) return false;
		if (!replant) return level.destroyBlock(pos,true);
		Item seed = crop == Blocks.WHEAT ? Items.WHEAT_SEEDS : crop == Blocks.BEETROOTS ? Items.BEETROOT_SEEDS
			: crop == Blocks.CARROTS ? Items.CARROT : crop == Blocks.POTATOES ? Items.POTATO : null;
		if (seed == null || !crop.getStateForAge(0).canSurvive(level,pos)) return false;
		var drops = Block.getDrops(state,level,pos,null);
		var payment = drops.stream().filter(s -> s.is(seed)).findFirst().orElse(null);
		if (payment == null || !level.setBlockAndUpdate(pos,crop.getStateForAge(0))) return false;
		payment.shrink(1);
		for (var stack : drops) if (!stack.isEmpty()) Block.popResource(level,pos,stack);
		return true;
	}

	// Only straight vertical trunks capped by natural foliage at a managed planting spot.
	static boolean fell(ServerLevel grove,BlockPos root) {
		if (!grove.isLoaded(root)) return false;
		var trunk = grove.getBlockState(root);
		if (!trunk.is(BlockTags.LOGS) || !(trunk.getBlock() instanceof RotatedPillarBlock)
			|| trunk.getValue(BlockStateProperties.AXIS) != net.minecraft.core.Direction.Axis.Y) return false;
		int h = 1;
		while (h < 24 && grove.getBlockState(root.above(h)).equals(trunk)) h++;
		var cap = grove.getBlockState(root.above(h));
		if (h < 4 || !(cap.getBlock() instanceof LeavesBlock) || cap.getValue(LeavesBlock.PERSISTENT)) return false;
		for (int y = h-1; y >= 0; y--) grove.destroyBlock(root.above(y),true);
		return true;
	}
}
