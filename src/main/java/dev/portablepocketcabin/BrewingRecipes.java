package dev.portablepocketcabin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.Level;
import java.util.*;

/** Discover the shortest vanilla route from water. Rebuild when the server swaps its brewing registry. */
final class BrewingRecipes {
	record Step(ItemStack input, ItemStack reagent, ItemStack output) {}
	record Route(Identifier key, ItemStack output, List<Step> steps) {}
	static ItemStack water() { return PotionContents.createItemStack(Items.POTION, Potions.WATER); }

	private static final Map<PotionBrewing,BrewingRecipes> CACHE = new WeakHashMap<>();
	static synchronized BrewingRecipes of(Level level) {
		return CACHE.computeIfAbsent(level.potionBrewing(), BrewingRecipes::new);
	}

	final Map<Identifier,Route> routes = new LinkedHashMap<>();
	final List<Identifier> keys;
	static Identifier key(ItemStack potion) {
		var contents = potion.get(DataComponents.POTION_CONTENTS);
		if (contents == null || contents.potion().isEmpty()) return null;
		var id = contents.potion().get().unwrapKey().orElseThrow().identifier();
		if (!id.getNamespace().equals("minecraft") || !(potion.is(Items.POTION)
			|| potion.is(Items.SPLASH_POTION) || potion.is(Items.LINGERING_POTION))) return null;
		return PortablePocketCabin.id("brew/" + ProductionPolicy.id(potion).getPath() + "/" + id.getPath());
	}

	private BrewingRecipes(PotionBrewing brewing) {
		var ingredients = BuiltInRegistries.ITEM.stream()
			.filter(item -> item != Items.AIR && BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("minecraft"))
			.map(ItemStack::new).filter(brewing::isIngredient)
			.sorted(Comparator.comparing(brewing::isContainerIngredient)).toList();
		var pending = new ArrayDeque<Route>();
		pending.add(new Route(key(water()),water(),List.of()));
		while (!pending.isEmpty()) {
			var current = pending.remove();
			for (var ingredient : ingredients) {
				if (!brewing.hasMix(current.output,ingredient)) continue;
				var output = brewing.mix(ingredient,current.output.copy());
				var key = key(output);
				if (key == null || routes.containsKey(key)) continue;
				var steps = new ArrayList<>(current.steps);
				steps.add(new Step(current.output,ingredient,output));
				var route = new Route(key,output,List.copyOf(steps));
				routes.put(key,route);
				pending.add(route);
			}
		}
		keys = routes.keySet().stream().sorted(Comparator.comparing(k -> {
			var parts = k.getPath().split("/");
			return parts[2].replaceFirst("^(long|strong)_","") + "/" + parts[2] + "/" +
				(parts[1].equals("potion") ? "1" : parts[1].equals("splash_potion") ? "2" : "3");
		})).toList();
	}
}
