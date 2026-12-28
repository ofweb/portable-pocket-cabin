package dev.portablepocketcabin;

import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.Map;

import static dev.portablepocketcabin.FoodFamily.*;

public final class FoodDietGameTest {
	private static FoodBenefits.Profile serving(FoodSlot slot, Map<FoodFamily,Double> values) {
		return new FoodBenefits.Profile(slot, values, 1200, values.size(), 1, 5);
	}

	@GameTest
	public void consumptionGrantsBenefitsAndReplacesOnlyItsSlot(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		for (var id : new String[]{"salmon_nigiri", "ratatouille", "sencha"}) {
			var food = new ItemStack(CookingPlants.item(id));
			food.get(DataComponents.CONSUMABLE).onConsume(h.getLevel(), player, food);
		}
		h.assertTrue(FoodDiet.diet(player).slots().size() == 3 && FoodDiet.value(player, FISH) > 0
			&& FoodDiet.value(player, VEGETABLE) > 0 && FoodDiet.value(player, CAFFEINE) > 0, "All three food slots activate");
		var apple = new ItemStack(Items.APPLE);
		apple.get(DataComponents.CONSUMABLE).onConsume(h.getLevel(), player, apple);
		h.assertTrue(FoodDiet.value(player, FISH) == 0 && FoodDiet.value(player, FRUIT) > 0
			&& FoodDiet.value(player, CAFFEINE) > 0 && FoodDiet.value(player, VEGETABLE) > 0, "Apple replaces only the sushi snack");
		h.assertTrue(FoodDiet.diet(player).history().containsKey(FISH), "Variety outlasts the serving");
		h.succeed();
	}

	@GameTest
	public void expiryRemovesRealPlayerModifiers(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		float baseHealth = player.getMaxHealth();
		var food = new FoodBenefits.Profile(FoodSlot.DRINK, Map.of(DAIRY, 10.0), 2, 1, 0, 0);
		FoodDiet.eat(player, food, player.level().getGameTime());
		h.assertTrue(player.getMaxHealth() == baseHealth + 2, "Dairy raises health");
		h.runAfterDelay(5, () -> {
			h.assertTrue(player.getMaxHealth() == baseHealth && FoodDiet.value(player, DAIRY) == 0,
				"Server tick clears expired modifiers");
			h.assertTrue(FoodDiet.diet(player).history().containsKey(DAIRY), "Variety remains");
			h.succeed();
		});
	}

	@GameTest
	public void stackingAndExpirySurviveSerialization(GameTestHelper h) {
		var state = FoodDiet.Diet.EMPTY.updated(0, serving(FoodSlot.MEAL, Map.of(GRAIN, 6.0, SUGAR, 10.0)))
			.updated(1, serving(FoodSlot.DRINK, Map.of(GRAIN, 12.0)))
			.updated(2, serving(FoodSlot.SNACK, Map.of(GRAIN, 8.0)));
		var saved = FoodDiet.Diet.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		var read = FoodDiet.Diet.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		h.assertTrue(read.equals(state) && read.combined(2).get(GRAIN) == 17.5, "Three contributions use 100%, 50%, 25%");
		h.assertTrue(read.nextChange(2) == 600 && !read.combined(600).containsKey(SUGAR), "Quick energy expires early");
		h.assertTrue(read.updated(1200, null).combined(1200).get(GRAIN) == 16, "Recompute after first slot expires");
		h.assertTrue(read.updated(1202, null).slots().isEmpty(), "All slots expire");
		h.assertTrue(read.updated(24002, null).equals(FoodDiet.Diet.EMPTY), "History fully expires");
		h.succeed();
	}

	@GameTest
	public void varietyRewardsDistinctFamiliesForOneDay(GameTestHelper h) {
		var values = new EnumMap<FoodFamily,Double>(FoodFamily.class);
		var diet = FoodDiet.Diet.EMPTY;
		for (int n = 1; n <= 10; n++) {
			values.put(FoodFamily.values()[n - 1], 5.0);
			diet = diet.updated(0, serving(FoodSlot.MEAL, values));
			int expected = new int[]{0,0,0,5,5,10,10,15,15,15,20}[n];
			h.assertTrue(diet.bonus() == expected && diet.slots().get(FoodSlot.MEAL).until() == 1200 + 12 * expected,
				"Duration for " + n + " different families");
			h.assertTrue(diet.hearts() == (n == 10 ? 2 : n >= 7 ? 1 : 0), "Hearts at " + n);
		}
		diet = diet.updated(200, serving(FoodSlot.SNACK, Map.of(FISH, 8.0))).updated(24000, null);
		h.assertTrue(diet.history().size() == 1 && diet.history().containsKey(FISH) && diet.hearts() == 0, "Rolling day");
		h.succeed();
	}
}
