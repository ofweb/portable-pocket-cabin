package dev.portablepocketcabin;

import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import java.util.*;

/** One graph for cookbook hints, deposits and execution. Data pack reloads invalidate the server graph. */
final class KitchenRecipes {
	private static KitchenRecipes cached;
	private static int generation;
	private static Object source;
	private final Map<Identifier,CookingRecipe> recipes=new TreeMap<>();
	private final Map<Item,List<Identifier>> outputs=new HashMap<>();
	private final Map<Identifier,Complexity> limits=new HashMap<>();

	static KitchenRecipes of(MinecraftServer server) {
		var manager=server.getRecipeManager();
		if (cached==null || source!=manager || generation!=CookingStation.recipeGeneration()) {
			cached=new KitchenRecipes(manager.getRecipes());
			source=manager;
			generation=CookingStation.recipeGeneration();
		}
		return cached;
	}
	KitchenRecipes(Collection<? extends RecipeHolder<?>> all) {
		for (var holder : all) if (holder.value() instanceof CookingRecipe r && !r.technique().equals("scalding_carcass"))
			recipes.put(holder.id().identifier(),r);
		recipes.forEach((key,r) -> outputs.computeIfAbsent(r.result().create().getItem(),i -> new ArrayList<>()).add(key));
	}
	CookingRecipe get(Identifier key) { return recipes.get(key); }
	Set<Identifier> keys() { return recipes.keySet(); }
	List<Identifier> forItem(Item item) { return outputs.getOrDefault(item,List.of()); }

	record Complexity(int ingredients,int steps) {
		int tier() {
			for (int i=1;i<5;i++) if (ingredients<=KitchenPlans.ingredients(i) && steps<=KitchenPlans.steps(i)) return i;
			return 5;
		}
	}
	Complexity complexity(Identifier key) {
		return limits.computeIfAbsent(key,id -> {
			var kinds=new HashSet<String>();
			int steps=visit(id,kinds,new HashSet<>());
			return new Complexity(kinds.size(),steps);
		});
	}
	// A strainer finishes a pot of stock. Do not charge a second deposit for the unstrained bottle.
	static boolean finish(CookingRecipe parent,CookingRecipe child) {
		return parent.station()==CookingStation.STRAINER && child.station()==CookingStation.POT;
	}
	boolean simple(Identifier key) {
		var recipe=get(key);
		if (recipe==null || recipe.ingredients().size()!=1 || recipe.station()==CookingStation.SAUSAGE_STUFFER) return false;
		if (recipe.station()==CookingStation.STRAINER) {
			for (var it : recipe.ingredients().getFirst().ingredient().items().toList())
				for (var child : forItem(it.value())) if (get(child).ingredients().size()>1) return false;
		}
		return true;
	}
	private int visit(Identifier key,Set<String> kinds,Set<Identifier> seen) {
		if (!seen.add(key) || seen.size()>32) return 0;
		var recipe=get(key);
		int steps=1;
		for (var input : recipe.ingredients()) {
			var items=input.ingredient().items().toList();
			var possible=items.size()==1 ? forItem(items.getFirst().value()) : List.<Identifier>of();
			if (!possible.isEmpty()) {
				var child=possible.getFirst();
				if (simple(child) || finish(recipe,get(child))) {
					steps+=visit(child,kinds,seen);
					continue;
				}
				steps++; // Retrieve a prepared compound, whether supplied by hand or by another slot.
			}
			kinds.add(items.toString());
		}
		return steps;
	}
}
