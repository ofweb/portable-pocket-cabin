package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.*;

/**
 * The arboretum grove (B-0023 part 1). Each cabin's grove lies in its own region of the arboretum dimension, reached
 * through a door in the west corridor. Grove positions are relative to the region's anchor: the inside of the exit
 * door, on the grass floor. x runs east, z runs south, and y 0 is the grass.
 */
public final class CabinArboretum {
	static final ResourceKey<Level> LEVEL_KEY = ResourceKey.create(Registries.DIMENSION, PortablePocketCabin.id("arboretum"));
	static final int[] SIZES = {0, 7, 19, 29, 29};
	static final int[] HEIGHTS = {0, 9, 12, 15, 15};
	/** The last size, Woodlands, opens the 29x29 grove into the woodland around it. */
	static final int OPEN = 4;
	/** Half the transition square around the core centre, (0, 0, 14): 51x51. */
	static final int TRANSITION = 25;
	static final BlockPos CORE_CENTRE = new BlockPos(0, 0, 14);
	static final int REGION_SPACING = 32_768;
	static final int REGION_COLUMNS = 1_800;
	static final int REGION_ORIGIN = -(REGION_COLUMNS - 1) * (REGION_SPACING / 2);
	static final int FLOOR_Y = 64;
	/** The grid spots' x and z offsets; a size uses those inside its floor with a block to spare before the walls. */
	private static final int[] GRID_X = {-10, -6, -2, 2, 6, 10};
	private static final int[] GRID_Z = {1, 5, 9, 13, 17, 21, 25};
	static final BlockPos EXIT = new BlockPos(0, 1, -1);
	static final BlockPos ARRIVAL = new BlockPos(0, 1, 0);
	static final BlockPos BOARD = new BlockPos(1, 1, 0);
	private CabinArboretum() { }

	// Regions

	static boolean hasRegion(CabinRecord cabin) {
		return cabin.cellIndex() < (long) REGION_COLUMNS * REGION_COLUMNS;
	}

	static BlockPos anchor(long cellIndex) {
		if (cellIndex < 0 || cellIndex >= (long) REGION_COLUMNS * REGION_COLUMNS)
			throw new IllegalArgumentException("Cabin has no arboretum region: " + cellIndex);
		int column = (int) (cellIndex % REGION_COLUMNS), row = (int) (cellIndex / REGION_COLUMNS);
		return new BlockPos(REGION_ORIGIN + column * REGION_SPACING, FLOOR_Y, REGION_ORIGIN + row * REGION_SPACING);
	}

	/** The cell index whose region holds this position, if any. */
	static OptionalLong regionAt(BlockPos pos) {
		long column = Math.floorDiv((long) pos.getX() - REGION_ORIGIN + REGION_SPACING / 2, REGION_SPACING);
		long row = Math.floorDiv((long) pos.getZ() - REGION_ORIGIN + REGION_SPACING / 2, REGION_SPACING);
		if (column < 0 || column >= REGION_COLUMNS || row < 0 || row >= REGION_COLUMNS) return OptionalLong.empty();
		return OptionalLong.of(row * REGION_COLUMNS + column);
	}

	static Optional<CabinRecord> cabinAt(MinecraftServer server, BlockPos pos) {
		var cell = regionAt(pos);
		return cell.isEmpty() ? Optional.empty() : CabinRegistry.get(server).findByCell(cell.getAsLong())
			.filter(cabin -> cabin.upgrades().arboretum().level() > 0);
	}

	static ServerLevel level(MinecraftServer server) {
		ServerLevel level = server.getLevel(LEVEL_KEY);
		if (level == null) throw new IllegalStateException("The arboretum dimension is unavailable");
		return level;
	}

	public static boolean isArboretum(Level level) { return level.dimension().equals(LEVEL_KEY); }

	// Grove geometry

	static int half(int level) { return (SIZES[level] - 1) / 2; }

	/** Grove-relative position of a world position in the cabin's region. */
	static BlockPos relative(CabinRecord cabin, BlockPos pos) { return pos.subtract(anchor(cabin.cellIndex())); }

	static BlockPos world(CabinRecord cabin, BlockPos relative) { return anchor(cabin.cellIndex()).offset(relative); }

