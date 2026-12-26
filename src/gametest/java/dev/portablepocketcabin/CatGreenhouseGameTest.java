package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class CatGreenhouseGameTest {
	@GameTest
	public void inspectFromAisleAndWatchRealBee(GameTestHelper h) {
		var level = h.getLevel();
		var path = new BlockPos(1,2,1);
		var crop = path.east();
		h.setBlock(path.below(),Blocks.STONE_BRICK_SLAB.defaultBlockState()
			.setValue(BlockStateProperties.SLAB_TYPE,SlabType.TOP).setValue(BlockStateProperties.WATERLOGGED,true));
		h.setBlock(crop.below(),Blocks.FARMLAND);
		h.setBlock(crop,Blocks.WHEAT);
		var cat = h.spawn(EntityTypes.CAT,path);
		var garden = new AABB(h.absolutePos(path)).minmax(new AABB(h.absolutePos(crop.above())));
		var plants = CatGreenhouse.inspectPlants(level,cat,garden);
		h.assertTrue(plants != null && plants.aisle().equals(h.absolutePos(path))
			&& plants.interest().equals(h.absolutePos(crop)) && plants.watch(level,cat),"Investigate wheat from the aisle");
		h.assertTrue(CatGreenhouse.spotBee(level,cat,garden) == null,"No phantom bees");
		var bee = h.spawn(EntityTypes.BEE,crop);
		bee.setPos(Vec3.atCenterOf(h.absolutePos(crop)).add(0,.5,0));
		float health = bee.getHealth();
		var sighting = CatGreenhouse.spotBee(level,cat,garden);
		h.assertTrue(sighting != null && sighting.watch(level,cat) && sighting.bee().equals(bee.getUUID()),"Watch the live bee");
		h.assertTrue(cat.getTarget() == null && bee.getHealth() == health && level.getBlockState(h.absolutePos(crop)).is(Blocks.WHEAT)
			&& level.getBlockState(h.absolutePos(crop.below())).is(Blocks.FARMLAND),"No hunting or crop damage");
		bee.setInvisible(true);
		h.assertTrue(!sighting.watch(level,cat),"Lose interest when the bee is hidden");
		h.succeed();
	}
}
