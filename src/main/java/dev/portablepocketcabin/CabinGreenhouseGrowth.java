package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.saveddata.*;
import net.minecraft.world.level.storage.LevelResource;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

final class CabinGreenhouseGrowth extends SavedData {
	private record Sleep(UUID cabin, long clock) {
		static final Codec<Sleep> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("cabin").forGetter(Sleep::cabin),
			Codec.LONG.fieldOf("clock").forGetter(Sleep::clock)).apply(i, Sleep::new));
	}
	private record State(long clock, List<Sleep> sleeps, List<Sleep> groveSleeps) {
		static final Codec<State> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("clock").forGetter(State::clock),
			Sleep.CODEC.listOf().fieldOf("sleeps").forGetter(State::sleeps),
			Sleep.CODEC.listOf().optionalFieldOf("grove_sleeps", List.of()).forGetter(State::groveSleeps)).apply(i, State::new));
	}
	static final Codec<CabinGreenhouseGrowth> CODEC = State.CODEC.xmap(CabinGreenhouseGrowth::new,
		data -> new State(data.clock, data.sleeps.entrySet().stream().map(e -> new Sleep(e.getKey(), e.getValue())).toList(),
			data.groveSleeps.entrySet().stream().map(e -> new Sleep(e.getKey(), e.getValue())).toList()));
	private static final SavedDataType<CabinGreenhouseGrowth> TYPE = new SavedDataType<>(
		PortablePocketCabin.id("greenhouse_growth"), CabinGreenhouseGrowth::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);
	private static final Set<String> FARMERS_DELIGHT_CROPS = Set.of("cabbages", "onions", "tomatoes", "tomatoes_on_rope", "rice", "rice_panicles");
	private long clock;
	private final Map<UUID, Long> sleeps = new LinkedHashMap<>();
	/** Arboretum groves asleep since this clock (B-0023): the grove catches up like the greenhouse. */
	private final Map<UUID, Long> groveSleeps = new LinkedHashMap<>();
	private CabinGreenhouseGrowth() { }
	private CabinGreenhouseGrowth(State state) {
		clock = state.clock();
		for (var sleep : state.sleeps()) sleeps.put(sleep.cabin(), sleep.clock());
		for (var sleep : state.groveSleeps()) groveSleeps.put(sleep.cabin(), sleep.clock());
	}
	static boolean hasPending(MinecraftServer server, UUID cabin) { return Files.exists(journal(server, cabin)); }
	static boolean hasGrovePending(MinecraftServer server, UUID cabin) { return Files.exists(groveJournal(server, cabin)); }
	boolean groveSleeping(UUID cabin) { return groveSleeps.containsKey(cabin); }
	static CabinGreenhouseGrowth get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}
	void advance(long randomSelections) { clock = Math.addExact(clock, randomSelections); setDirty(); }
	boolean sleeping(UUID cabin) { return sleeps.containsKey(cabin); }
	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			var data = get(server);
			var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
			if (pocket == null) return;
			data.advance(pocket.getGameRules().get(GameRules.RANDOM_TICK_SPEED));
			sync(server);
		});
	}
	static void sync(MinecraftServer server) {
		var data = get(server);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		if (pocket == null) return;
		syncGroves(server, data);
		for (var cabin : CabinRegistry.get(server).cabins()) {
			if (cabin.upgrades().greenhouse().level() == 0) continue;
			boolean asleep = cabin.lifecycle() == CabinLifecycle.PACKED
				&& server.getPlayerList().getPlayers().stream().noneMatch(p -> CabinReconciliation.isOccupant(p, cabin));
			if (asleep && !data.sleeps.containsKey(cabin.uuid())) {
				data.sleeps.put(cabin.uuid(), data.clock); data.setDirty();
			} else if (CabinSimulation.shouldSimulate(cabin) && (data.sleeps.containsKey(cabin.uuid()) || hasPending(server, cabin.uuid()))) {
				resume(pocket, cabin, data);
			}
		}
	}

	private static void syncGroves(MinecraftServer server, CabinGreenhouseGrowth data) {
		var grove = server.getLevel(CabinArboretum.LEVEL_KEY);
		if (grove == null) return;
		for (var cabin : CabinRegistry.get(server).cabins()) {
			if (cabin.upgrades().arboretum().level() == 0) continue;
			boolean asleep = cabin.lifecycle() == CabinLifecycle.PACKED
				&& server.getPlayerList().getPlayers().stream().noneMatch(p -> CabinReconciliation.isOccupant(p, cabin));
			if (asleep && !data.groveSleeps.containsKey(cabin.uuid())) {
				data.groveSleeps.put(cabin.uuid(), data.clock); data.setDirty();
			} else if (CabinSimulation.shouldSimulate(cabin) && (data.groveSleeps.containsKey(cabin.uuid()) || hasGrovePending(server, cabin.uuid()))) {
				resumeGrove(grove, cabin, data);
			}
		}
	}

	/**
	 * Catches a grove up after its cabin was packed: first the felled spots whose wait has passed are planted, then
	 * saplings grow and fruit ripens for the elapsed time. A receipt makes a repeat after a crash give the same grove.
	 */
	private static void resumeGrove(ServerLevel level, CabinRecord cabin, CabinGreenhouseGrowth data) {
		Path path = groveJournal(level.getServer(), cabin.uuid());
		CompoundTag receipt;
		if (Files.exists(path)) receipt = read(path);
		else {
			receipt = new CompoundTag();
			receipt.putLong("elapsed", Math.max(0, data.clock - data.groveSleeps.getOrDefault(cabin.uuid(), data.clock)));
			receipt.putLong("seed", level.getRandom().nextLong());
			// The woodland's felled stumps replant and grow too: the space around each joins the receipt.
			var space = new LinkedHashSet<>(CabinArboretum.growingSpace(cabin));
			var stumps = new ListTag();
			for (var felled : CabinWoodland.get(level.getServer()).felled(cabin.uuid())) {
				var entry = new CompoundTag();
				CabinCorridorSnapshot.putPosition(entry, "pos", felled.pos());
				entry.putString("sapling", felled.sapling().toString());
				entry.putLong("time", felled.time());
				stumps.add(entry);
				for (var pos : BlockPos.betweenClosed(felled.pos().offset(-4, -1, -4), felled.pos().offset(4, 20, 4))) space.add(pos.immutable());
			}
			receipt.put("felled", stumps);
			receipt.put("blocks", snapshot(level, space));
			write(path, receipt);
		}
		var original = restore(receipt);
		long elapsed = receipt.getLongOr("elapsed", 0);
		var stumps = new ArrayList<CabinWoodland.Felled>();
		for (var tag : receipt.getListOrEmpty("felled")) {
			var entry = (CompoundTag) tag;
			stumps.add(new CabinWoodland.Felled(CabinCorridorSnapshot.position(entry, "pos"),
				net.minecraft.resources.Identifier.parse(entry.getStringOr("sapling", "minecraft:oak_sapling")), entry.getLongOr("time", 0)));
		}
		CabinCorridors.applyWorldEffect(() -> {
			original.forEach((pos, state) -> {
				if (!level.getBlockState(pos).equals(state)) level.setBlock(pos, state, CabinCorridorSnapshot.FLAGS);
			});
			waitForLight(level, original.keySet());
			var random = RandomSource.create(receipt.getLongOr("seed", 0));
			// Elapsed time is counted in random-tick selections, randomTickSpeed per server tick.
			var growing = new LinkedHashSet<>(CabinArboretum.growingSpace(cabin));
			if (elapsed >= (long) CabinArboretumPlanting.REPLANT_DELAY * level.getGameRules().get(GameRules.RANDOM_TICK_SPEED)) {
				CabinArboretumPlanting.plantAll(level, cabin, random);
				for (var felled : stumps) if (CabinWoodland.replant(level, felled)) growing.add(felled.pos());
			}
			catchUp(level, growing, elapsed, random.nextLong());
		});
		level.getServer().saveEverything(false, true, false);
		for (var felled : stumps)
			if (!level.getBlockState(felled.pos()).isAir()) CabinWoodland.get(level.getServer()).replanted(cabin.uuid(), felled.pos());
		data.groveSleeps.remove(cabin.uuid()); data.setDirty();
		level.getServer().saveEverything(false, true, false);
		try {
			Files.delete(path);
			try (var directory = FileChannel.open(path.getParent(), StandardOpenOption.READ)) { directory.force(true); }
		} catch (java.io.IOException e) { throw new IllegalStateException("Cannot finish arboretum catch-up", e); }
	}

	private static ListTag snapshot(ServerLevel level, Set<BlockPos> volume) {
		var blocks = new ListTag();
		for (var pos : volume) {
			var entry = new CompoundTag();
			CabinCorridorSnapshot.putPosition(entry, "pos", pos);
			entry.put("state", BlockState.CODEC.encodeStart(NbtOps.INSTANCE, level.getBlockState(pos)).getOrThrow());
			blocks.add(entry);
		}
		return blocks;
	}

	private static LinkedHashMap<BlockPos, BlockState> restore(CompoundTag receipt) {
		var original = new LinkedHashMap<BlockPos, BlockState>();
		for (var tag : receipt.getListOrEmpty("blocks")) {
			var entry = (CompoundTag) tag;
			original.put(CabinCorridorSnapshot.position(entry, "pos"), BlockState.CODEC.parse(NbtOps.INSTANCE, entry.get("state")).getOrThrow());
		}
		return original;
	}

	private static void resume(ServerLevel level, CabinRecord cabin, CabinGreenhouseGrowth data) {
		Path path = journal(level.getServer(), cabin.uuid());
		CompoundTag receipt = prepare(level, cabin, data);
		var original = new LinkedHashMap<BlockPos, BlockState>();
		for (var tag : receipt.getListOrEmpty("blocks")) {
			var entry = (CompoundTag) tag;
			original.put(CabinCorridorSnapshot.position(entry, "pos"), BlockState.CODEC.parse(NbtOps.INSTANCE, entry.get("state")).getOrThrow());
		}
		CabinCorridors.applyWorldEffect(() -> {
			original.forEach((pos, state) -> {
				if (!level.getBlockState(pos).equals(state)) level.setBlock(pos, state, CabinCorridorSnapshot.FLAGS);
			});
			waitForLight(level, original.keySet());
			catchUp(level, original.keySet(), receipt.getLongOr("elapsed", 0), receipt.getLongOr("seed", 0),cabin.upgrades().livestock().apiary().bonus());
		});
		// Persist the plants before consuming elapsed time, then persist consumption before deleting the receipt.
		level.getServer().saveEverything(false, true, false);
		data.sleeps.remove(cabin.uuid()); data.setDirty();
		level.getServer().saveEverything(false, true, false);
		try {
			Files.delete(path);
			try (var directory = FileChannel.open(path.getParent(), StandardOpenOption.READ)) { directory.force(true); }
		} catch (java.io.IOException e) { throw new IllegalStateException("Cannot finish greenhouse catch-up", e); }
	}

	static CompoundTag prepare(ServerLevel level, CabinRecord cabin, CabinGreenhouseGrowth data) {
		Path path = journal(level.getServer(), cabin.uuid());
		CompoundTag receipt;
		if (Files.exists(path)) receipt = read(path);
		else {
			receipt = new CompoundTag();
			receipt.putLong("elapsed", Math.max(0, data.clock - data.sleeps.get(cabin.uuid())));
			receipt.putLong("seed", level.getRandom().nextLong());
			var blocks = new ListTag();
			for (var pos : CabinGreenhouse.space(cabin, cabin.upgrades().greenhouse().level()).volume(cabin.cellIndex())) {
				var entry = new CompoundTag();
				CabinCorridorSnapshot.putPosition(entry, "pos", pos);
				entry.put("state", BlockState.CODEC.encodeStart(NbtOps.INSTANCE, level.getBlockState(pos)).getOrThrow());
				blocks.add(entry);
			}
			receipt.put("blocks", blocks);
			write(path, receipt);
		}
		return receipt;
	}

	static void waitForLight(ServerLevel level, Set<BlockPos> volume) {
		var chunks = volume.stream().map(pos -> new net.minecraft.world.level.ChunkPos(pos.getX() >> 4, pos.getZ() >> 4)).collect(java.util.stream.Collectors.toSet());
		for (var chunk : chunks) {
			level.getChunk(chunk.x(), chunk.z());
			var future = level.getChunkSource().getLightEngine().waitForPendingTasks(chunk.x(), chunk.z());
			level.getServer().managedBlock(future::isDone);
			future.join();
		}
	}

	/** How many times catch-up tries to grow a sapling's tree before deciding it has no room. */
	static final int TREE_ATTEMPTS = 8;

	static void catchUp(ServerLevel level, Set<BlockPos> volume, long elapsed, long seed) {
		catchUp(level,volume,elapsed,seed,0);
	}

	private static void catchUp(ServerLevel level, Set<BlockPos> volume, long elapsed, long seed,int bonus) {
		var random = RandomSource.create(seed);
		// A block receives randomTickSpeed / 4096 random ticks per server tick on average.
		int rounds = (int) Math.min(8192, elapsed / 4096 + (random.nextDouble() < (elapsed % 4096) / 4096.0 ? 1 : 0));
		// A tree's height is random, so a sapling tries a few times; after that it waits rather than trying every round.
		java.util.Map<BlockPos, Integer> failedTrees = new java.util.HashMap<>();
		for (int round = 0; round < rounds; round++) {
			boolean growing = false;
			for (var pos : volume) {
				if (!tick(level, pos, random, failedTrees)) continue;
				growing = true;
				// Rich ground gives the plant on it an extra tick, as it does while the cabin is deployed (B-0054).
				if (RichSoil.isRich(level.getBlockState(pos.below()))) tick(level, pos, random, failedTrees);
				if (bonus>0 && Apiary.pollinates(level.getBlockState(pos)) && random.nextInt(100)<bonus) tick(level,pos,random,failedTrees);
			}
			if (!growing) break;
		}
	}

	/** Gives one plant one catch-up random tick. Returns whether it could still grow, and so was ticked. */
	private static boolean tick(ServerLevel level, BlockPos pos, RandomSource random, java.util.Map<BlockPos, Integer> failedTrees) {
		var state = level.getBlockState(pos);
		if (!canProgress(level, pos, state) || !state.canSurvive(level, pos) || !state.isRandomlyTicking()) return false;
		if (state.getBlock() instanceof SaplingBlock sapling) {
			if (failedTrees.getOrDefault(pos, 0) >= TREE_ATTEMPTS) return false;
			if (level.getMaxLocalRawBrightness(pos.above()) >= 9 && random.nextInt(7) == 0) {
				boolean lastStage = state.getValue(net.minecraft.world.level.block.SaplingBlock.STAGE) == 1;
				sapling.advanceTree(level, pos, state, random);
				if (lastStage && level.getBlockState(pos).is(sapling)) failedTrees.merge(pos.immutable(), 1, Integer::sum);
			}
			return true;
		}
		if (state.is(Blocks.SUGAR_CANE) || state.is(Blocks.CACTUS)) {
			if (level.getBlockState(pos.above()).is(state.getBlock())) return false;
			int height = 1;
			while (height < 3 && level.getBlockState(pos.below(height)).is(state.getBlock())) height++;
			if (height >= 3) return false;
		}
		state.randomTick(level, pos, random);
		return true;
	}

	static boolean canProgress(ServerLevel level, BlockPos pos, BlockState state) {
		// Fruit-tree leaves that never bear fruit do not keep catch-up going either.
		if (state.getBlock() instanceof FruitingLeavesBlock && !FruitingLeavesBlock.bears(pos)) return false;
		// A tall crop with no room above waits, so it does not keep catch-up going.
		if (state.getBlock() instanceof FieldCropBlock crop && !crop.isMaxAge(state) && !crop.canGrowTo(level, pos, crop.getAge(state) + 1)) return false;
		var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		if (id.getNamespace().equals("farmersdelight")) {
			if (id.getPath().equals("budding_tomatoes")) return true;
			if (id.getPath().equals("rice") && level.getBlockState(pos.above()).isAir()) return true;
		}
		return canProgress(state);
	}

	static boolean canProgress(BlockState state) {
		Block block = state.getBlock();
		var id = BuiltInRegistries.BLOCK.getKey(block);
		boolean supported = id.getNamespace().equals("minecraft") && (block instanceof CropBlock || block instanceof StemBlock || block instanceof PitcherCropBlock
			|| block instanceof SweetBerryBushBlock || block instanceof CocoaBlock || block instanceof NetherWartBlock)
			|| id.getNamespace().equals("farmersdelight") && FARMERS_DELIGHT_CROPS.contains(id.getPath())
			|| id.getNamespace().equals(PortablePocketCabin.MOD_ID) && block instanceof CookingPlant;
		if (state.is(Blocks.BAMBOO_SAPLING)) return true;
		// Saplings, vanilla and fruit trees alike, grow into their tree, and cinnamon and palm trunks grow bark back or fill with sap.
		if (block instanceof SaplingBlock) return true;
		if (block instanceof HarvestTrunkBlock) return !state.getValue(HarvestTrunkBlock.READY);
		if (id.getNamespace().equals("minecraft") && (block instanceof SugarCaneBlock || block instanceof CactusBlock)) return true;
		if (id.getNamespace().equals("minecraft") && block instanceof BambooStalkBlock) return state.getValue(BambooStalkBlock.STAGE) == 0;
		if (id.getNamespace().equals("minecraft") && block instanceof GrowingPlantHeadBlock head) return !head.isMaxAge(state);
		if (!supported) return false;
		for (var property : state.getProperties())
			if (property instanceof IntegerProperty age && age.getName().equals("age"))
				return state.getValue(age) < age.getPossibleValues().stream().mapToInt(Integer::intValue).max().orElse(0);
		return false;
	}
	private static Path groveJournal(MinecraftServer server, UUID cabin) {
		return server.getWorldPath(LevelResource.ROOT).resolve("data/portable_pocket_cabin/arboretum_growth/" + cabin + ".nbt");
	}
	private static Path journal(MinecraftServer server, UUID cabin) {
		return server.getWorldPath(LevelResource.ROOT).resolve("data/portable_pocket_cabin/greenhouse_growth/" + cabin + ".nbt");
	}
	private static CompoundTag read(Path path) {
		try { return Objects.requireNonNull(NbtIo.read(path)); }
		catch (java.io.IOException e) { throw new IllegalStateException("Cannot read greenhouse catch-up", e); }
	}
	private static void write(Path path, CompoundTag receipt) {
		try {
			Files.createDirectories(path.getParent());
			Path temporary = path.resolveSibling(path.getFileName() + ".tmp");
			NbtIo.write(receipt, temporary);
			try (var file = FileChannel.open(temporary, StandardOpenOption.WRITE)) { file.force(true); }
			Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			try (var directory = FileChannel.open(path.getParent(), StandardOpenOption.READ)) { directory.force(true); }
		} catch (java.io.IOException e) { throw new IllegalStateException("Cannot persist greenhouse catch-up", e); }
	}
}
