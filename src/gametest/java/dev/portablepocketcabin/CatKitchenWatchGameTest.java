package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

public final class CatKitchenWatchGameTest {
	@GameTest
	public void kitchenWatchExcludesActiveAndOccupiedStations(GameTestHelper h) {
		var level = h.getLevel();
		var pos = new BlockPos(2,2,2);
		var surface = h.absolutePos(pos);
		var station = surface.east();
		var cat = h.spawn(EntityTypes.CAT,1,2,1);
		h.setBlock(pos,CookingBlocks.PREP_COUNTER);
		h.assertTrue(CatKitchenWatch.available(level,cat,surface,station),"An idle counter is a perch");
		h.assertTrue(!CatKitchenWatch.available(level,cat,surface,surface),"Never sit on the active station");
		var counter = (CookingStationBlockEntity)level.getBlockEntity(surface);
		counter.setItem(0,new ItemStack(Items.COD));
		h.assertTrue(!CatKitchenWatch.available(level,cat,surface,station) && counter.getItem(0).is(Items.COD),
			"Leave ingredients alone and reject a busy counter");
		counter.clearContent();
		h.setBlock(pos.above(),CookingBlocks.MIXING_BOWL);
		h.assertTrue(!CatKitchenWatch.available(level,cat,surface,station),"Leave the mixing bowl clear");
		h.setBlock(pos.above(),Blocks.AIR);
		h.setBlock(pos,CookingBlocks.STOVE);
		h.assertTrue(!CatKitchenWatch.available(level,cat,surface,station),"No stove perching");
		h.setBlock(pos,CabinFurniture.DINING_TABLE);
		h.assertTrue(CatKitchenWatch.available(level,cat,surface,station),"A clear dining table is an alternative");
		h.succeed();
	}
}
