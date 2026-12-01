package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** The arboretum grove's rules that need no world (B-0023): regions, sizes, grid, costs, state and tree types. */
public final class CabinArboretumGameTest {
	@GameTest
	public void regionsMapEachCabinToItsOwnPlaceInsideTheBorder(GameTestHelper helper) {
		long last = (long) CabinArboretum.REGION_COLUMNS * CabinArboretum.REGION_COLUMNS - 1;
		for (long cell : new long[]{0, 1, 1799, 1800, 123_456, last}) {
			var anchor = CabinArboretum.anchor(cell);
			helper.assertTrue(CabinArboretum.regionAt(anchor).orElse(-1) == cell, "The anchor maps back to its cabin " + cell);
			helper.assertTrue(CabinArboretum.regionAt(anchor.offset(16_383, 0, -16_383)).orElse(-1) == cell, "The whole region belongs to it");
			helper.assertTrue(Math.abs(anchor.getX()) + 16_384 < 29_999_984 && Math.abs(anchor.getZ()) + 16_384 < 29_999_984,
				"Every region lies inside the world border");
		}
		helper.assertTrue(CabinArboretum.regionAt(CabinArboretum.anchor(0).offset(16_384, 0, 0)).orElse(-1) == 1, "Neighbouring regions meet halfway");
		helper.assertTrue(CabinArboretum.regionAt(new BlockPos(29_999_000, 64, 0)).isEmpty(), "The border strip belongs to no cabin");
		helper.succeed();
	}

	@GameTest
	public void groveSizesKeepTheirGridAndHeights(GameTestHelper helper) {
		int[] spots = {0, 4, 20, 42};
		var previous = new HashSet<BlockPos>();
		for (int level = 1; level <= 3; level++) {
			var grid = CabinArboretum.grid(level);
			helper.assertTrue(grid.size() == spots[level], "Size " + level + " has " + spots[level] + " spots");
			helper.assertTrue(grid.containsAll(previous), "Each size keeps the earlier spots");
			int half = CabinArboretum.half(level);
			for (var spot : grid) {
				helper.assertTrue(Math.abs(spot.getX()) + 1 <= half && spot.getZ() + 1 <= CabinArboretum.SIZES[level] - 1,
					"A spot keeps a floor block before the walls, even for a 2x2 tree");
				helper.assertTrue(CabinArboretum.inside(level, spot) && !CabinArboretum.isShell(level, spot), "Spots stand inside the grove");
			}
			previous.addAll(grid);
			helper.assertTrue(CabinArboretum.HEIGHTS[level] == new int[]{0, 9, 12, 15}[level], "Clear heights are 9, 12 and 15");
			helper.assertTrue(CabinArboretum.isShell(level, new BlockPos(0, CabinArboretum.HEIGHTS[level] + 1, 3))
				&& CabinArboretum.inside(level, new BlockPos(0, CabinArboretum.HEIGHTS[level], 3)), "The roof sits right above the clear height");
			helper.assertTrue(CabinArboretum.isShell(level, CabinArboretum.EXIT) && CabinArboretum.inside(level, CabinArboretum.BOARD)
				&& CabinArboretum.inside(level, CabinArboretum.ARRIVAL), "The exit is in the north wall; the board and arrival are inside");
			for (var torch : CabinArboretum.torches(level).entrySet()) {
				helper.assertTrue(CabinArboretum.inside(level, torch.getKey()), "Torches hang inside");
				helper.assertTrue(CabinArboretum.isShell(level, torch.getKey().relative(torch.getValue().getOpposite())), "Each torch is on a wall");
				helper.assertTrue(!grid.contains(torch.getKey().atY(1)), "No torch hangs over a spot");
			}
		}
		helper.succeed();
	}