	/** Inside the walls, roof and foundation: the floor, its dirt, and the open space above. An open grove has no roof. */
	static boolean inside(int level, BlockPos r) {
		int half = half(level);
		return Math.abs(r.getX()) <= half && r.getZ() >= 0 && r.getZ() < SIZES[level] && r.getY() >= -2
			&& (level >= OPEN || r.getY() <= HEIGHTS[level]);
	}

	/** The grove's block, shell included; for an open grove, the whole 51x51 transition around it. */
	static boolean inVolume(int level, BlockPos r) {
		if (level >= OPEN) return Math.abs(r.getX()) <= TRANSITION + 1 && Math.abs(r.getZ() - CORE_CENTRE.getZ()) <= TRANSITION + 1
			&& r.getY() >= -3 && r.getY() <= HEIGHTS[level] + 24;
		int half = half(level);
		return Math.abs(r.getX()) <= half + 1 && r.getZ() >= -1 && r.getZ() <= SIZES[level] && r.getY() >= -3 && r.getY() <= HEIGHTS[level] + 1;
	}

	/** The protected structure: walls, roof and foundation; once open, only the freestanding north wall and the foundation. */
	static boolean isShell(int level, BlockPos r) {
		if (level >= OPEN) {
			int half = half(level);
			return r.getZ() == -1 && Math.abs(r.getX()) <= half + 1 && r.getY() >= -3 && r.getY() <= HEIGHTS[level] + 1
				|| r.getY() == -3 && Math.abs(r.getX()) <= half && r.getZ() >= 0 && r.getZ() < SIZES[level];
		}
		return inVolume(level, r) && !inside(level, r);
	}

	static List<BlockPos> grid(int level) {
		var result = new ArrayList<BlockPos>();
		int half = half(level);
		for (int z : GRID_Z) for (int x : GRID_X)
			if (Math.abs(x) <= half - 1 && z <= SIZES[level] - 2) result.add(new BlockPos(x, 1, z));
		return List.copyOf(result);
	}

	/** Grid spots in world positions for the cabin's current grove, with the transition spots once it is open. */
	static List<BlockPos> spots(CabinRecord cabin) {
		int level = cabin.upgrades().arboretum().level();
		if (level == 0) return List.of();
		var result = new ArrayList<BlockPos>();
		for (var r : grid(level)) result.add(world(cabin, r));
		if (level >= OPEN) for (var spot : transition(cabin.cellIndex())) result.add(world(cabin, spot.pos()));
		return List.copyOf(result);
	}

	/**
	 * A transition spot: the grid continued out to 51x51, each spot pushed further off the grid the further out it lies,
	 * and planted with the selected types or with the nearby woodland's own trees, the woodland's share growing outward.
	 */
	record TransitionSpot(BlockPos pos, boolean selected, WoodlandLayout.Kind woodland) { }

	private static final Map<Long, List<TransitionSpot>> TRANSITIONS = new java.util.concurrent.ConcurrentHashMap<>();

	/** The transition spots of the grove in this cell's region. Where each spot leads depends on its own woodland. */
	static List<TransitionSpot> transition(long cell) {
		return TRANSITIONS.computeIfAbsent(cell, CabinArboretum::buildTransition);
	}

