package dev.portablepocketcabin;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NaturalSpawner;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.RandomSupport;
import net.minecraft.world.level.levelgen.WorldgenRandom;
import net.minecraft.world.level.levelgen.blending.Blender;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * The arboretum's woodland terrain (B-0023 part 2): bedrock, stone, dirt and grass at the height {@link WoodlandLayout}
 * gives, with ponds of water on sand. The biomes' own features then grow the forests, and their animals are placed.
 */
final class WoodlandGenerator extends ChunkGenerator {
	static final MapCodec<WoodlandGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
		BiomeSource.CODEC.fieldOf("biome_source").forGetter(generator -> generator.biomeSource)
	).apply(instance, WoodlandGenerator::new));

	WoodlandGenerator(BiomeSource biomes) { super(biomes); }

	static void register() {
		Registry.register(BuiltInRegistries.CHUNK_GENERATOR, PortablePocketCabin.id("woodland"), CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, PortablePocketCabin.id("woodland"), Biomes.CODEC);
	}

	@Override protected MapCodec<? extends ChunkGenerator> codec() { return CODEC; }

	private static BlockState block(int y, WoodlandLayout.Column column) {
		if (y == 0) return Blocks.BEDROCK.defaultBlockState();
		if (y <= column.top() - 4) return Blocks.STONE.defaultBlockState();
		if (y < column.top()) return column.sandy() && y >= column.top() - 1 ? Blocks.SAND.defaultBlockState() : Blocks.DIRT.defaultBlockState();
		if (y == column.top()) return column.sandy() ? Blocks.SAND.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState();
		if (y <= column.water()) return Blocks.WATER.defaultBlockState();
		return Blocks.AIR.defaultBlockState();
	}

	@Override
	public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
		var pos = new BlockPos.MutableBlockPos();
		var ocean = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
		var surface = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
		int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
		for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
			var column = WoodlandLayout.column(minX + x, minZ + z);
			int top = Math.max(column.top(), column.water());
			for (int y = chunk.getMinY(); y <= top; y++) {
				var state = block(y, column);
				chunk.setBlockState(pos.set(x, y, z), state);
				ocean.update(x, y, z, state);
				surface.update(x, y, z, state);
			}
		}
		return CompletableFuture.completedFuture(chunk);
	}

	@Override
	public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
		var column = WoodlandLayout.column(x, z);
		return (type.isOpaque().test(Blocks.WATER.defaultBlockState()) ? Math.max(column.top(), column.water()) : column.top()) + 1;
	}

	@Override
	public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
		var column = WoodlandLayout.column(x, z);
		var states = new BlockState[level.getHeight()];
		Arrays.setAll(states, i -> block(level.getMinY() + i, column));
		return new NoiseColumn(level.getMinY(), states);
	}

	@Override
	public void spawnOriginalMobs(WorldGenRegion region) {
		var chunk = region.getCenter();
		Holder<Biome> biome = region.getBiome(chunk.getWorldPosition().atY(region.getMaxY()));
		var random = new WorldgenRandom(new LegacyRandomSource(RandomSupport.generateUniqueSeed()));
		random.setDecorationSeed(region.getSeed(), chunk.getMinBlockX(), chunk.getMinBlockZ());
		NaturalSpawner.spawnMobsForChunkGeneration(region, biome, chunk, random);
	}

	/** Orchard trees stand in rows six blocks apart, alternating the orchard's two fruit trees row by row. */
	static final int ORCHARD_SPACING = 6;

	/** The fruit tree the orchard plants at this position, if it is one of its rows' places. */
	static String orchardTree(int x, int z) {
		var centre = WoodlandLayout.centre(x, z);
		if (centre == null) return null;
		for (int side : new int[]{-1, 1}) {
			int ox = centre.getX() + side * WoodlandLayout.ORCHARD_DISTANCE, oz = centre.getZ();
			if (Math.floorMod(x - ox, ORCHARD_SPACING) != 0 || Math.floorMod(z - oz, ORCHARD_SPACING) != 0) continue;
			double distance = Math.sqrt(Math.pow(x - ox, 2) + Math.pow(z - oz, 2));
			if (distance > WoodlandLayout.ORCHARD_RADIUS - 4) continue;
			boolean even = Math.floorMod(Math.floorDiv(z - oz, ORCHARD_SPACING), 2) == 0;
			return side < 0 ? (even ? "apple" : "plum") : (even ? "orange" : "apricot");
		}
		return null;
	}

	@Override
	public void applyBiomeDecoration(net.minecraft.world.level.WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
		super.applyBiomeDecoration(level, chunk, structures);
		WoodlandLandmarks.build(level, chunk.getPos().getMinBlockX(), chunk.getPos().getMinBlockZ());
		var features = level.registryAccess().lookupOrThrow(Registries.CONFIGURED_FEATURE);
		int minX = chunk.getPos().getMinBlockX(), minZ = chunk.getPos().getMinBlockZ();
		for (int x = minX; x < minX + 16; x++) for (int z = minZ; z < minZ + 16; z++) {
			String tree = orchardTree(x, z);
			if (tree == null) continue;
			var feature = features.get(ResourceKey.create(Registries.CONFIGURED_FEATURE, PortablePocketCabin.id(tree)));
			if (feature.isEmpty()) continue;
			var column = WoodlandLayout.column(x, z);
			if (column.water() >= 0) continue;
			var random = net.minecraft.util.RandomSource.create((long) x * 341873128712L + (long) z * 132897987541L);
			feature.get().value().place(level, this, random, new BlockPos(x, column.top() + 1, z));
		}
	}

	@Override public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk) { }
	@Override public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) { }
	@Override public int getGenDepth() { return 384; }
	@Override public int getSeaLevel() { return 63; }
	@Override public int getMinY() { return 0; }

	@Override
	public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
		info.add("Woodland: " + WoodlandLayout.kind(pos.getX(), pos.getZ()).name().toLowerCase(java.util.Locale.ROOT));
	}

	/** The woodland biome source: each position's biome comes from {@link WoodlandLayout#kind}. */
	static final class Biomes extends BiomeSource {
		static final MapCodec<Biomes> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			RegistryOps.retrieveGetter(Registries.BIOME)
		).apply(instance, Biomes::new));
		private final Map<WoodlandLayout.Kind, Holder<Biome>> biomes = new EnumMap<>(WoodlandLayout.Kind.class);

		Biomes(HolderGetter<Biome> getter) {
			for (var kind : WoodlandLayout.Kind.values())
				biomes.put(kind, getter.getOrThrow(ResourceKey.create(Registries.BIOME, PortablePocketCabin.id(kind.biome))));
		}

		@Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
		@Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return biomes.values().stream(); }

		@Override
		public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
			return biomes.get(WoodlandLayout.kind(x << 2, z << 2));
		}
	}
}
