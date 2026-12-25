package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.PoolElementStructurePiece;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;
import net.minecraft.world.level.levelgen.structure.pools.SinglePoolElement;

import java.util.List;

public final class BookVillageSites {
	static final StructurePieceType TYPE = (context, tag) -> new BookVillagePiece(tag);
	private static final List<Direction> SIDES = List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST);

	static void register() {
		Registry.register(BuiltInRegistries.STRUCTURE_PIECE, PortablePocketCabin.id("book_site"), TYPE);
	}

	enum Site { NONE, STALL, SHOP }

	/** One independent roll for the whole village. Never advance the vanilla jigsaw random stream. */
	static Site choose(int roll) {
		if (roll < 10) return Site.SHOP;
		return roll < 40 ? Site.STALL : Site.NONE;
	}

	public static Structure.GenerationStub extend(Identifier pool, Structure.GenerationContext context,
		Structure.GenerationStub original) {
		String[] path = pool.getPath().split("/");
		if (!pool.getNamespace().equals("minecraft") || path.length != 3 || !path[0].equals("village")
			|| !path[2].equals("town_centers")) return original;
		RandomSource random = RandomSource.create(context.seed() ^ context.chunkPos().pack() ^ 0x7F937CF5DA03L);
		Site site = choose(random.nextInt(100));
		if (site == Site.NONE) return original;
		return new Structure.GenerationStub(original.position(), builder -> {
			var pieces = original.getPiecesBuilder().build().pieces();
			pieces.forEach(builder::addPiece);
			if (pieces.isEmpty()) return;
			// Start at the square, then try the attached streets. Never replace a house or a road.
			for (var piece : pieces) {
				if (!(piece instanceof PoolElementStructurePiece jigsaw)
					|| !(jigsaw.getElement() instanceof SinglePoolElement element)) continue;
				Identifier template = element.getTemplateLocation();
				if (template == null) continue;
				String name = template.getPath();
				if (name.contains("/zombie/")) return;
				if (!name.contains("/town_centers/") && !name.contains("/streets/")) continue;
				if (tryPlace(context, builder, piece.getBoundingBox(), site, path[1], random.nextInt(4))) return;
			}
		});
	}

	private static boolean tryPlace(Structure.GenerationContext context, StructurePiecesBuilder builder,
		BoundingBox street, Site site, String style, int start) {
		int radius = site == Site.SHOP ? 4 : 1;
		for (int side = 0; side < 4; side++) {
			Direction out = SIDES.get((start + side) % 4);
			int length = out.getAxis() == Direction.Axis.X ? street.getXSpan() : street.getZSpan();
			BlockPos edge = street.getCenter().relative(out, (length - (out.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1 : 0)) / 2);
			BlockPos center = edge.relative(out, radius + 1);
			var footprint = new BoundingBox(center.getX() - radius, context.heightAccessor().getMinY(), center.getZ() - radius,
				center.getX() + radius, context.heightAccessor().getMaxY(), center.getZ() + radius);
			if (builder.findCollisionPiece(footprint) != null) continue;
			int floor = height(context, edge.relative(out));
			if (floor < context.chunkGenerator().getSeaLevel() - 1 || floor + 8 > context.heightAccessor().getMaxY()) continue;
			boolean suitable = true;
			for (int x : new int[]{-radius, radius}) {
				for (int z : new int[]{-radius, radius}) {
					if (Math.abs(height(context, center.offset(x, 0, z)) - floor) > 3) suitable = false;
				}
			}
			if (!suitable) continue;
			builder.addPiece(new BookVillagePiece(new BlockPos(center.getX(), floor, center.getZ()),
				out.getOpposite(), style, site == Site.SHOP));
			return true;
		}
		return false;
	}

	private static int height(Structure.GenerationContext context, BlockPos pos) {
		return context.chunkGenerator().getFirstOccupiedHeight(pos.getX(), pos.getZ(), Heightmap.Types.OCEAN_FLOOR_WG,
			context.heightAccessor(), context.randomState());
	}

	private BookVillageSites() {}
}
