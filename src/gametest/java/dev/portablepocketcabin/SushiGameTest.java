package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

public final class SushiGameTest {
	@GameTest
	public void sushiRecipesResolveFromTheirInputs(GameTestHelper helper) {
		CabinGardenRecipeGameTest.assertFoundFromInputs(helper, new String[] {
			"grill/grilled_eel",
			"wok/tamagoyaki",
			"pot/sweet_soy_glaze",
			"crock/pickled_daikon",
			"pot/prawn_tempura",
			"counter/salmon_nigiri",
			"counter/tuna_nigiri",
			"counter/ebi_nigiri",
			"counter/ika_nigiri",
			"counter/tamago_nigiri",
			"counter/unagi_nigiri",
			"counter/uncut_sake_maki",
			"cutting/sake_maki",
			"counter/uncut_tekka_maki",
			"cutting/tekka_maki",
			"counter/uncut_kappa_maki",
			"cutting/kappa_maki",
			"counter/uncut_avocado_maki",
			"cutting/avocado_maki",
			"counter/uncut_futomaki",
			"cutting/futomaki",
			"counter/uncut_oshinko_maki",
			"cutting/oshinko_maki",
			"counter/uncut_california_roll",
			"cutting/california_roll",
			"counter/uncut_philadelphia_roll",
			"cutting/philadelphia_roll",
			"counter/uncut_spicy_tuna_roll",
			"cutting/spicy_tuna_roll",
			"counter/uncut_dragon_roll",
			"cutting/dragon_roll",
			"counter/uncut_rainbow_roll",
			"cutting/rainbow_roll",
			"counter/uncut_salmon_avocado_roll",
			"cutting/salmon_avocado_roll",
			"counter/ikura_gunkan",
			"counter/tuna_mayo_gunkan",
			"counter/salmon_temaki",
			"counter/prawn_tempura_temaki",
			"counter/salmon_sashimi",
			"counter/tuna_sashimi",
			"counter/white_fish_sashimi",
			"counter/squid_sashimi",
			"counter/assorted_sashimi",
			"counter/small_sushi_platter",
			"counter/deluxe_sushi_platter",
			"counter/omakase"
		});
		helper.succeed();
	}

	@GameTest
	public void rollNeedsMatAndSlicesIntoFour(GameTestHelper helper) {
		var level = helper.getLevel();
		var pos = helper.absolutePos(new BlockPos(1, 1, 1));
		var state = CookingBlocks.PREP_COUNTER.defaultBlockState();
		level.setBlockAndUpdate(pos, state);
		var counter = (ProcessStationBlockEntity) level.getBlockEntity(pos);
		counter.setItem(0, new ItemStack(CookingPlants.item("sushi_rice")));
		counter.setItem(1, new ItemStack(CookingPlants.item("nori")));
		counter.setItem(2, new ItemStack(CookingPlants.item("cucumber")));
		for (int i = 0; i < 40; i++) ProcessStationBlockEntity.serverTick(level, pos, state, counter);
		helper.assertTrue(counter.getItem(6).isEmpty() && !counter.getItem(2).isEmpty(), "Bare counter waits for a mat");
		level.setBlockAndUpdate(pos.above(), CookingBlocks.SUSHI_MAT.defaultBlockState());
		for (int i = 0; i < 40; i++) ProcessStationBlockEntity.serverTick(level, pos, state, counter);
		var roll = counter.getItem(6);
		helper.assertTrue(roll.is(CookingPlants.item("uncut_kappa_maki")), "Mat rolls cucumber maki");
		var pieces = CookingStation.CUTTING.find(level, CookingInput.of(java.util.List.of(roll))).orElseThrow().value().result().create();
		helper.assertTrue(pieces.is(CookingPlants.item("kappa_maki")) && pieces.getCount() == 4, "One roll gives four pieces");
		helper.succeed();
	}
}
