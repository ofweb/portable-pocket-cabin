package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import java.util.*;
import static dev.portablepocketcabin.CabinAutomationState.Job;

/** One bounded order per room. Replan against live stock on completion, never overwrite a manual withdrawal. */
final class RoomJobs {
	static boolean installed(CabinRecord c,String room) {
		var u = c.upgrades();
		return switch (room) {
			case "craft" -> u.crafting().level() > 0;
			case "smelt" -> u.smelting().level() > 0;
			case "cook" -> CabinKitchen.installed(c);
			case "enchant" -> u.enchanting().level() > 0;
			case "harvest","replant" -> u.greenhouse().level() > 0;
			case "grove" -> u.arboretum().level() > 0;
			default -> false;
		};
	}
	static boolean garden(String room) { return List.of("harvest","replant","grove").contains(room); }
	static Recipe<?> recipe(MinecraftServer server,Job job) {
		return server.getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,job.recipe())).map(RecipeHolder::value).orElse(null);
	}
	static boolean valid(MinecraftServer server, Job j) {
		if (garden(j.room())) return true;
		var recipe = recipe(server,j);
		return switch (j.room()) {
			case "craft" -> recipe instanceof ShapedRecipe || recipe instanceof ShapelessRecipe;
			case "smelt" -> recipe instanceof SmeltingRecipe || recipe instanceof BlastingRecipe;
			case "cook" -> recipe instanceof CookingRecipe r && station(r.station()) != null && r.sun().isEmpty();
			case "enchant" -> server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).get(j.recipe()).isPresent();
			default -> false;
		};
	}
	static int duration(MinecraftServer server, Job job) {
		if (garden(job.room())) return 100;
		var r = recipe(server,job);
		if (r instanceof CookingRecipe cooking) return Math.max(100,cooking.time() * (cooking.station().worked() ? 20 : 1));
		if (r instanceof AbstractCookingRecipe furnace) return Math.max(20,furnace.cookingTime());
		return job.room().equals("enchant") ? 400 : 100;
	}
	static String status(MinecraftServer server,CabinRecord c,Job j) {
		int left = duration(server,j) - j.elapsed();
		if (!valid(server,j)) return "Recipe unavailable";
		return left > 0 ? (left+19)/20 + "s" : garden(j.room()) ? "Waiting for a mature plant" : "Check station, stock, reserves and output space";
	}

	static CabinStorageState tick(ServerLevel pocket, CabinRecord cabin) {
		if (pocket == null) return cabin.upgrades().storage();
		var server = pocket.getServer();
		var storage = cabin.upgrades().storage();
		var state = storage.automation();
		var jobs = new ArrayList<Job>();
		for (var j : state.jobs()) {
			if (!installed(cabin,j.room()) || !state.unlocked().contains(j.room()) || !valid(server,j)) {
				jobs.add(j);
				continue;
			}
			int time = duration(server,j);
			if (j.elapsed() >= time && server.getTickCount() % 100 != 0) {
				jobs.add(j);
				continue;
			}
			int elapsed = Math.min(time,j.elapsed()+20);
			if (elapsed < time) {
				jobs.add(j.progress(j.remaining(),elapsed));
				continue;
			}
			// A blocked order has no claim on stock. Retry once every five seconds.
			var next = garden(j.room()) ? (GardenJobs.work(server,cabin,j.room()) ? storage : null)
				: produce(pocket,cabin,storage,j);
			if (next == null) jobs.add(j.progress(j.remaining(),time));
			else {
				storage = next;
				if (j.remaining() > 1) jobs.add(j.progress(j.remaining()-1,0));
			}
		}
		return storage.withAutomation(storage.automation().jobs(jobs));
	}

	private static boolean idle(ServerLevel level,BlockPos pos,Block block) {
		return level.isLoaded(pos) && level.getBlockState(pos).is(block)
			&& (!(level.getBlockEntity(pos) instanceof Container inv) || inv.isEmpty());
	}

	static CabinStorageState produce(ServerLevel pocket,CabinRecord cabin,CabinStorageState storage,Job job) {
		var server = pocket.getServer();
		var upgrades = cabin.upgrades();
		if (job.room().equals("enchant")) {
			if (!idle(pocket,CabinEnchantmentLibrary.table(cabin),Blocks.ENCHANTING_TABLE)) return null;
			var stacks = storage.stacks();
			for (int i = 0; i < stacks.size(); i++) {
				var stack = stacks.get(i);
				if (!CabinStation.ordinary(stack) || !BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(job.tool())) continue;
				// Library preview reads the cabin's stock, so apply any earlier jobs in this tick first.
				var current = CabinRegistry.copyUpgrades(cabin,upgrades.withStorage(storage));
				var plan = CabinEnchantmentLibrary.preview(current,List.of(),new CabinEnchantmentLibrary.Source(true,i,stack),
					job.recipe(),job.level(),false,server.registryAccess());
				return plan.ready() && respects(storage,plan.afterStorage()) ? plan.afterStorage() : null;
			}
			return null;
		}
		var recipe = recipe(server,job);
		if (recipe instanceof CraftingRecipe craft) {
			if (CabinCrafting.stations(cabin,upgrades.crafting().level()).keySet().stream()
				.noneMatch(p -> idle(pocket,p,Blocks.CRAFTING_TABLE))) return null;
			return craft(pocket,storage,craft);
		}
		if (recipe instanceof AbstractCookingRecipe furnace) {
			boolean blast = recipe instanceof BlastingRecipe;
			if (CabinSmelting.stations(cabin,upgrades.smelting().level()).keySet().stream()
				.noneMatch(p -> idle(pocket,p,blast ? Blocks.BLAST_FURNACE : Blocks.FURNACE))) return null;
			for (var input : storage.stacks()) {
				if (!CabinStation.ordinary(input) || !furnace.input().test(input) || CabinAutomation.available(storage,input) == 0) continue;
				var single = new SingleRecipeInput(input.copyWithCount(1));
				if (!furnace.matches(single,pocket)) continue;
				var paid = fuel(pocket,storage.withdraw(input,1).state(),furnace.cookingTime() * (blast ? 2 : 1),Optional.empty(),true);
				return put(paid,furnace.assemble(single));
			}
		}
		if (recipe instanceof CookingRecipe cooking) {
			var block = station(cooking.station());
			for (var pos : CabinKitchen.space(cabin).volume(cabin.cellIndex())) {
				if (!idle(pocket,pos,block)) continue;
				if (cooking.station().heated() && block != CookingBlocks.OVEN && block != CookingBlocks.GRILL
					&& !idle(pocket,pos.below(),CookingBlocks.STOVE)) continue;
				return cook(pocket,storage,cooking);
			}
		}
		return null;
	}

	private static boolean respects(CabinStorageState before,CabinStorageState after) {
		for (var id : before.automation().reserves().keySet()) {
			var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
			if (item == null) continue;
			int a = count(before,item), b = count(after,item);
			if (b < a && b < before.automation().reserves().get(id)) return false;
		}
		return true;
	}
	private static int count(CabinStorageState storage,Item item) {
		return storage.stacks().stream().filter(s -> s.is(item) && CabinStation.ordinary(s)).mapToInt(ItemStack::getCount).sum();
	}

	// Allocation uses the same overlap-aware matcher as the manual kitchen.
	private record Inputs(CabinStorageState storage,List<ItemStack> choices) {}
	private static Inputs allocate(CabinStorageState storage,List<CookingRecipe.Counted> demands) {
		var pool = storage.entries().stream().filter(CabinStation::ordinary).toList();
		var held = new HashMap<>(storage.automation().reserves());
		for (var stack : pool) stack.shrink(Math.min(stack.getCount(),held.getOrDefault(BuiltInRegistries.ITEM.getKey(stack.getItem()),0)));
		var amounts = CookingAllocation.allocate(demands,pool).orElse(null);
		if (amounts == null) return null;
		var choices = new ArrayList<ItemStack>();
		for (var row : amounts) {
			for (int i = 0; i < row.length; i++) if (row[i] > 0) {
				var input = pool.get(i).copyWithCount(row[i]);
				var transfer = storage.withdraw(input,row[i]);
				if (transfer.moved().getCount() != row[i]) return null;
				storage = transfer.state();
				choices.add(input);
			}
		}
		return new Inputs(storage,choices);
	}

	static CabinStorageState craft(ServerLevel level,CabinStorageState storage,CraftingRecipe recipe) {
		var info = recipe.placementInfo();
		if (info.ingredients().isEmpty() || info.slotsToIngredientIndex().size() > 9) return null;
		var paid = allocate(storage,info.ingredients().stream().map(i -> new CookingRecipe.Counted(i,1)).toList());
		if (paid == null) return null;
		var grid = new ArrayList<ItemStack>();
		for (int index : info.slotsToIngredientIndex()) grid.add(index < 0 ? ItemStack.EMPTY : paid.choices.get(index));
		int width = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : Math.min(3,grid.size());
		if (width < 1 || width > 3) return null;
		while (grid.size() % width != 0) grid.add(ItemStack.EMPTY);
		var input = CraftingInput.of(width,grid.size()/width,grid);
		if (!recipe.matches(input,level)) return null;
		var result = put(paid.storage,recipe.assemble(input));
		for (var remainder : recipe.getRemainingItems(input)) if (!remainder.isEmpty()) result = put(result,remainder);
		return result;
	}

	static CabinStorageState cook(ServerLevel level,CabinStorageState storage,CookingRecipe recipe) {
		var demands = CookbookAvailability.demands(recipe);
		if (recipe.water() > 0) demands.add(new CookingRecipe.Counted(Ingredient.of(Items.WATER_BUCKET),1));
		if (recipe.oil() > 0) demands.add(new CookingRecipe.Counted(Ingredient.of(CookingItems.SUNFLOWER_OIL,CookingItems.PUMPKIN_SEED_OIL),recipe.oil()));
		var paid = allocate(storage,demands);
		if (paid == null) return null;
		var result = paid.storage;
		if (recipe.station().heated()) result = fuel(level,result,Math.max(1,recipe.time()),recipe.heat(),false);
		if (recipe.water() > 0) result = put(result,new ItemStack(Items.BUCKET));
		if (recipe.oil() > 0) result = put(result,new ItemStack(Items.GLASS_BOTTLE,recipe.oil()));
		for (var remainder : recipe.remainders()) result = put(result,remainder.create());
		return put(result,recipe.result().create());
	}

	private static CabinStorageState put(CabinStorageState storage,ItemStack stack) {
		if (storage == null || stack.isEmpty()) return null;
		var t = storage.deposit(stack,stack.getCount());
		return t.moved().getCount() == stack.getCount() ? t.state() : null;
	}
	private static CabinStorageState fuel(ServerLevel level,CabinStorageState storage,int ticks,Optional<CookingHeat> heat,boolean smelting) {
		if (smelting) {
			ticks -= storage.automation().burnTicks();
			if (ticks <= 0) return storage.withAutomation(storage.automation().fuel(-ticks));
		}
		// Avoid burning arbitrary wooden equipment or construction materials.
		for (var item : List.of(Items.COAL,Items.CHARCOAL,Items.STICK,Items.BLAZE_ROD)) {
			var stack = new ItemStack(item);
			var fuels = level.fuelValues();
			int burn = fuels.burnDuration(stack);
			if (burn <= 0 || heat.isPresent() && !heat.equals(CookingHeat.ofFuel(stack,fuels))) continue;
			int n = Math.min(Math.ceilDiv(ticks,burn),Math.min(64,CabinAutomation.available(storage,stack)));
			if (n > 0) storage = storage.withdraw(stack,n).state();
			ticks -= n*burn;
			if (ticks <= 0) return smelting ? storage.withAutomation(storage.automation().fuel(-ticks)) : storage;
		}
		return null;
	}

	private static Block station(CookingStation kind) {
		return switch (kind) {
			case MILL -> CookingBlocks.MILL;
			case CUTTING -> CookingBlocks.CUTTING_BOARD;
			case OVEN -> CookingBlocks.OVEN;
			case POT -> CookingBlocks.COOKING_POT;
			case GRILL -> CookingBlocks.GRILL;
			case SKILLET -> CookingBlocks.SKILLET;
			case COUNTER -> CookingBlocks.PREP_COUNTER;
			case STRAINER -> CookingBlocks.STRAINER;
			case PRESS -> CookingBlocks.PRESS;
			case MIXING_BOWL -> CookingBlocks.MIXING_BOWL;
			case CHURN -> CookingBlocks.BUTTER_CHURN;
			case WOK -> CookingBlocks.WOK;
			case MORTAR -> CookingBlocks.MORTAR;
			case CHEESE_PRESS -> CookingBlocks.CHEESE_PRESS;
			case PROOFING -> CookingBlocks.PROOFING_BASKET;
			case CROCK -> CookingBlocks.CROCK;
			case BRINE -> CookingBlocks.BRINE_BARREL;
			case AGEING -> CookingBlocks.AGEING_SHELF;
			case DAIRY_PAN -> CookingBlocks.DAIRY_PAN;
			case AEBLESKIVE_PAN -> CookingBlocks.AEBLESKIVE_PAN;
			default -> null;
		};
	}
}
