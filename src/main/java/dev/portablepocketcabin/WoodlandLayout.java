package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.XoroshiroRandomSource;
import net.minecraft.world.level.levelgen.synth.ImprovedNoise;

/**
 * Where each woodland biome lies, how high the ground is, and where ponds are, around every cabin's grove (B-0023
 * part 2). All of it is a fixed function of position, so the generator, the biome source and the tests agree, and the
 * same woodland grows every time. Distances are measured from the core centre: the region's anchor plus (0, 0, 14).
 */
final class WoodlandLayout {
	enum Kind {
		GROVE("arboretum_grove"), FOREST("woodland_forest"), BIRCH_FOREST("woodland_birch_forest"),
		FLOWER_FOREST("woodland_flower_forest"), DARK_FOREST("woodland_dark_forest"),
		OLD_GROWTH_BIRCH_FOREST("woodland_old_growth_birch_forest"), CHERRY_GROVE("woodland_cherry_grove"),
		TAIGA("woodland_taiga"), OLD_GROWTH_PINE_TAIGA("woodland_old_growth_pine_taiga"), SNOWY_TAIGA("woodland_snowy_taiga"),
		APPLE_ORCHARD("apple_orchard"), CITRUS_ORCHARD("citrus_orchard");

		final String biome;
		Kind(String biome) { this.biome = biome; }

		boolean temperate() { return this == FOREST || this == BIRCH_FOREST || this == FLOWER_FOREST || this == DARK_FOREST
			|| this == OLD_GROWTH_BIRCH_FOREST || this == CHERRY_GROVE; }
		boolean coniferous() { return this == TAIGA || this == OLD_GROWTH_PINE_TAIGA; }
		boolean orchard() { return this == APPLE_ORCHARD || this == CITRUS_ORCHARD; }
	}

	/** Half the core square: the grove's 29x29 and the 51x51 transition, all at the floor height. */
	static final int CORE = 26;
	static final int FLOOR = CabinArboretum.FLOOR_Y;
	static final int FIRST_RING = 160, SECOND_RING = 420, ORCHARD_DISTANCE = 260, ORCHARD_RADIUS = 22;
	static final int POND_GRID = 48, POND_CLEARANCE = 45;
	private static final ImprovedNoise WARP = noise(1), DETAIL = noise(2), VARIANT = noise(3), CLIMATE = noise(4),
		HILLS = noise(5), BUMPS = noise(6), SHORE = noise(7);
	private WoodlandLayout() { }

	private static ImprovedNoise noise(long seed) { return new ImprovedNoise(new XoroshiroRandomSource(0x5a17_0b0e_d00dL * 31 + seed)); }

	private static double sample(ImprovedNoise noise, double x, double z, double scale) { return noise.noise(x / scale, 0, z / scale); }

	/** The core centre of the region holding this column, or null in the strip outside every region. */
	static BlockPos centre(int x, int z) {
		var cell = CabinArboretum.regionAt(new BlockPos(x, 0, z));
		return cell.isEmpty() ? null : CabinArboretum.anchor(cell.getAsLong()).offset(0, 0, 14);
	}

	/** The biome at a column: the forest the rings give, or the featureless grove biome in a landmark's clearing. */
	static Kind kind(int x, int z) {
		var landmark = landmarkAt(x, z);
		if (landmark != null && Math.pow(x - landmark.x(), 2) + Math.pow(z - landmark.z(), 2) <= CLEARING * CLEARING) return Kind.GROVE;
		return ringKind(x, z);
	}

	/** The biome the rings give a column, clearings aside. */
	static Kind ringKind(int x, int z) {
		BlockPos centre = centre(x, z);
		if (centre == null) return Kind.TAIGA;
		int dx = x - centre.getX(), dz = z - centre.getZ();
		if (Math.max(Math.abs(dx), Math.abs(dz)) <= CORE) return Kind.GROVE;
		double distance = Math.sqrt((double) dx * dx + (double) dz * dz);
		// 0 is south, 90 east, -90 west and ±180 north; noise bends the boundaries by up to 15 degrees.
		double angle = Math.toDegrees(Math.atan2(dx, dz)) + 15 * sample(WARP, x, z, 96);
		if (angle > 180) angle -= 360;
		if (angle < -180) angle += 360;
		double wobble = sample(DETAIL, x, z, 64);
		if (orchard(dx, dz, -ORCHARD_DISTANCE, wobble)) return Kind.APPLE_ORCHARD;
		if (orchard(dx, dz, ORCHARD_DISTANCE, wobble)) return Kind.CITRUS_ORCHARD;
		if (distance < FIRST_RING + 40 * wobble) return sector(angle, false, 0);
		double variant = sample(VARIANT, x, z, 80);
		if (distance < SECOND_RING + 60 * wobble) return sector(angle, true, variant);
		double climate = sample(CLIMATE, x, z, 700);
		if (climate <= -0.2) return Kind.SNOWY_TAIGA;
		if (climate <= 0.15) return variant > 0.2 ? Kind.OLD_GROWTH_PINE_TAIGA : Kind.TAIGA;
		double pick = sample(DETAIL, x, z, 120);
		return pick < -0.4 ? Kind.DARK_FOREST : pick < -0.15 ? Kind.BIRCH_FOREST : pick < 0.1 ? Kind.FOREST
			: pick < 0.3 ? Kind.FLOWER_FOREST : pick < 0.45 ? Kind.OLD_GROWTH_BIRCH_FOREST : Kind.CHERRY_GROVE;
	}

