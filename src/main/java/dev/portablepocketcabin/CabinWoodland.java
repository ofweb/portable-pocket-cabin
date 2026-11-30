package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.Container;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import java.util.*;

/**
 * The woodland's slow regrowth (B-0023 S5). It remembers what players placed in the woodland, where they dug its ground
 * and where they felled its trees. Felled trees replant after 30 seconds. Each time a woodland becomes empty, a third
 * of the placed blocks (containers after four cycles) vanish without drops, a third of the dug ground comes back, and
 * floating tree remnants go. The cultivated grove is never touched.
 */
public final class CabinWoodland extends SavedData {
	/** Game ticks a felled tree waits before it is replanted: 30 seconds. */
	static final int REPLANT_DELAY = 600;
	/** Cycles a placed container survives before it may be reclaimed. */
	static final int CONTAINER_GRACE = 4;

	record Placed(BlockPos pos, Identifier block, int cycles) {
		static final Codec<Placed> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Placed::pos),
			Identifier.CODEC.fieldOf("block").forGetter(Placed::block),
			Codec.INT.fieldOf("cycles").forGetter(Placed::cycles)).apply(i, Placed::new));
	}

	record Felled(BlockPos pos, Identifier sapling, long time) {
		static final Codec<Felled> CODEC = RecordCodecBuilder.create(i -> i.group(
			BlockPos.CODEC.fieldOf("pos").forGetter(Felled::pos),
			Identifier.CODEC.fieldOf("sapling").forGetter(Felled::sapling),
			Codec.LONG.fieldOf("time").forGetter(Felled::time)).apply(i, Felled::new));
	}

	/** One cabin's woodland: placed blocks oldest first, dug ground, felled stumps, and whether it was visited. */
	static final class Woodland {
		final LinkedHashMap<BlockPos, Placed> placed = new LinkedHashMap<>();
		final LinkedHashSet<BlockPos> dug = new LinkedHashSet<>();
		final LinkedHashMap<BlockPos, Felled> felled = new LinkedHashMap<>();
		boolean visited;

		boolean idle() { return placed.isEmpty() && dug.isEmpty() && felled.isEmpty() && !visited; }
	}

	private record Saved(UUID cabin, List<Placed> placed, List<BlockPos> dug, List<Felled> felled, boolean visited) {
		static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
			UUIDUtil.STRING_CODEC.fieldOf("cabin").forGetter(Saved::cabin),
			Placed.CODEC.listOf().optionalFieldOf("placed", List.of()).forGetter(Saved::placed),
			BlockPos.CODEC.listOf().optionalFieldOf("dug", List.of()).forGetter(Saved::dug),
			Felled.CODEC.listOf().optionalFieldOf("felled", List.of()).forGetter(Saved::felled),
			Codec.BOOL.optionalFieldOf("visited", false).forGetter(Saved::visited)).apply(i, Saved::new));
	}

	static final Codec<CabinWoodland> CODEC = Saved.CODEC.listOf().xmap(CabinWoodland::new, data -> data.woodlands.entrySet().stream()
		.filter(e -> !e.getValue().idle())
		.map(e -> new Saved(e.getKey(), List.copyOf(e.getValue().placed.values()), List.copyOf(e.getValue().dug),
			List.copyOf(e.getValue().felled.values()), e.getValue().visited)).toList());
	private static final SavedDataType<CabinWoodland> TYPE = new SavedDataType<>(
		PortablePocketCabin.id("woodland_reclamation"), CabinWoodland::new, CODEC, DataFixTypes.SAVED_DATA_COMMAND_STORAGE);

	private final Map<UUID, Woodland> woodlands = new LinkedHashMap<>();

	private CabinWoodland() { }

	private CabinWoodland(List<Saved> saved) {
		for (var each : saved) {
			var woodland = new Woodland();
			each.placed().forEach(placed -> woodland.placed.put(placed.pos(), placed));
			woodland.dug.addAll(each.dug());
			each.felled().forEach(felled -> woodland.felled.put(felled.pos(), felled));
			woodland.visited = each.visited();
			woodlands.put(each.cabin(), woodland);
		}
	}

	static CabinWoodland get(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(TYPE); }

	Woodland woodland(UUID cabin) { return woodlands.computeIfAbsent(cabin, ignored -> new Woodland()); }

	static void register() {
		PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, entity) -> {
			if (level instanceof ServerLevel server) broken(server, pos, state);
		});
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) tick(server);
		});
	}

	/** The cabin whose woodland holds this position, outside its cultivated grove; null elsewhere. */
	private static CabinRecord woodlandCabin(ServerLevel level, BlockPos pos) {
		if (!CabinArboretum.isArboretum(level)) return null;
		var cabin = CabinArboretum.cabinAt(level.getServer(), pos).orElse(null);
		if (cabin == null) return null;
		var r = CabinArboretum.relative(cabin, pos);
		int size = cabin.upgrades().arboretum().level();
		return CabinArboretum.inside(size, r) || CabinArboretum.isShell(size, r) || WoodlandLandmarks.isLandmark(pos) ? null : cabin;
	}

	/** The block the woodland itself has at a position: its ground, pond water, or air. */
	static BlockState natural(BlockPos pos) {
		return WoodlandGenerator.block(pos.getY(), WoodlandLayout.column(pos.getX(), pos.getZ()));
	}

	public static void placed(ServerLevel level, BlockPos pos) {
		var cabin = woodlandCabin(level, pos);
		if (cabin == null) return;
		var data = get(level.getServer());
		var state = level.getBlockState(pos);
		if (state.isAir()) return;
		var woodland = data.woodland(cabin.uuid());
		woodland.placed.remove(pos);
		woodland.placed.put(pos.immutable(), new Placed(pos.immutable(), BuiltInRegistries.BLOCK.getKey(state.getBlock()), 0));
		woodland.visited = true;
		data.setDirty();
	}

	static void broken(ServerLevel level, BlockPos pos, BlockState state) {
		var cabin = woodlandCabin(level, pos);
		if (cabin == null) return;
		var data = get(level.getServer());
		var woodland = data.woodland(cabin.uuid());
		woodland.visited = true;
		if (woodland.placed.remove(pos) != null) { data.setDirty(); return; }
		var natural = natural(pos);
		if (!natural.isAir() && (state.getBlock() == natural.getBlock() || isGround(state))) woodland.dug.add(pos.immutable());
		else if (state.is(BlockTags.LOGS) && isGround(level.getBlockState(pos.below()))) {
			var sapling = sapling(pos, state);
			if (sapling != null) woodland.felled.put(pos.immutable(), new Felled(pos.immutable(),
				BuiltInRegistries.ITEM.getKey(sapling), level.getServer().overworld().getGameTime()));
		}
		data.setDirty();
	}

	private static boolean isGround(BlockState state) {
		// The dirt tag no longer holds grass, so the woodland's grassy and mossy grounds are named too.
		return state.is(BlockTags.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM)
			|| state.is(Blocks.MOSS_BLOCK) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH) || state.is(Blocks.STONE)
			|| state.is(Blocks.SAND) || state.is(Blocks.GRAVEL) || state.is(Blocks.SNOW_BLOCK);
	}

	/** The sapling a felled tree replants from: an orchard's own tree at its row places, else by the log's kind. */
	static Item sapling(BlockPos pos, BlockState log) {
		String orchard = WoodlandGenerator.orchardTree(pos.getX(), pos.getZ());
		if (orchard != null) {
			var item = BuiltInRegistries.ITEM.getValue(PortablePocketCabin.id(orchard + "_sapling"));
			if (item != Items.AIR) return item;
		}
		String path = BuiltInRegistries.BLOCK.getKey(log.getBlock()).getPath().replace("stripped_", "").replace("_log", "").replace("_wood", "");
		return switch (path) {
			case "oak" -> Items.OAK_SAPLING;
			case "birch" -> Items.BIRCH_SAPLING;
			case "spruce" -> Items.SPRUCE_SAPLING;
			case "dark_oak" -> Items.DARK_OAK_SAPLING;
			case "pale_oak" -> Items.PALE_OAK_SAPLING;
			case "cherry" -> Items.CHERRY_SAPLING;
			case "jungle" -> Items.JUNGLE_SAPLING;
			case "acacia" -> Items.ACACIA_SAPLING;
			case "mangrove" -> Items.MANGROVE_PROPAGULE;
			default -> null;
		};
	}

	/** Replants a felled tree if its stump's place is free and its ground can hold the sapling. */
	static boolean replant(ServerLevel level, Felled felled) {
		var item = BuiltInRegistries.ITEM.getValue(felled.sapling());
		if (!(item instanceof BlockItem block)) return true;
		var sapling = block.getBlock().defaultBlockState();
		if (!CabinArboretumPlanting.free(level, felled.pos()) || !sapling.canSurvive(level, felled.pos())) return false;
		level.setBlock(felled.pos(), sapling, Block.UPDATE_ALL);
		return true;
	}

	private static void tick(MinecraftServer server) {
		var level = server.getLevel(CabinArboretum.LEVEL_KEY);
		if (level == null) return;
		var data = get(server);
		long now = server.overworld().getGameTime();
		for (var cabin : CabinRegistry.get(server).cabins()) {
			if (cabin.upgrades().arboretum().level() == 0) continue;
			boolean present = level.players().stream().anyMatch(player -> CabinArboretum.regionAt(player.blockPosition()).orElse(-1L) == cabin.cellIndex());
			var woodland = data.woodlands.get(cabin.uuid());
			if (present) {
				var visited = data.woodland(cabin.uuid());
				if (!visited.visited) { visited.visited = true; data.setDirty(); }
			} else if (woodland != null && woodland.visited) {
				cycle(level, woodland);
				data.setDirty();
			}
			if (woodland == null || !CabinSimulation.shouldSimulate(cabin)) continue;
			for (var felled : List.copyOf(woodland.felled.values())) {
				if (now - felled.time() < REPLANT_DELAY || !level.isLoaded(felled.pos())) continue;
				if (replant(level, felled)) { woodland.felled.remove(felled.pos()); data.setDirty(); }
			}
		}
	}

	/** One reclamation cycle, as a woodland becomes empty. */
	static void cycle(ServerLevel level, Woodland woodland) {
		// Placed blocks still there, containers only after their grace; a third, rounded up, go without drops, oldest first.
		var eligible = new ArrayList<Placed>();
		for (var placed : List.copyOf(woodland.placed.values())) {
			var state = level.getBlockState(placed.pos());
			if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(placed.block())) { woodland.placed.remove(placed.pos()); continue; }
			boolean container = level.getBlockEntity(placed.pos()) instanceof Container;
			if (!container || placed.cycles() >= CONTAINER_GRACE) eligible.add(placed);
		}
		for (var placed : eligible.subList(0, (eligible.size() + 2) / 3)) {
			if (level.getBlockEntity(placed.pos()) instanceof Container container) container.clearContent();
			level.setBlock(placed.pos(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL | Block.UPDATE_SUPPRESS_DROPS);
			woodland.placed.remove(placed.pos());
		}
		// Dug ground: what is still missing, nearest the surface first, unless a placed block stands there; a third come back.
		var missing = new ArrayList<BlockPos>();
		for (var pos : List.copyOf(woodland.dug)) {
			var state = level.getBlockState(pos);
			if (woodland.placed.containsKey(pos)) continue;
			if (!state.isAir() && !(state.is(Blocks.WATER) && !natural(pos).is(Blocks.WATER))) { woodland.dug.remove(pos); continue; }
			missing.add(pos);
		}
		missing.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed());
		for (var pos : missing.subList(0, (missing.size() + 2) / 3)) {
			level.setBlock(pos, natural(pos), Block.UPDATE_ALL);
			woodland.dug.remove(pos);
		}
		// Felled trees leave no floating logs behind, nor the loose leaves around them.
		for (var felled : woodland.felled.values()) removeRemnants(level, felled.pos());
		woodland.placed.replaceAll((pos, placed) -> new Placed(placed.pos(), placed.block(), placed.cycles() + 1));
		woodland.visited = false;
	}

	/** Removes logs near a stump that no longer stand on the ground, with the loose leaves near them. */
	static void removeRemnants(ServerLevel level, BlockPos stump) {
		var logs = new HashSet<BlockPos>();
		for (var pos : BlockPos.betweenClosed(stump.offset(-6, 0, -6), stump.offset(6, 24, 6)))
			if (level.getBlockState(pos).is(BlockTags.LOGS)) logs.add(pos.immutable());
		var grounded = new HashSet<BlockPos>();
		var queue = new ArrayDeque<BlockPos>();
		for (var log : logs) {
			var below = level.getBlockState(log.below());
			if (!below.isAir() && !below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES)) { grounded.add(log); queue.add(log); }
		}
		while (!queue.isEmpty()) {
			var log = queue.poll();
			for (var next : BlockPos.betweenClosed(log.offset(-1, -1, -1), log.offset(1, 1, 1)))
				if (logs.contains(next) && grounded.add(next.immutable())) queue.add(next.immutable());
		}
		var removed = new ArrayList<BlockPos>();
		for (var log : logs) if (!grounded.contains(log)) {
			level.setBlock(log, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
			removed.add(log);
		}
		for (var log : removed)
			for (var pos : BlockPos.betweenClosed(log.offset(-4, -4, -4), log.offset(4, 4, 4))) {
				var state = level.getBlockState(pos);
				if (state.getBlock() instanceof LeavesBlock && !state.getValue(LeavesBlock.PERSISTENT)
					&& grounded.stream().noneMatch(kept -> kept.distManhattan(pos) <= 4))
					level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS);
			}
	}

	/** The felled stumps of a cabin's woodland, for catch-up. */
	List<Felled> felled(UUID cabin) {
		var woodland = woodlands.get(cabin);
		return woodland == null ? List.of() : List.copyOf(woodland.felled.values());
	}

	void replanted(UUID cabin, BlockPos pos) {
		var woodland = woodlands.get(cabin);
		if (woodland != null && woodland.felled.remove(pos) != null) setDirty();
	}
}
