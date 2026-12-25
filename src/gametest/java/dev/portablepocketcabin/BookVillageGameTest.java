package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.phys.AABB;

public final class BookVillageGameTest {
	@GameTest
	public void oneRollPerVillage(GameTestHelper helper) {
		int shops = 0, stalls = 0;
		for (int roll = 0; roll < 100; roll++) {
			switch (BookVillageSites.choose(roll)) {
				case SHOP -> shops++;
				case STALL -> stalls++;
				case NONE -> {}
			}
		}
		helper.assertTrue(shops == 10 && stalls == 30, "10% shops and 30% outdoor stands");
		var level = helper.getLevel();
		var generator = level.getChunkSource().getGenerator();
		var village = level.registryAccess().lookupOrThrow(Registries.STRUCTURE)
			.getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.withDefaultNamespace("village_plains")));
		int generated = 0;
		for (int i = 0; i < 12; i++) {
			var start = village.value().generate(village, level.dimension(), level.registryAccess(), generator,
				generator.getBiomeSource(), level.getChunkSource().randomState(), level.getStructureManager(),
				87221L, new ChunkPos(i, 1), 0, level, biome -> true);
			var sites = start.getPieces().stream().filter(BookVillagePiece.class::isInstance).toList();
			helper.assertTrue(sites.size() <= 1, "A village must not roll per street or chunk");
			for (var site : sites) {
				generated++;
				helper.assertTrue(start.getPieces().stream().noneMatch(piece -> piece != site
					&& piece.getBoundingBox().intersects(site.getBoundingBox())), "The shop must not overlap a vanilla piece");
			}
		}
		helper.assertTrue(generated > 0 && generated < 12, "Real village generation must include both selected and unselected sites");
		helper.succeed();
	}

	@GameTest
	public void savedShopsHaveTwoVendorsAndStallsOne(GameTestHelper helper) {
		var level = helper.getLevel();
		var context = StructurePieceSerializationContext.fromLevel(level);
		for (int count = 1; count <= 2; count++) {
			BlockPos center = helper.absolutePos(BlockPos.ZERO).above(32 + count * 16);
			var piece = new BookVillagePiece(center, Direction.EAST, "desert", count == 2);
			var restored = BookVillageSites.TYPE.load(context, piece.createTag(context));
			var box = restored.getBoundingBox();
			// Place separate halves to catch duplicate vendor spawns at chunk boundaries.
			for (int half = 0; half <= 1; half++) {
				var clip = new BoundingBox(half == 0 ? box.minX() : center.getX(), box.minY(), box.minZ(),
					half == 0 ? center.getX() - 1 : box.maxX(), box.maxY(), box.maxZ());
				restored.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
					level.getRandom(), clip, ChunkPos.containing(center), center);
			}
			var vendors = level.getEntitiesOfClass(Villager.class, AABB.of(box));
			try {
				helper.assertTrue(vendors.size() == count, "Wrong number of generated vendors");
				var counters = BlockPos.betweenClosedStream(box).filter(p -> level.getBlockState(p).is(BookVendors.BOOKSTALL))
					.map(BlockPos::immutable).toList();
				helper.assertTrue(counters.size() == count, "One job block per vendor");
				for (var pos : counters) helper.assertTrue(vendors.stream().filter(v -> BookVendors.worksAt(v, pos)).count() == 1,
					"Each vendor is assigned a distinct job site");
			} finally {
				vendors.forEach(Villager::discard);
				BlockPos.betweenClosedStream(box).forEach(p -> level.setBlock(p, Blocks.AIR.defaultBlockState(), 2));
			}
		}
		helper.succeed();
	}
}