	private static List<TransitionSpot> buildTransition(long cell) {
		var anchor = anchor(cell);
		var result = new ArrayList<TransitionSpot>();
		int centreZ = CORE_CENTRE.getZ();
		for (int x = -TRANSITION + 3; x <= TRANSITION - 1; x += 4) for (int z = centreZ - TRANSITION; z <= centreZ + TRANSITION - 1; z += 4) {
			// The lattice continues the core grid: x two more than a multiple of four, z one more.
			if (Math.floorMod(x, 4) != 2 || Math.floorMod(z, 4) != 1) continue;
			if (Math.abs(x) <= 14 && z >= -1 && z <= 29) continue;
			int out = Math.max(Math.abs(x) - 14, Math.max(-1 - z, z - 29));
			double share = Math.clamp(1 - out / 12.0, 0, 1);
			long h = (long) x * 0x9E3779B97F4A7C15L ^ (long) z * 0xC2B2AE3D27D4EB4FL;
			h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 31;
			int jitter = (int) Math.round(2 * Math.min(1, out / 12.0));
			int jx = jitter == 0 ? 0 : (int) Math.floorMod(h, 2L * jitter + 1) - jitter;
			int jz = jitter == 0 ? 0 : (int) Math.floorMod(h >>> 16, 2L * jitter + 1) - jitter;
			var pos = new BlockPos(x + jx, 1, z + jz);
			if (Math.abs(pos.getX()) > TRANSITION || Math.abs(pos.getZ() - centreZ) > TRANSITION) continue;
			// Keep the freestanding wall clear of trunks.
			if (Math.abs(pos.getZ() + 1) <= 1 && Math.abs(pos.getX()) <= 16) continue;
			boolean selected = Math.floorMod(h >>> 32, 1000) < share * 1000;
			// The woodland that lies beyond this spot, in the direction it faces from the core.
			double length = Math.sqrt(x * x + (double) (z - centreZ) * (z - centreZ));
			var kind = WoodlandLayout.kind(anchor.getX() + (int) Math.round(x / length * 60),
				anchor.getZ() + centreZ + (int) Math.round((z - centreZ) / length * 60));
			result.add(new TransitionSpot(pos, selected, kind));
		}
		return List.copyOf(result);
	}

	/** The transition spot at this grove-relative position, if any. */
	static Optional<TransitionSpot> transitionSpot(CabinRecord cabin, BlockPos r) {
		if (cabin.upgrades().arboretum().level() < OPEN) return Optional.empty();
		return transition(cabin.cellIndex()).stream().filter(spot -> spot.pos().equals(r)).findFirst();
	}

	static boolean isSpot(CabinRecord cabin, BlockPos pos) { return spots(cabin).contains(pos); }

	/** The wall torches lighting the grove's edges at night, keyed by position, each facing away from its wall. */
	static Map<BlockPos, Direction> torches(int level) {
		var result = new LinkedHashMap<BlockPos, Direction>();
		if (level >= OPEN) {
			torches(level - 1).forEach((r, facing) -> { if (r.getZ() == 0) result.put(r, facing); });
			return result;
		}
		int half = half(level), size = SIZES[level];
		for (int z = 3; z < size; z += 4) {
			result.put(new BlockPos(-half, 3, z), Direction.EAST);
			result.put(new BlockPos(half, 3, z), Direction.WEST);
		}
		for (int x = 4; x <= half; x += 4) {
			for (int side : new int[]{-x, x}) {
				result.put(new BlockPos(side, 3, size - 1), Direction.NORTH);
				result.put(new BlockPos(side, 3, 0), Direction.SOUTH);
			}
		}
		result.put(new BlockPos(0, 3, size - 1), Direction.NORTH);
		return result;
	}