	private static boolean orchard(int dx, int dz, int orchardX, double wobble) {
		double ox = dx - orchardX;
		return Math.sqrt(ox * ox + (double) dz * dz) < ORCHARD_RADIUS + 4 * wobble;
	}

	/** The first ring's forest by direction, and the second ring's richer mix of the same groups. */
	private static Kind sector(double angle, boolean second, double variant) {
		if (angle >= -45 && angle < 45) return second && variant > 0.45 ? Kind.DARK_FOREST : Kind.FOREST;
		if (angle >= 45 && angle < 112) return second && variant > 0.45 ? Kind.CHERRY_GROVE : Kind.FLOWER_FOREST;
		if (angle >= -112 && angle < -45) return second && variant > 0.45 ? Kind.OLD_GROWTH_BIRCH_FOREST : Kind.BIRCH_FOREST;
		if (angle >= 112) return Kind.SNOWY_TAIGA;
		return second && variant > 0.2 ? Kind.OLD_GROWTH_PINE_TAIGA : Kind.TAIGA;
	}

	// Return landmarks (S4): a door home in a small clearing, deep in the woodland.

	static final int LANDMARK_GRID = 256, LANDMARK_START = 700, CLEARING = 6;

	/** A landmark: its door's position, the height it stands on, and the way its door and path face. */
	record Landmark(int x, int z, net.minecraft.core.Direction facing) { }

	/** The landmark of a 256-block grid cell, if it has one. */
	static Landmark landmark(int cellX, int cellZ) {
		long h = hash(cellX * 7919L + 13, cellZ * 104729L + 7);
		if (Math.floorMod(h, 4) == 0) return null;
		// Two chunks either way of the cell's middle, and 6 to 9 blocks into its chunk, so it fits the chunks beside it.
		int x = cellX * LANDMARK_GRID + (8 + (int) Math.floorMod(h >>> 8, 5) - 2) * 16 + 6 + (int) Math.floorMod(h >>> 12, 4);
		int z = cellZ * LANDMARK_GRID + (8 + (int) Math.floorMod(h >>> 16, 5) - 2) * 16 + 6 + (int) Math.floorMod(h >>> 20, 4);
		BlockPos centre = centre(x, z);
		if (centre == null || Math.sqrt(Math.pow(x - centre.getX(), 2) + Math.pow(z - centre.getZ(), 2)) < LANDMARK_START) return null;
		var kind = ringKind(x, z);
		if (kind.orchard() || kind == Kind.DARK_FOREST || kind == Kind.OLD_GROWTH_PINE_TAIGA || kind == Kind.GROVE) return null;
		return new Landmark(x, z, net.minecraft.core.Direction.from2DDataValue((int) Math.floorMod(h >>> 24, 4)));
	}

	/** The landmark of the grid cell holding this column, if any. A landmark keeps well inside its cell. */
	static Landmark landmarkAt(int x, int z) {
		return landmark(Math.floorDiv(x, LANDMARK_GRID), Math.floorDiv(z, LANDMARK_GRID));
	}

