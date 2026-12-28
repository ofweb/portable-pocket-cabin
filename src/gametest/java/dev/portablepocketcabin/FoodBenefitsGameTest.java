package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.Set;

import static dev.portablepocketcabin.FoodFamily.*;

public final class FoodBenefitsGameTest {
	@GameTest
	public void recipesTraceThroughIntermediateFoods(GameTestHelper h) {
		var recipes = h.getLevel().getServer().getRecipeManager().getRecipes().stream()
			.map(holder -> holder.value()).filter(CookingRecipe.class::isInstance).map(CookingRecipe.class::cast).toList();
		var missing = new java.util.ArrayList<String>();
		for (var item : BuiltInRegistries.ITEM) {
			var stack = item.getDefaultInstance();
			var id = stack.typeHolder().getRegisteredName();
			if (!id.startsWith(PortablePocketCabin.MOD_ID + ":") || !stack.has(DataComponents.FOOD)) continue;
			var profile = FoodBenefits.describe(stack, recipes);
			if (profile.values().keySet().stream().noneMatch(f -> f != HERB && f != SPICE)) missing.add(id);
		}
		h.assertTrue(missing.isEmpty(), "No effective food benefits for " + missing);
		var cheese = FoodBenefits.describe(new ItemStack(CookingItems.FRESH_CHEESE), recipes);
		h.assertTrue(cheese.values().containsKey(DAIRY), "Cheese traces back to milk");
		var chocolate = FoodBenefits.describe(new ItemStack(CookingPlants.item("chocolate")), recipes);
		h.assertTrue(chocolate.values().containsKey(CHOCOLATE), "Chocolate traces back to cocoa");
		var stew = FoodBenefits.describe(new ItemStack(CookingPlants.item("ratatouille")), recipes);
		h.assertTrue(stew.values().keySet().containsAll(Set.of(VEGETABLE, ROOT, LEAF, HERB)) && stew.ticks() == 14400, "Herbed Ratatouille");
		var ramen = FoodBenefits.describe(new ItemStack(CookingPlants.item("shoyu_ramen")), recipes);
		h.assertTrue(ramen.values().keySet().containsAll(Set.of(PORK, GRAIN, EGG)) && ramen.ticks() == 12000, "Shoyu Ramen");
		var raw = FoodBenefits.describe(new ItemStack(Items.APPLE), recipes);
		h.assertTrue(raw.values().containsKey(FRUIT) && raw.ticks() == 600, "Raw apple");
		var egg = FoodBenefits.describe(new ItemStack(CookingItems.FRIED_EGG), recipes);
		h.assertTrue(egg.processingPercent() == 15 && egg.ticks() == 1200 && egg.values().containsKey(EGG), "Frying bonus " + egg);
		var soup = FoodBenefits.describe(new ItemStack(CookingItems.VEGETABLE_SOUP), recipes);
		h.assertTrue(soup.ingredients() == 3 && soup.processes() == 4 && soup.processingPercent() == 25 && soup.ticks() == 3600, "Soup preparation " + soup);
		var fish = new ItemStack(CookingPlants.item("salmon_nigiri"));
		var plain = FoodBenefits.describe(fish, recipes);
		h.assertTrue(plain.values().keySet().containsAll(Set.of(FISH, SPICE, GRAIN)) && plain.slot() == FoodSlot.SNACK && plain.ticks() == 6000, "Sushi uses nested rice and wasabi " + plain);
		for (int q = 1; q <= 2; q++) {
			var seasoned = FoodBenefits.describe(Seasoning.apply(fish.copy(), q), recipes);
			h.assertTrue(Math.abs(seasoned.values().get(FISH) - plain.values().get(FISH) * (1 + 0.15 * q)) < 0.13, "Quality bonus " + q);
		}
		var feast = FoodBenefits.describe(new ItemStack(CookingPlants.item("omakase")), recipes);
		h.assertTrue(feast.processingPercent() == 150 && feast.slot() == FoodSlot.MEAL && feast.ticks() >= 24000, "Feast processing cap " + feast);
		var drink = FoodBenefits.describe(new ItemStack(CookingPlants.item("sencha")), recipes);
		h.assertTrue(drink.slot() == FoodSlot.DRINK && drink.values().containsKey(CAFFEINE), "Tea");
		var smoked = FoodBenefits.describe(new ItemStack(CookingPlants.item("smoked_salmon")), recipes);
		h.assertTrue(smoked.values().containsKey(FISH) && smoked.processingPercent() >= 40, "Curing and smoking");
		h.assertTrue(FoodBenefits.describe(fish, List.of()).values().isEmpty(), "Changing recipe snapshot invalidates profiles");
		h.succeed();
	}
}