	@GameTest
	public void purchasesCostSaplingsLogsAndGlass(GameTestHelper helper) {
		var registry = new CabinRegistry();
		var owner = UUID.randomUUID();
		var cabin = registry.create(owner);
		registry.beginDeployment(cabin.uuid(), owner, new CabinExterior(Level.OVERWORLD, new BlockPos(0, 100, 0), Direction.NORTH));
		registry.markInteriorGenerated(cabin.uuid());
		registry.finishDeployment(cabin.uuid());
		var attunement = new WorldAttunement(1, CabinPalette.DEFAULT.walls().profileId());
		cabin = registry.find(cabin.uuid()).orElseThrow();
		helper.assertTrue(CabinUpgradeCatalog.groups(cabin, attunement, CabinUpgradeDefinitions.current()).stream()
			.noneMatch(g -> g.title().equals("Arboretum")), "The arboretum stays hidden until its book is installed");
		cabin = registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withArboretum(CabinArboretumState.EMPTY.reveal()));
		var offer = offer(cabin, attunement);
		helper.assertTrue(!offer.prerequisite().isEmpty(), "The arboretum needs a 5x5 main room");
		cabin = registry.expandGeneralSpace(cabin.uuid(), owner, 3, 5, 21);
		int[][] costs = {{}, {16, 32}, {32, 48}, {48, 64}, {64}};
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		for (int level = 1; level <= CabinArboretum.OPEN; level++) {
			offer = offer(cabin, attunement);
			helper.assertTrue(offer.prerequisite().isEmpty() && offer.target().equals(CabinUpgradeState.Target.arboretum(level)), "Only the next size is offered");
			var requirements = CabinUpgradeCatalog.arboretumRequirements(cabin, level);
			boolean open = level == CabinArboretum.OPEN;
			helper.assertTrue(requirements.size() == (open ? 5 : 6) && requirements.get(0).itemId().equals(BuiltInRegistries.ITEM.getKey(Items.OAK_LOG))
				&& requirements.get(0).count() == costs[level][0] && (open || requirements.get(1).count() == costs[level][1])
				&& requirements.stream().skip(open ? 1 : 2).allMatch(r -> r.count() == 1), "Logs, glass when enclosed, and four different saplings");
			var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
			var target = offer.target();
			var install = new CabinUpgradeState.Installation(UUID.randomUUID(), target, level - 1, level);
			registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)).withInstallation(install));
			registry = CabinRegistry.CODEC.parse(ops, CabinRegistry.CODEC.encodeStart(ops, registry).getOrThrow()).getOrThrow();
			cabin = registry.completeUpgradeInstallation(cabin.uuid(), install.operationId());
			helper.assertTrue(cabin.upgrades().arboretum().level() == level && cabin.progression().corridors().contains(CabinCorridor.WEST),
				"A saved installation commits once and brings the west corridor");
		}
		helper.assertTrue(offer(cabin, attunement).complete(), "The biggest grove shows as fully grown");
		helper.assertTrue(CabinArboretum.door(cabin).subtract(PocketDimension.cellCenter(cabin.cellIndex())).equals(new BlockPos(-31, 1, 2)),
			"The door sits in the west corridor's south wall, past the greenhouse");
		cabin = registry.expandGeneralSpace(cabin.uuid(), owner, 5, 7, 21);
		helper.assertTrue(CabinArboretum.door(cabin).subtract(PocketDimension.cellCenter(cabin.cellIndex())).equals(new BlockPos(-32, 1, 2)),
			"The door moves west with the main room's wall");
		helper.succeed();
	}

	@GameTest
	public void theOpenGroveKeepsItsNorthWallAndPlantsATransition(GameTestHelper helper) {
		int open = CabinArboretum.OPEN;
		helper.assertTrue(CabinArboretum.isShell(open, new BlockPos(0, 10, -1)) && CabinArboretum.isShell(open, new BlockPos(15, 16, -1)),
			"The north wall stays, full width and height");
		helper.assertTrue(!CabinArboretum.isShell(open, new BlockPos(15, 5, 10)) && !CabinArboretum.isShell(open, new BlockPos(0, 16, 14))
			&& !CabinArboretum.isShell(open, new BlockPos(0, 5, 29)), "The side and south walls and the roof are gone");
		helper.assertTrue(CabinArboretum.grid(open).size() == 42, "The core keeps its 42 spots");
		var spots = CabinArboretum.transition(55);
		helper.assertTrue(spots.size() > 60, "The transition has its own spots: " + spots.size());
		int nearSelected = 0, near = 0, farSelected = 0, far = 0;
		for (var spot : spots) {
			var r = spot.pos();
			helper.assertTrue(Math.abs(r.getX()) <= CabinArboretum.TRANSITION && Math.abs(r.getZ() - 14) <= CabinArboretum.TRANSITION, "Spots stay inside 51x51");
			helper.assertTrue(!(Math.abs(r.getX()) <= 14 && r.getZ() >= 0 && r.getZ() <= 28), "Spots lie outside the core");
			int out = Math.max(Math.abs(r.getX()) - 14, Math.max(-1 - r.getZ(), r.getZ() - 29));
			if (out <= 5) { near++; if (spot.selected()) nearSelected++; } else { far++; if (spot.selected()) farSelected++; }
		}
		helper.assertTrue((double) nearSelected / near > (double) farSelected / Math.max(1, far), "The grove's trees thin out toward the woodland");
		helper.assertTrue(CabinArboretumState.limit(open) == 4, "The open grove plants four types");
		helper.succeed();
	}

	@GameTest
	public void stateKeepsTaughtAndSelectedTypesWithinTheLimit(GameTestHelper helper) {
		Identifier oak = CabinArboretumPlanting.id(Items.OAK_SAPLING), birch = CabinArboretumPlanting.id(Items.BIRCH_SAPLING);
		var state = CabinArboretumState.EMPTY.reveal().upgrade(1).teach(oak).teach(birch);
		state = state.select(List.of(oak));
		boolean refused = false;
		try { state.select(List.of(oak, birch)); } catch (IllegalArgumentException e) { refused = true; }
		helper.assertTrue(refused, "A 7x7 grove plants one type");
		refused = false;
		try { CabinArboretumState.EMPTY.reveal().upgrade(1).select(List.of(oak)); } catch (IllegalArgumentException e) { refused = true; }
		helper.assertTrue(refused, "Only taught types can be planted");
		state = state.upgrade(2).select(List.of(oak, birch));
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored = CabinArboretumState.CODEC.parse(ops, CabinArboretumState.CODEC.encodeStart(ops, state).getOrThrow()).getOrThrow();
		helper.assertTrue(restored.equals(state), "The arboretum state saves and loads");
		var legacy = CabinUpgradeState.CODEC.parse(ops, CabinUpgradeState.CODEC.encodeStart(ops, CabinUpgradeState.EMPTY).getOrThrow()).getOrThrow();
		helper.assertTrue(legacy.arboretum().equals(CabinArboretumState.EMPTY), "Saves from before the arboretum load with none");
		helper.succeed();
	}

	@GameTest
	public void everyTreeTypeIsASaplingAndDarkOaksNeedFour(GameTestHelper helper) {
		var types = CabinArboretumPlanting.types();
		helper.assertTrue(types.containsAll(List.of(Items.OAK_SAPLING, Items.CHERRY_SAPLING, Items.MANGROVE_PROPAGULE, Items.PALE_OAK_SAPLING)),
			"The vanilla trees can be taught");
		helper.assertTrue(types.stream().anyMatch(item -> BuiltInRegistries.ITEM.getKey(item).getPath().equals("nutmeg_sapling"))
			&& types.stream().anyMatch(item -> BuiltInRegistries.ITEM.getKey(item).getPath().equals("apple_sapling")),
			"The mod's fruit and spice trees can be taught");
		helper.assertTrue(types.stream().allMatch(item -> item instanceof net.minecraft.world.item.BlockItem block
			&& block.getBlock() instanceof net.minecraft.world.level.block.SaplingBlock), "Every type plants a sapling");
		helper.assertTrue(new HashSet<>(types).size() == types.size(), "No type is listed twice");
		helper.assertTrue(CabinArboretumPlanting.needsFour(Items.DARK_OAK_SAPLING) && CabinArboretumPlanting.needsFour(Items.PALE_OAK_SAPLING)
			&& !CabinArboretumPlanting.needsFour(Items.OAK_SAPLING), "Dark and pale oak grow from four saplings");
		helper.succeed();
	}

	@GameTest
	public void woodlandRingsPutEachForestInItsPlace(GameTestHelper helper) {
		for (long cell : new long[]{0, 4321}) {
			var c = CabinArboretum.anchor(cell).offset(0, 0, 14);
			for (int dx = -26; dx <= 26; dx += 2) for (int dz = -26; dz <= 26; dz += 2)
				helper.assertTrue(WoodlandLayout.kind(c.getX() + dx, c.getZ() + dz) == WoodlandLayout.Kind.GROVE, "The core square is all grove");
			helper.assertTrue(WoodlandLayout.kind(c.getX(), c.getZ() + 100) == WoodlandLayout.Kind.FOREST, "Oak forest lies south");
			helper.assertTrue(WoodlandLayout.kind(c.getX() - 100, c.getZ()) == WoodlandLayout.Kind.BIRCH_FOREST, "Birch lies west");
			helper.assertTrue(WoodlandLayout.kind(c.getX() + 100, c.getZ()) == WoodlandLayout.Kind.FLOWER_FOREST, "Flower forest lies east");
			helper.assertTrue(WoodlandLayout.kind(c.getX() - 70, c.getZ() - 70) == WoodlandLayout.Kind.TAIGA, "Taiga lies northwest");
			helper.assertTrue(WoodlandLayout.kind(c.getX() + 70, c.getZ() - 70) == WoodlandLayout.Kind.SNOWY_TAIGA, "Snowy taiga lies northeast");
			helper.assertTrue(WoodlandLayout.kind(c.getX() - WoodlandLayout.ORCHARD_DISTANCE, c.getZ()) == WoodlandLayout.Kind.APPLE_ORCHARD,
				"The apple orchard lies beyond the birch, to the west");
			helper.assertTrue(WoodlandLayout.kind(c.getX() + WoodlandLayout.ORCHARD_DISTANCE, c.getZ()) == WoodlandLayout.Kind.CITRUS_ORCHARD,
				"The citrus orchard lies beyond the flower forest, to the east");
			for (int dx = -3000; dx <= 3000; dx += 97) for (int dz = -3000; dz <= 3000; dz += 89) {
				if (Math.sqrt((double) dx * dx + (double) dz * dz) < 500) continue;
				// Landmark clearings aside, which are grove biome on purpose.
				var kind = WoodlandLayout.ringKind(c.getX() + dx, c.getZ() + dz);
				helper.assertTrue(kind != WoodlandLayout.Kind.GROVE && !kind.orchard(), "Far woodland is forest only");
				// Snowy land never touches temperate land: coniferous lies between.
				if (kind == WoodlandLayout.Kind.SNOWY_TAIGA)
					helper.assertTrue(!WoodlandLayout.kind(c.getX() + dx + 40, c.getZ() + dz).temperate(), "Taiga lies between snow and temperate forest");
			}
		}
		helper.succeed();
	}

	@GameTest
	public void landmarksStandDeepInTheWoodlandAWalkApart(GameTestHelper helper) {
		var c = CabinArboretum.anchor(12).offset(0, 0, 14);
		var found = new java.util.ArrayList<WoodlandLayout.Landmark>();
		int g = WoodlandLayout.LANDMARK_GRID;
		for (int cx = Math.floorDiv(c.getX() - 3000, g); cx <= Math.floorDiv(c.getX() + 3000, g); cx++)
			for (int cz = Math.floorDiv(c.getZ() - 3000, g); cz <= Math.floorDiv(c.getZ() + 3000, g); cz++) {
				var landmark = WoodlandLayout.landmark(cx, cz);
				if (landmark != null) found.add(landmark);
			}
		helper.assertTrue(found.size() > 200, "The woodland has landmarks: " + found.size());
		for (var landmark : found) {
			helper.assertTrue(Math.hypot(landmark.x() - c.getX(), landmark.z() - c.getZ()) >= WoodlandLayout.LANDMARK_START, "No landmark near the grove");
			var kind = WoodlandLayout.ringKind(landmark.x(), landmark.z());
			helper.assertTrue(!kind.orchard() && kind != WoodlandLayout.Kind.DARK_FOREST && kind != WoodlandLayout.Kind.OLD_GROWTH_PINE_TAIGA,
				"Some forests have no landmarks");
			helper.assertTrue(WoodlandLayout.kind(landmark.x() + 3, landmark.z() - 3) == WoodlandLayout.Kind.GROVE, "A landmark stands in a clearing");
			double nearest = Double.MAX_VALUE;
			for (var other : found) if (other != landmark) nearest = Math.min(nearest, Math.hypot(other.x() - landmark.x(), other.z() - landmark.z()));
			helper.assertTrue(nearest >= 180, "Landmarks keep about 200 blocks apart: " + nearest);
		}
		var blocks = WoodlandLandmarks.blocks(found.getFirst());
		helper.assertTrue(blocks.values().stream().filter(state -> state.is(ArboretumBlocks.RETURN_DOOR)).count() == 2
			&& blocks.values().stream().filter(state -> state.is(net.minecraft.world.level.block.Blocks.LANTERN)).count() == 2
			&& blocks.values().stream().filter(state -> state.is(net.minecraft.world.level.block.Blocks.DIRT_PATH)).count() == 9,
			"A landmark has its door, two lanterns and a short path");
		for (var pos : blocks.keySet()) helper.assertTrue(WoodlandLandmarks.isLandmark(pos), "Every landmark block is protected");
		helper.succeed();
	}

	@GameTest
	public void felledTreesReplantTheirOwnKind(GameTestHelper helper) {
		var somewhere = new BlockPos(5_000, 70, 5_000);
		helper.assertTrue(CabinWoodland.sapling(somewhere, net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState()) == Items.OAK_SAPLING
			&& CabinWoodland.sapling(somewhere, net.minecraft.world.level.block.Blocks.SPRUCE_LOG.defaultBlockState()) == Items.SPRUCE_SAPLING
			&& CabinWoodland.sapling(somewhere, net.minecraft.world.level.block.Blocks.CHERRY_LOG.defaultBlockState()) == Items.CHERRY_SAPLING,
			"A felled tree replants by its log");
		var c = CabinArboretum.anchor(3).offset(0, 0, 14);
		BlockPos row = null;
		for (int dx = -WoodlandLayout.ORCHARD_DISTANCE - 20; dx < -WoodlandLayout.ORCHARD_DISTANCE + 20 && row == null; dx++)
			if ("apple".equals(WoodlandGenerator.orchardTree(c.getX() + dx, c.getZ()))) row = new BlockPos(c.getX() + dx, 70, c.getZ());
		helper.assertTrue(row != null && CabinWoodland.sapling(row, net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState())
			== BuiltInRegistries.ITEM.getValue(PortablePocketCabin.id("apple_sapling")), "An orchard row replants its own fruit tree");
		helper.succeed();
	}

	@GameTest
	public void orchardsPlantTheirTwoTreesInRows(GameTestHelper helper) {
		var c = CabinArboretum.anchor(9).offset(0, 0, 14);
		var trees = new java.util.HashMap<String, Integer>();
		for (int dx = -300; dx <= 300; dx++) for (int dz = -40; dz <= 40; dz++) {
			String tree = WoodlandGenerator.orchardTree(c.getX() + dx, c.getZ() + dz);
			if (tree == null) continue;
			trees.merge(tree, 1, Integer::sum);
			helper.assertTrue(WoodlandLayout.kind(c.getX() + dx, c.getZ() + dz).orchard(), "Orchard trees stand in their orchard");
			helper.assertTrue(dx < 0 ? tree.equals("apple") || tree.equals("plum") : tree.equals("orange") || tree.equals("apricot"),
				"West grows apple and plum, east orange and apricot");
		}
		for (String tree : java.util.List.of("apple", "plum", "orange", "apricot"))
			helper.assertTrue(trees.getOrDefault(tree, 0) >= 4, "Each orchard has rows of both its trees: " + trees);
		helper.succeed();
	}

	@GameTest
	public void woodlandGroundIsFlatAtTheCoreAndPondsKeepAway(GameTestHelper helper) {
		var c = CabinArboretum.anchor(77).offset(0, 0, 14);
		for (int dx = -26; dx <= 26; dx++) for (int dz = -26; dz <= 26; dz++) {
			var column = WoodlandLayout.column(c.getX() + dx, c.getZ() + dz);
			helper.assertTrue(column.top() == CabinArboretum.FLOOR_Y && column.water() < 0, "The core is flat, dry ground at the floor height");
		}
		int ponds = 0;
		for (int cx = -12; cx <= 12; cx++) for (int cz = -12; cz <= 12; cz++) {
			var pond = WoodlandLayout.pond(Math.floorDiv(c.getX(), WoodlandLayout.POND_GRID) + cx, Math.floorDiv(c.getZ(), WoodlandLayout.POND_GRID) + cz);
			if (pond == null) continue;
			ponds++;
			helper.assertTrue(Math.max(Math.abs(pond.x() - c.getX()), Math.abs(pond.z() - c.getZ())) >= WoodlandLayout.POND_CLEARANCE, "Ponds keep away from the core");
			helper.assertTrue(pond.radius() * 2 >= 5 && pond.radius() * 2 <= 12 && pond.depth() >= 1 && pond.depth() <= 3, "Ponds are 5 to 12 across and 1 to 3 deep");
		}
		helper.assertTrue(ponds > 20, "The woodland has ponds: " + ponds);
		for (int step = 30; step < 60; step++)
			helper.assertTrue(Math.abs(WoodlandLayout.ground(c.getX() + step, c.getZ()) - CabinArboretum.FLOOR_Y) <= 3, "The first ring stays within three blocks of the floor");
		helper.succeed();
	}

	@GameTest
	public void woodlandBiomesSpawnNothingDangerous(GameTestHelper helper) {
		var biomes = helper.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME);
		var allowed = java.util.Set.of("cow", "pig", "sheep", "chicken", "rabbit", "fox");
		for (var kind : WoodlandLayout.Kind.values()) {
			var biome = biomes.getOrThrow(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
				PortablePocketCabin.id(kind.biome))).value();
			helper.assertTrue(biome.getMobSettings().getMobs(net.minecraft.world.entity.MobCategory.MONSTER).isEmpty(), kind + " has no monsters");
			for (var spawn : biome.getMobSettings().getMobs(net.minecraft.world.entity.MobCategory.CREATURE).unwrap())
				helper.assertTrue(allowed.contains(BuiltInRegistries.ENTITY_TYPE.getKey(spawn.value().type()).getPath()), kind + " spawns only gentle animals");
		}
		helper.succeed();
	}

	private static CabinUpgradeCatalog.Offer offer(CabinRecord cabin, WorldAttunement attunement) {
		return CabinUpgradeCatalog.groups(cabin, attunement, CabinUpgradeDefinitions.current()).stream()
			.filter(g -> g.title().equals("Arboretum")).findFirst().orElseThrow().panels().getFirst();
	}
}
