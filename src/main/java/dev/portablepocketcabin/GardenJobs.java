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
	enum Status {
		READY("Ready"), INACTIVE("Deploy cabin and finish upgrades"), LOCKED("Needs room and automation"),
		PENDING("Waiting for growth catch-up"), UNLOADED("Waiting for loaded plots"),
		TREE("Needs a straight, leafy trunk"), CROP("Waiting for a mature crop"),
		SEED("Needs a viable seed from yield"), UNSUPPORTED("Crop cannot be replanted");
		final String message;
		Status(String message) { this.message=message; }
	}

	static boolean work(MinecraftServer server,CabinRecord c,String room) {
		return scan(server,c,room,true)==Status.READY;
	}

	// Inspect without rolling loot or touching the world when rendering status.
	static Status scan(MinecraftServer server,CabinRecord c,String room,boolean execute) {
		if (!CabinSimulation.shouldSimulate(c)) return Status.INACTIVE;
		if (!RoomJobs.installed(c,room) || !c.upgrades().storage().automation().unlocked().contains(room)) return Status.LOCKED;
		if (room.equals("grove")) {
			if (CabinGreenhouseGrowth.hasGrovePending(server,c.uuid())) return Status.PENDING;
			var grove = server.getLevel(CabinArboretum.LEVEL_KEY);
			if (grove==null) return Status.UNLOADED;
			var reason=Status.TREE;
			for (var spot : CabinArboretum.grid(c.upgrades().arboretum().level())) {
				var root=CabinArboretum.world(c,spot);
				if (!grove.isLoaded(root)) reason=Status.UNLOADED;
				else if (trunk(grove,root,execute)) return Status.READY;
			}
			return reason;
		}
		if (CabinGreenhouseGrowth.hasPending(server,c.uuid())) return Status.PENDING;
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		if (level==null) return Status.UNLOADED;
		var space = CabinGreenhouse.space(c,c.upgrades().greenhouse().level());
		var reason=Status.CROP;
		boolean replant=room.equals("replant");
		for (var pos : space.volume(c.cellIndex())) {
			if (!level.isLoaded(pos) || CabinGreenhouse.paused(c,pos)) {
				if (reason==Status.CROP) reason=Status.UNLOADED;
				continue;
			}
			var state=level.getBlockState(pos);
			if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) continue;
			if (replant && seed(crop)==null) {
				if (reason!=Status.SEED) reason=Status.UNSUPPORTED;
				continue;
			}
			if (!execute) {
				if (!replant) return Status.READY;
				reason=Status.SEED;
			} else if (harvest(level,pos,replant)) return Status.READY;
			else if (replant) reason=Status.SEED;
		}
		return reason;
	}

	private static Item seed(CropBlock crop) {
		return crop == Blocks.WHEAT ? Items.WHEAT_SEEDS : crop == Blocks.BEETROOTS ? Items.BEETROOT_SEEDS
			: crop == Blocks.CARROTS ? Items.CARROT : crop == Blocks.POTATOES ? Items.POTATO : null;
	}

	static boolean harvest(ServerLevel level,BlockPos pos,boolean replant) {
		var state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof CropBlock crop) || !crop.isMaxAge(state)) return false;
		if (!replant) return level.destroyBlock(pos,true);
		Item seed = seed(crop);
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
		return trunk(grove,root,true);
	}

	private static boolean trunk(ServerLevel grove,BlockPos root,boolean execute) {
		if (!grove.isLoaded(root)) return false;
		var trunk = grove.getBlockState(root);
		if (!trunk.is(BlockTags.LOGS) || !(trunk.getBlock() instanceof RotatedPillarBlock)
			|| trunk.getValue(BlockStateProperties.AXIS) != net.minecraft.core.Direction.Axis.Y) return false;
		int h = 1;
		while (h < 24 && grove.getBlockState(root.above(h)).equals(trunk)) h++;
		var cap = grove.getBlockState(root.above(h));
		if (h < 4 || !(cap.getBlock() instanceof LeavesBlock) || cap.getValue(LeavesBlock.PERSISTENT)) return false;
		if (execute) for (int y = h-1; y >= 0; y--) grove.destroyBlock(root.above(y),true);
		return true;
	}
}
