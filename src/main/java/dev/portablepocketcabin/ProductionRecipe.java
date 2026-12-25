package dev.portablepocketcabin;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import java.nio.file.Files;
import java.util.*;
import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.ProductionPolicy.*;

/** Only ordinary, fixed-output recipes. Dynamic and component-copying recipes are not safe previews. */
record ProductionRecipe(Identifier key, String room, Recipe<?> recipe, ItemStack result, List<Ingredient> inputs) {
	static ProductionRecipe lookup(MinecraftServer server,Identifier id) {
		return server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,id)).map(ProductionRecipe::of).orElse(null);
	}

	static ProductionRecipe of(RecipeHolder<?> holder) {
		var recipe = holder.value();
		var key = holder.id().identifier();
		if (recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe) {
			var craft = (CraftingRecipe)recipe;
			var inputs = craft.placementInfo().ingredients();
			var result = craft.assemble(CraftingInput.EMPTY);
			if (!special(result) && !inputs.isEmpty() && inputs.size() <= 9)
				return new ProductionRecipe(key,"craft",recipe,result,inputs);
		}
		if (recipe instanceof SmeltingRecipe || recipe instanceof BlastingRecipe) {
			var furnace = (AbstractCookingRecipe)recipe;
			var result = furnace.assemble(new SingleRecipeInput(ItemStack.EMPTY));
			if (!special(result)) return new ProductionRecipe(key,"smelt",recipe,result,List.of(furnace.input()));
		}
		return null;
	}

	private static final Properties COSTS = costs();
	private static Properties costs() {
		var config = FabricLoader.getInstance().getConfigDir().resolve("portable-pocket-cabin-automation.properties");
		var costs = new Properties();
		if (Files.exists(config)) try (var reader = Files.newBufferedReader(config)) {
			costs.load(reader);
		} catch (java.io.IOException | IllegalArgumentException e) {
			PortablePocketCabin.LOGGER.warn("Could not load {}",config,e);
		}
		return costs;
	}

	int price() {
		try {
			return Math.clamp(Integer.parseInt(COSTS.getProperty(id(result).toString())),1,64);
		} catch (NumberFormatException ignored) {
			if (result.getMaxStackSize() == 1 || result.is(Items.DIAMOND) || result.is(Items.NETHERITE_INGOT)) return 1;
			return result.getCount() >= 4 ? 20 : 4;
		}
	}
	boolean made(ServerPlayer player) { return player.getStats().getValue(Stats.ITEM_CRAFTED.get(result.getItem())) > 0; }
	Rule rule(ProductionPolicy policy) {
		var rule = policy.recipes().get(key);
		return rule != null && id(result).equals(rule.product()) ? rule : null;
	}
	boolean enabled(ProductionPolicy policy) {
		var rule = rule(policy);
		return rule != null && rule.mode() != OFF;
	}
	Job job(int amount) { return new Job(room,key,Identifier.withDefaultNamespace("air"),1,amount,0); }

	CabinStorageState learn(ServerPlayer player,CabinStorageState storage) {
		var state = storage.automation();
		if (!made(player) || !state.unlocked().contains(room) || rule(state.policy()) != null) return null;
		var paid = storage;
		for (int left = price(); left > 0;) {
			var take = paid.withdraw(result,left);
			if (take.moved().isEmpty()) return null;
			left -= take.moved().getCount();
			paid = take.state();
		}
		if (CabinAutomation.available(storage,result) < price()) return null;
		return paid.withAutomation(state.policy(state.policy().recipe(key,new Rule(id(result)))));
	}
}