	/** The blocks a new grove of this size is built from. */
	static Map<BlockPos, BlockState> defaults(CabinRecord cabin, int level) {
		var result = new LinkedHashMap<BlockPos, BlockState>();
		int half = half(level), size = SIZES[level], height = HEIGHTS[level];
		var palette = cabin.palette();
		for (int x = -half - 1; x <= half + 1; x++) for (int z = -1; z <= size; z++) for (int y = -3; y <= height + 1; y++) {
			var r = new BlockPos(x, y, z);
			boolean side = Math.abs(x) == half + 1, end = z == -1 || z == size;
			BlockState state;
			// The north wall, with the door and board, is wooden; the others are glass above a wooden sill, between log posts.
			if (side && end) state = palette.walls().structuralWoodBlock().defaultBlockState();
			else if (z == -1 || (side || end) && y <= 0) state = palette.walls().planksBlock().defaultBlockState();
			else if (side || end) state = Blocks.GLASS.defaultBlockState();
			else if (y == -3) state = palette.floor().planksBlock().defaultBlockState();
			else if (y == height + 1) state = Blocks.GLASS.defaultBlockState();
			else if (y == 0) state = Blocks.GRASS_BLOCK.defaultBlockState();
			else if (y < 0) state = Blocks.DIRT.defaultBlockState();
			else state = Blocks.AIR.defaultBlockState();
			if (state.hasProperty(RotatedPillarBlock.AXIS)) state = state.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
			result.put(r, state);
		}
		torches(level).forEach((r, facing) -> result.put(r, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, facing)));
		var door = ArboretumBlocks.GROVE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)
			.setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
		result.put(EXIT, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
		result.put(EXIT.above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
		result.put(BOARD, ArboretumBlocks.PLANTING_BOARD.defaultBlockState());
		return result;
	}

	// The cabin's arboretum door

	/** The lower half of the arboretum door, in the west corridor's south wall. */
	static BlockPos door(CabinRecord cabin) {
		return PocketDimension.cellCenter(cabin.cellIndex()).offset(-cabin.progression().generalSize() / 2 - 29, 1, 2);
	}

	static Map<BlockPos, BlockState> doorBlocks(CabinRecord cabin) {
		var door = ArboretumBlocks.ARBORETUM_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH)
			.setValue(DoorBlock.HINGE, DoorHingeSide.LEFT);
		return Map.of(door(cabin), door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER),
			door(cabin).above(), door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
	}

	// Purchases

	static CabinUpgradeService.Outcome validate(ServerLevel pocket, CabinRecord cabin, int target) {
		int current = cabin.upgrades().arboretum().level();
		if (target != current + 1) return CabinUpgradeService.Outcome.failure("The arboretum requires the previous size.");
		if (!hasRegion(cabin)) return CabinUpgradeService.Outcome.failure("This world has no arboretum space left.");
		if (CabinGreenhouseGrowth.hasGrovePending(pocket.getServer(), cabin.uuid()))
			return CabinUpgradeService.Outcome.failure("Arboretum catch-up is in progress.");
		if (current == 0) {
			var corridor = CabinCorridors.validateInstall(pocket, cabin, CabinCorridor.WEST);
			if (!corridor.success()) return corridor;
			var shell = CabinCorridorLayout.blocks(cabin.cellIndex(), cabin.progression().generalSize(), cabin.palette(), CabinCorridor.WEST);
			for (var pos : doorBlocks(cabin).keySet()) {
				var state = pocket.getBlockState(pos);
				if (!state.isAir() && !state.equals(shell.get(pos)))
					return CabinUpgradeService.Outcome.failure("The arboretum door is obstructed at " + pos.toShortString());
			}
		}
		var grove = level(pocket.getServer());
		// Opening the grove builds nothing new: it only takes walls and roof away.
		if (target >= OPEN) return CabinUpgradeService.Outcome.success("");
		for (var entry : defaults(cabin, target).entrySet()) {
			var r = entry.getKey();
			if (current > 0 && inVolume(current, r)) continue;
			var pos = world(cabin, r);
			grove.getChunk(pos);
			if (!natural(grove.getBlockState(pos)))
				return CabinUpgradeService.Outcome.failure("Arboretum growth is obstructed at " + pos.toShortString());
		}
		return CabinUpgradeService.Outcome.success("");
	}

	/** The woodland's own ground and plants, which the grove may build over. */
	static boolean natural(BlockState state) {
		return state.isAir() || state.canBeReplaced() || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT) || state.is(Blocks.STONE)
			|| state.is(Blocks.SAND) || state.is(Blocks.BEDROCK);
	}

	static void install(ServerLevel pocket, CabinRecord cabin, CabinUpgradeState.Installation installation) {
		var grove = level(pocket.getServer());
		int from = installation.expectedState(), to = installation.targetState();
		if (to >= OPEN) {
			CabinCorridors.applyWorldEffect(() -> open(grove, cabin));
			pocket.getServer().saveEverything(false, true, false);
			return;
		}
		CabinCorridors.applyWorldEffect(() -> {
			if (from == 0) {
				if (!cabin.progression().corridors().contains(CabinCorridor.WEST))
					CabinCorridorLayout.blocks(cabin.cellIndex(), cabin.progression().generalSize(), cabin.palette(), CabinCorridor.WEST)
						.forEach((pos, state) -> pocket.setBlock(pos, state, CabinCorridorSnapshot.FLAGS));
				doorBlocks(cabin).forEach((pos, state) -> pocket.setBlock(pos, state, CabinCorridorSnapshot.FLAGS));
			}
			// Old torches hang on walls that are about to open up; take them down first.
			if (from > 0) torches(from).keySet().forEach(r -> {
				var pos = world(cabin, r);
				if (grove.getBlockState(pos).is(Blocks.WALL_TORCH)) grove.setBlock(pos, Blocks.AIR.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			});
			for (var entry : defaults(cabin, to).entrySet()) {
				var r = entry.getKey();
				// Everything inside the old grove stays as the household left it.
				if (from > 0 && inside(from, r) && !torches(to).containsKey(r)) continue;
				if (from > 0 && inside(from, r) && !grove.getBlockState(world(cabin, r)).isAir()) continue;
				grove.setBlock(world(cabin, r), entry.getValue(), CabinCorridorSnapshot.FLAGS);
			}
		});
		pocket.getServer().saveEverything(false, true, false);
	}

	/**
	 * Opens the 29x29 grove into the woodland: the roof and the side and south walls go, the ground where they stood
	 * becomes grass over dirt, and the north wall stays standing with its door and board. Markers of the woodland beyond
	 * are scattered at the transition's edge. Every step sets plain blocks, so running it again gives the same grove.
	 */
	static void open(ServerLevel grove, CabinRecord cabin) {
		int level = OPEN - 1, half = half(level), size = SIZES[level], height = HEIGHTS[level];
		torches(level).keySet().forEach(r -> {
			if (r.getZ() != 0 && grove.getBlockState(world(cabin, r)).is(Blocks.WALL_TORCH))
				grove.setBlock(world(cabin, r), Blocks.AIR.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
		});
		for (int x = -half - 1; x <= half + 1; x++) for (int z = 0; z <= size; z++) for (int y = -3; y <= height + 1; y++) {
			var r = new BlockPos(x, y, z);
			boolean wall = Math.abs(x) == half + 1 || z == size, roof = y == height + 1 && !wall;
			if (!wall && !roof) continue;
			BlockState state = y > 0 ? Blocks.AIR.defaultBlockState() : y == 0 ? Blocks.GRASS_BLOCK.defaultBlockState()
				: y == -3 ? Blocks.STONE.defaultBlockState() : Blocks.DIRT.defaultBlockState();
			grove.setBlock(world(cabin, r), state, CabinCorridorSnapshot.FLAGS);
		}
		markers(grove, cabin);
	}

	/**
	 * Clues to the woodland beyond, inside the transition: near 39x39, tiny snow patches toward the snowy northeast and
	 * isolated undergrowth elsewhere; near 45x45, snow cover toward the northeast and a few flowers elsewhere.
	 */
	static void markers(ServerLevel grove, CabinRecord cabin) {
		int centreZ = CORE_CENTRE.getZ();
		var spotCells = new HashSet<BlockPos>();
		for (var spot : transition(cabin.cellIndex())) spotCells.addAll(CabinArboretumPlanting.cells(spot.pos(), true));
		for (int x = -22; x <= 22; x++) for (int z = centreZ - 22; z <= centreZ + 22; z++) {
			int ring = Math.max(Math.abs(x), Math.abs(z - centreZ));
			if (ring < 18) continue;
			var r = new BlockPos(x, 1, z);
			var pos = world(cabin, r);
			if (!grove.getBlockState(pos).isAir() || !grove.getBlockState(pos.below()).is(Blocks.GRASS_BLOCK)) continue;
			// Markers keep off the planting spots and the squares a 2x2 tree there would take.
			if (spotCells.contains(r)) continue;
			long h = (long) x * 0x9E3779B97F4A7C15L ^ (long) z * 0xC2B2AE3D27D4EB4FL;
			h ^= h >>> 29; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 31;
			int roll = (int) Math.floorMod(h, 100);
			var anchor = anchor(cabin.cellIndex());
			boolean snowy = WoodlandLayout.kind(anchor.getX() + x * 3, anchor.getZ() + z * 3 - centreZ * 2) == WoodlandLayout.Kind.SNOWY_TAIGA;
			BlockState marker = null;
			if (ring <= 20) {
				if (snowy && roll < 12) marker = Blocks.SNOW.defaultBlockState();
				else if (!snowy && roll < 4) marker = roll < 2 ? Blocks.FERN.defaultBlockState() : Blocks.BUSH.defaultBlockState();
			} else {
				if (snowy && roll < 55) marker = Blocks.SNOW.defaultBlockState();
				else if (!snowy && roll < 7) marker = roll < 4 ? Blocks.DANDELION.defaultBlockState() : Blocks.POPPY.defaultBlockState();
			}
			if (marker != null) grove.setBlock(pos, marker, CabinCorridorSnapshot.FLAGS);
		}
	}

	// Walking through

	static boolean inGrove(ServerPlayer player, CabinRecord cabin) {
		return isArboretum(player.level()) && regionAt(player.blockPosition()).orElse(-1L) == cabin.cellIndex();
	}

	static InteractionResult enter(ServerPlayer player, BlockPos door) {
		var server = player.level().getServer();
		CabinRecord cabin = CabinRegistry.get(server).findByCell(PocketDimension.cellIndexAt(door).orElse(-1L)).orElse(null);
		if (cabin == null || cabin.upgrades().arboretum().level() == 0 || !doorBlocks(cabin).containsKey(door)) return InteractionResult.FAIL;
		if (cabin.lifecycle() != CabinLifecycle.DEPLOYED || cabin.upgrades().operationInProgress()
			|| CabinCorridors.hasPending(server, cabin.uuid()) || CabinGreenhouseGrowth.hasGrovePending(server, cabin.uuid())) {
			player.sendSystemMessage(Component.literal("The arboretum is closed while the cabin changes."));
			return InteractionResult.FAIL;
		}
		var grove = level(server);
		BlockPos arrival = world(cabin, ARRIVAL);
		boolean moved = player.teleportTo(grove, arrival.getX() + .5, arrival.getY(), arrival.getZ() + .5, Set.of(),
			Direction.SOUTH.toYRot(), 0, false);
		if (moved) CatGroveVisit.follow(player,cabin);
		return moved ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
	}

	static InteractionResult leave(ServerPlayer player, BlockPos exit) {
		var server = player.level().getServer();
		CabinRecord cabin = cabinAt(server, exit).orElse(null);
		if (cabin == null || !relative(cabin, exit).equals(EXIT) && !relative(cabin, exit).equals(EXIT.above())) return InteractionResult.FAIL;
		ServerLevel pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		if (cabin.lifecycle() != CabinLifecycle.DEPLOYED || pocket == null || CabinCorridors.hasPending(server, cabin.uuid())) {
			// The cabin is packed or moving: leave outside instead, as packing would.
			var outside = SafeDestinationResolver.resolveForCabin(player, cabin);
			if (outside.isPresent() && outside.get().teleport(player, 0)) {
				CabinOccupancyData.get(server).clear(player.getUUID());
				return InteractionResult.SUCCESS_SERVER;
			}
			player.sendSystemMessage(Component.literal("No safe way out of the arboretum is available right now."));
			return InteractionResult.FAIL;
		}
		BlockPos front = door(cabin).north();
		var destination = SafeDestinationResolver.search(pocket, front, player, 2)
			.or(() -> SafeDestinationResolver.search(pocket, PocketDimension.interiorEntrance(cabin.cellIndex(), cabin.progression().generalSize()), player));
		if (destination.isEmpty() || !destination.get().teleport(player, Direction.NORTH.toYRot())) {
			player.sendSystemMessage(Component.literal("The way back into the cabin is blocked."));
			return InteractionResult.FAIL;
		}
		CabinOccupancyData.get(server).enter(player.getUUID(), cabin);
		return InteractionResult.SUCCESS_SERVER;
	}

	/** A landmark's return door: home beside the grove's door, at its arrival spot or the nearest safe spot to it. */
	static InteractionResult returnHome(ServerPlayer player, BlockPos door) {
		var server = player.level().getServer();
		CabinRecord cabin = cabinAt(server, door).orElse(null);
		if (cabin == null) {
			player.sendSystemMessage(Component.literal("This door leads to no grove."));
			return InteractionResult.FAIL;
		}
		var grove = level(server);
		var destination = SafeDestinationResolver.search(grove, world(cabin, ARRIVAL), player);
		if (destination.isEmpty() || !destination.get().teleport(player, Direction.SOUTH.toYRot())) {
			player.sendSystemMessage(Component.literal("The way home is blocked."));
			return InteractionResult.FAIL;
		}
		return InteractionResult.SUCCESS_SERVER;
	}

	// Simulation

	/** The chunks holding the grove, which stay simulated while the cabin is deployed. */
	static Set<ChunkPos> chunks(CabinRecord cabin) {
		int level = cabin.upgrades().arboretum().level();
		if (level == 0) return Set.of();
		var result = new LinkedHashSet<ChunkPos>();
		int half = level >= OPEN ? TRANSITION : half(level);
		BlockPos min = level >= OPEN ? world(cabin, CORE_CENTRE.offset(-TRANSITION - 1, 0, -TRANSITION - 1)) : world(cabin, new BlockPos(-half - 1, 0, -1));
		BlockPos max = level >= OPEN ? world(cabin, CORE_CENTRE.offset(TRANSITION + 1, 0, TRANSITION + 1)) : world(cabin, new BlockPos(half + 1, 0, SIZES[level]));
		for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++)
			for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) result.add(new ChunkPos(cx, cz));
		return Set.copyOf(result);
	}

	/** Every block of the cabin's current grove, inside and shell. */
	static Set<BlockPos> volume(CabinRecord cabin) {
		int level = cabin.upgrades().arboretum().level();
		if (level == 0) return Set.of();
		var result = new LinkedHashSet<BlockPos>();
		int half = half(level);
		var from = level >= OPEN ? CORE_CENTRE.offset(-TRANSITION - 1, -3, -TRANSITION - 1) : new BlockPos(-half - 1, -3, -1);
		var to = level >= OPEN ? CORE_CENTRE.offset(TRANSITION + 1, HEIGHTS[level] + 24, TRANSITION + 1) : new BlockPos(half + 1, HEIGHTS[level] + 1, SIZES[level]);
		for (var r : BlockPos.betweenClosed(from, to)) result.add(world(cabin, r));
		return Set.copyOf(result);
	}

	/** The open space and soil inside the grove, where trees grow. */
	static Set<BlockPos> growingSpace(CabinRecord cabin) {
		int level = cabin.upgrades().arboretum().level();
		var result = new LinkedHashSet<BlockPos>();
		for (var pos : volume(cabin)) {
			var r = relative(cabin, pos);
			if (level >= OPEN ? r.getY() >= -2 && !isShell(level, r) : inside(level, r)) result.add(pos);
		}
		return Set.copyOf(result);
	}

	/**
	 * Whether a tree may grow a block here: anywhere but a grove's shell once the grove is open, and only inside an
	 * enclosed grove or far out in the woodland otherwise, so trees never grow through an enclosed grove's walls.
	 */
	public static boolean treeMayGrow(MinecraftServer server, BlockPos pos) {
		var cell = regionAt(pos);
		if (cell.isEmpty()) return true;
		var cabin = cabinAt(server, pos).orElse(null);
		if (cabin == null) return true;
		int level = cabin.upgrades().arboretum().level();
		var r = relative(cabin, pos);
		if (level >= OPEN) return !isShell(level, r) && !r.equals(EXIT) && !r.equals(EXIT.above()) && !r.equals(BOARD);
		if (inside(level, r)) return true;
		return Math.max(Math.abs(r.getX()), Math.abs(r.getZ() - CORE_CENTRE.getZ())) > TRANSITION + 15;
	}

	/** Whether this arboretum position is inside a grove: its soil and the open space above, not its shell. */
	public static boolean insideGrove(MinecraftServer server, BlockPos pos) {
		var cabin = cabinAt(server, pos).orElse(null);
		return cabin != null && inside(cabin.upgrades().arboretum().level(), relative(cabin, pos));
	}

	// Protection

	/** Whether this arboretum position belongs to a grove's walls, roof, foundation, doors or planting board. */
	static boolean isProtected(MinecraftServer server, BlockPos pos) {
		if (WoodlandLandmarks.isLandmark(pos)) return true;
		var cabin = cabinAt(server, pos).orElse(null);
		if (cabin == null) return false;
		var r = relative(cabin, pos);
		int level = cabin.upgrades().arboretum().level();
		return isShell(level, r) || r.equals(EXIT) || r.equals(EXIT.above()) || r.equals(BOARD);
	}

	/** Whether this player may change blocks or use items at this arboretum position. */
	static boolean mayChange(ServerLevel level, UUID actor, BlockPos pos) {
		var cabin = cabinAt(level.getServer(), pos).orElse(null);
		if (cabin == null) return true;
		return cabin.isHousehold(actor) && !CabinGreenhouseGrowth.hasGrovePending(level.getServer(), cabin.uuid());
	}
}
