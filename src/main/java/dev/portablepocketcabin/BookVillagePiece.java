package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.npc.villager.VillagerType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** A street-facing stall or two-counter bookshop. Each chunk places only its own blocks and inhabitants. */
final class BookVillagePiece extends StructurePiece {
	private final Direction front;
	private final String style;

	BookVillagePiece(BlockPos center, Direction front, String style, boolean shop) {
		super(BookVillageSites.TYPE, 1, bounds(center, shop ? 4 : 1));
		this.front = front;
		this.style = style;
	}

	private static BoundingBox bounds(BlockPos center, int r) {
		return BoundingBox.fromCorners(center.offset(-r, 0, -r), center.offset(r, r == 1 ? 4 : 7, r));
	}

	BookVillagePiece(CompoundTag tag) {
		super(BookVillageSites.TYPE, tag);
		Direction saved = Direction.byName(tag.getStringOr("Front", "north"));
		front = saved != null && saved.getAxis().isHorizontal() ? saved : Direction.NORTH;
		style = tag.getStringOr("Style", "plains");
	}

	@Override
	protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
		tag.putString("Front", front.getName());
		tag.putString("Style", style);
	}

	@Override
	public void postProcess(WorldGenLevel level, StructureManager manager, ChunkGenerator generator, RandomSource random,
		BoundingBox clip, ChunkPos chunk, BlockPos pivot) {
		var build = new Build(level, clip);
		build.foundation();
		if (build.radius == 1) build.stall();
		else build.shop(random);
	}

	private final class Build {
		final WorldGenLevel level;
		final BoundingBox clip;
		final int radius = boundingBox.getXSpan() / 2;
		final BlockPos origin = boundingBox.getCenter().atY(boundingBox.minY());
		final Block planks = switch (style) {
			case "taiga", "snowy" -> Blocks.SPRUCE_PLANKS;
			case "savanna" -> Blocks.ACACIA_PLANKS;
			default -> Blocks.OAK_PLANKS;
		};
		final Block wall = switch (style) {
			case "desert" -> Blocks.SMOOTH_SANDSTONE;
			case "savanna" -> Blocks.DYED_TERRACOTTA.orange();
			case "snowy" -> Blocks.SNOW_BLOCK;
			case "taiga" -> Blocks.SPRUCE_PLANKS;
			default -> Blocks.STRIPPED_OAK_LOG;
		};
		final Block beam = switch (style) {
			case "desert" -> Blocks.CUT_SANDSTONE;
			case "savanna" -> Blocks.ACACIA_LOG;
			case "taiga", "snowy" -> Blocks.SPRUCE_LOG;
			default -> Blocks.OAK_LOG;
		};

		Build(WorldGenLevel level, BoundingBox clip) {
			this.level = level;
			this.clip = clip;
		}

		BlockPos at(int x, int y, int z) {
			return origin.relative(front.getClockWise(), x).relative(front, -z).above(y);
		}

		void put(int x, int y, int z, Block block) {
			put(x, y, z, block.defaultBlockState());
		}

		void put(int x, int y, int z, BlockState state) {
			BlockPos pos = at(x, y, z);
			if (clip.isInside(pos)) level.setBlock(pos, state, Block.UPDATE_CLIENTS);
		}

		void foundation() {
			for (int x = -radius; x <= radius; x++) {
				for (int z = -radius; z <= radius; z++) {
					BlockPos floor = at(x, 0, z);
					if (!clip.isInside(floor)) continue;
					for (int y = 1; y <= 6; y++) {
						BlockPos pos = floor.below(y);
						if (!clip.isInside(pos) || level.getBlockState(pos).isSolidRender()) break;
						level.setBlock(pos, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_CLIENTS);
					}
					put(x, 0, z, planks);
					for (int y = 1; y <= (radius == 1 ? 4 : 6); y++) put(x, y, z, Blocks.AIR);
				}
			}
		}

		void stall() {
			for (int x = -1; x <= 1; x++) {
				for (int z = -1; z <= 1; z++) put(x, 4, z, x == 0 ? Blocks.WOOL.yellow() : Blocks.WOOL.purple());
			}
			for (int x : new int[]{-1, 1}) {
				for (int y = 1; y <= 3; y++) put(x, y, 1, beam);
				put(x, 1, -1, Blocks.BOOKSHELF);
				put(x, 3, -1, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
			}
			counter(0, -1);
		}

		void shop(RandomSource random) {
			for (int x = -4; x <= 4; x++) {
				for (int z = -4; z <= 4; z++) {
					int edge = Math.max(Math.abs(x), Math.abs(z));
					if (edge == 3 && !(x == 0 && z == -3)) {
						boolean corner = Math.abs(x) == 3 && Math.abs(z) == 3;
						boolean window = (Math.abs(x) + Math.abs(z) == 5);
						for (int y = 1; y <= 4; y++) {
							put(x, y, z, corner ? beam : window && (y == 2 || y == 3) ? Blocks.GLASS : wall);
						}
					}
					put(x, 5, z, edge == 4 ? beam : planks);
					if (edge <= 3) put(x, 6, z, planks);
					if (edge <= 1) put(x, 7, z, planks);
				}
			}
			for (int x = -2; x <= 2; x++) {
				put(x, 4, -4, x == 0 ? Blocks.WOOL.yellow() : Blocks.WOOL.purple());
				for (int y = 1; y <= 3; y++) put(x, y, 2, Blocks.BOOKSHELF);
			}
			put(0, 4, -3, beam);
			for (int x : new int[]{-2, 2}) {
				put(x, 3, -4, Blocks.LANTERN.defaultBlockState().setValue(BlockStateProperties.HANGING, true));
				put(x, 1, 0, planks);
				put(x, 2, 0, Blocks.LANTERN);
				counter(x / 2, 0);
			}
			put(-2, 1, -2, Blocks.LECTERN.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front.getClockWise()));
			put(2, 1, -2, Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front.getCounterClockWise()));
			BlockPos chestPos = at(2, 1, -2);
			if (clip.isInside(chestPos) && level.getBlockEntity(chestPos) instanceof ChestBlockEntity chest) {
				chest.setItem(3, new ItemStack(Items.PAPER, 2 + random.nextInt(5)));
				chest.setItem(8, new ItemStack(Items.BOOK));
				chest.setItem(11, new ItemStack(Items.INK_SAC));
				chest.setItem(15, new ItemStack(Items.FEATHER));
				if (random.nextInt(4) == 0) chest.setItem(22, new ItemStack(Items.EMERALD));
			}
		}

		void counter(int x, int z) {
			put(x, 1, z, BookVendors.BOOKSTALL.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, front));
			BlockPos spawn = at(x, 1, z + 1);
			if (!clip.isInside(spawn)) return;
			var vendor = EntityTypes.VILLAGER.create(level.getLevel(), EntitySpawnReason.STRUCTURE);
			if (vendor == null) return;
			vendor.snapTo(spawn, front.toYRot(), 0);
			vendor.finalizeSpawn(level, level.getCurrentDifficultyAt(spawn), EntitySpawnReason.STRUCTURE, null);
			vendor.setVillagerData(vendor.getVillagerData().withType(level.registryAccess(), VillagerType.byBiome(level.getBiome(spawn))));
			BookVendors.assign(vendor, at(x, 1, z));
			level.addFreshEntityWithPassengers(vendor);
		}
	}
}
