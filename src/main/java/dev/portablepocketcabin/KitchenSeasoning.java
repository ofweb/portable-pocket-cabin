package dev.portablepocketcabin;

import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Only season final orders. Intermediate ingredients must remain plain for downstream recipes. */
record KitchenSeasoning(CabinStorageState storage,List<ItemStack> spices) {
	static boolean finishing(CookingRecipe recipe) {
		return recipe.station()==CookingStation.COUNTER && recipe.technique().equals("seasoning")
			&& recipe.ingredients().size()==1 && recipe.ingredients().getFirst().ingredient().test(recipe.result().create());
	}

	static boolean matches(ItemStack result,CookingRecipe recipe) {
		int quality=result.getOrDefault(Seasoning.DISH_QUALITY,0);
		if (quality>0 && recipe.tastes().isEmpty()) return false;
		return ItemStack.matches(result,Seasoning.apply(recipe.result().create(),quality));
	}

	static int count(CabinStorageState storage,CookingRecipe recipe) {
		int total=finishing(recipe) ? 0 : storage.count(recipe.result().create());
		if (!recipe.tastes().isEmpty()) for (int q=1;q<=Seasoning.WELL_BALANCED;q++)
			total+=storage.count(Seasoning.apply(recipe.result().create(),q));
		return total;
	}

	static KitchenSeasoning choose(CabinStorageState paid,CookingRecipe recipe,boolean enabled) {
		var best=trial(paid,recipe,List.of());
		if (!enabled || recipe.tastes().isEmpty()) return best;
		var options=RoomJobs.pool(paid).stream().filter(s -> s.is(Seasoning.SEASONINGS))
			.map(s -> s.copyWithCount(1)).toList();
		var candidates=new ArrayList<List<ItemStack>>();
		for (var spice : options) candidates.add(List.of(spice));
		for (int i=0;i<options.size();i++) for (int j=i+1;j<options.size();j++)
			candidates.add(List.of(options.get(i),options.get(j)));
		// Prefer a single seasoning when a second would give the same quality.
		for (int score=Seasoning.WELL_BALANCED;score>0;score--) for (var spices : candidates) {
			if (Seasoning.quality(recipe.tastes(),spices)!=score) continue;
			var attempt=trial(paid,recipe,spices);
			if (attempt!=null) return attempt;
		}
		return best;
	}

	private static KitchenSeasoning trial(CabinStorageState paid,CookingRecipe recipe,List<ItemStack> spices) {
		var extras=CookingProcess.leftovers(recipe,spices);
		if (!spices.isEmpty()) {
			var slots=new ItemStack[CookingMenu.Kind.of(recipe.station()).byproductSlots.length];
			Arrays.fill(slots,ItemStack.EMPTY);
			if (!CookingProcess.fitByproducts(slots,extras)) return null;
			for (var spice : spices) {
				var transfer=paid.withdraw(spice,1);
				if (transfer.moved().isEmpty()) return null;
				paid=transfer.state();
			}
		}
		var test=RoomJobs.put(paid,Seasoning.apply(recipe.result().create(),Seasoning.quality(recipe.tastes(),spices)));
		for (var extra : extras) test=RoomJobs.put(test,extra.create());
		return test==null ? null : new KitchenSeasoning(paid,spices);
	}
}
