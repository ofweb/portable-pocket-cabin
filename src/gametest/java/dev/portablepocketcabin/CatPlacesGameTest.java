package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.List;
import java.util.Optional;

public final class CatPlacesGameTest {
	@GameTest
	public void rememberBeddingAndForgetColdSpots(GameTestHelper h) {
		var level = h.getLevel();
		var cat = h.spawn(EntityTypes.CAT,2,2,2);
		var rug = h.absolutePos(new BlockPos(1,2,1));
		var warm = h.absolutePos(new BlockPos(3,2,2));
		var legacy = Optional.of(warm);
		level.setBlockAndUpdate(rug.below().below(),Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(rug.below(),CabinFurniture.RUG.defaultBlockState());
		level.setBlockAndUpdate(warm.below(),Blocks.STONE.defaultBlockState());
		level.setBlockAndUpdate(warm.north(),FireplaceBlock.FIREPLACE.defaultBlockState());
		h.assertTrue(warm.equals(CatPlaces.choose(level,cat,legacy,p -> true,b -> b-1)),"Read a legacy favourite");
		CatPlaces.remember(cat,legacy,rug);
		CatPlaces.remember(cat,legacy,rug);
		var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING,level.registryAccess());
		cat.saveWithoutId(output);
		var copy = EntityTypes.CAT.create(level,EntitySpawnReason.LOAD);
		copy.load(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),output.buildResult()));
		h.assertTrue(CatPlaces.history(copy,legacy).equals(List.of(warm,rug,rug)),"Save one vote per nap");
		h.assertTrue(CatPlaces.choose(level,copy,legacy,p -> true,b -> 0) == null,"Allow exploration");
		h.assertTrue(rug.equals(CatPlaces.choose(level,copy,legacy,p -> true,b -> b-1)),"Accept partial rug height");
		level.setBlockAndUpdate(warm.north(),FireplaceBlock.FIREPLACE.defaultBlockState().setValue(BlockStateProperties.LIT,false));
		h.assertTrue(rug.equals(CatPlaces.choose(level,copy,legacy,p -> true,b -> b==3 ? 1 : 0))
			&& CatPlaces.history(copy,legacy).equals(List.of(rug,rug)),"Discard a cold fireplace");
		level.setBlockAndUpdate(rug.below(),Blocks.AIR.defaultBlockState());
		h.assertTrue(CatPlaces.choose(level,copy,legacy,p -> true,b -> b-1)==null
			&& CatPlaces.history(copy,legacy).isEmpty(),"Forget removed furniture without reimporting old favourite");
		for (int i=0;i<20;i++) CatPlaces.remember(copy,legacy,rug);
		h.assertTrue(CatPlaces.history(copy,legacy).size()==CatPlaces.LIMIT,"Memory stays bounded");
		h.succeed();
	}
}