	/** The ground's height before ponds: flat over the core, gentle hills beyond. */
	static int ground(int x, int z) {
		BlockPos centre = centre(x, z);
		if (centre == null) return FLOOR;
		int dx = x - centre.getX(), dz = z - centre.getZ();
		int out = Math.max(Math.abs(dx), Math.abs(dz)) - CORE;
		if (out <= 0) return FLOOR;
		double amplitude = out < 34 ? 3.0 * out / 34 : Math.min(8, 3 + (out - 34) / 40.0);
		double height = amplitude * (0.65 * sample(HILLS, x, z, 64) + 0.35 * sample(BUMPS, x, z, 24));
		// Orchards are flat, at the height of their centre, easing into the land around over eight blocks.
		for (int orchardX : new int[]{-ORCHARD_DISTANCE, ORCHARD_DISTANCE}) {
			double ox = dx - orchardX, distance = Math.sqrt(ox * ox + (double) dz * dz);
			if (distance < ORCHARD_RADIUS + 12) {
				int level = groundAt(centre.getX() + orchardX, centre.getZ());
				double blend = Math.clamp((distance - ORCHARD_RADIUS - 4) / 8, 0, 1);
				height = (level - FLOOR) * (1 - blend) + height * blend;
			}
		}
		// Landmark clearings are flat at their door's height, easing into the land around over six blocks.
		var landmark = landmarkAt(x, z);
		if (landmark != null) {
			double distance = Math.sqrt(Math.pow(x - landmark.x(), 2) + Math.pow(z - landmark.z(), 2));
			if (distance < CLEARING + 6) {
				int level = groundAt(landmark.x(), landmark.z());
				double blend = Math.clamp((distance - CLEARING) / 6, 0, 1);
				height = (level - FLOOR) * (1 - blend) + height * blend;
			}
		}
		return FLOOR + (int) Math.round(height);
	}

	/** The plain hills at a column, without the orchard flattening. */
	private static int groundAt(int x, int z) {
		BlockPos centre = centre(x, z);
		int out = Math.max(Math.abs(x - centre.getX()), Math.abs(z - centre.getZ())) - CORE;
		double amplitude = out < 34 ? 3.0 * out / 34 : Math.min(8, 3 + (out - 34) / 40.0);
		return FLOOR + (int) Math.round(amplitude * (0.65 * sample(HILLS, x, z, 64) + 0.35 * sample(BUMPS, x, z, 24)));
	}

	/** A pond: its centre, radius, deepest depth, and water level. */
	record Pond(int x, int z, int radius, int depth, int level) { }

	private static long hash(long a, long b) {
		long h = a * 0x9E3779B97F4A7C15L ^ b * 0xC2B2AE3D27D4EB4FL ^ 0x5a17_0b0eL;
		h ^= h >>> 31; h *= 0xBF58476D1CE4E5B9L; h ^= h >>> 29;
		return h;
	}

	/** The pond whose grid cell is (cellX, cellZ), if that cell has one. */
	static Pond pond(int cellX, int cellZ) {
		long h = hash(cellX, cellZ);
		if (Math.floorMod(h, 3) != 0) return null;
		int x = cellX * POND_GRID + 8 + (int) Math.floorMod(h >>> 8, POND_GRID - 16);
		int z = cellZ * POND_GRID + 8 + (int) Math.floorMod(h >>> 20, POND_GRID - 16);
		BlockPos centre = centre(x, z);
		if (centre == null) return null;
		if (Math.max(Math.abs(x - centre.getX()), Math.abs(z - centre.getZ())) < POND_CLEARANCE + 10) return null;
		if (kind(x, z).orchard()) return null;
		var landmark = landmarkAt(x, z);
		if (landmark != null && Math.abs(landmark.x() - x) < 30 && Math.abs(landmark.z() - z) < 30) return null;
		int radius = 3 + (int) Math.floorMod(h >>> 32, 4);
		int depth = 1 + (int) Math.floorMod(h >>> 40, 3);
		return new Pond(x, z, radius, depth, ground(x, z));
	}

	/** What a column holds: its solid top, and the water surface above it when it lies in a pond (else -1). */
	record Column(int top, int water, boolean sandy) { }

	static Column column(int x, int z) {
		int top = ground(x, z);
		int cellX = Math.floorDiv(x, POND_GRID), cellZ = Math.floorDiv(z, POND_GRID);
		for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) {
			var pond = pond(cellX + ox, cellZ + oz);
			if (pond == null) continue;
			double distance = Math.sqrt(Math.pow(x - pond.x(), 2) + Math.pow(z - pond.z(), 2));
			double edge = pond.radius() + 0.8 * sample(SHORE, x, z, 6);
			if (distance <= edge) {
				int depth = Math.max(1, (int) Math.round(pond.depth() * (1 - Math.pow(distance / Math.max(1, edge), 2))));
				return new Column(pond.level() - depth, pond.level(), true);
			}
			if (distance <= edge + 4) {
				// The bank slopes down to the water over four blocks.
				double t = (distance - edge) / 4;
				top = (int) Math.round(pond.level() * (1 - t) + top * t);
				return new Column(top, -1, distance <= edge + 1);
			}
		}
		return new Column(top, -1, false);
	}
}
