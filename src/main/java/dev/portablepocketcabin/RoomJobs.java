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
			case GearPlans.ROOM, "enchant" -> u.enchanting().level() > 0;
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
		if (garden(j.room()) || j.room().equals(GearPlans.ROOM)) return true;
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
		if (j.room().equals(KitchenPlans.KITCHEN) || j.room().equals(KitchenPlans.BUTCHERY)) {
			var level=server.getLevel(PocketDimension.LEVEL_KEY);
			return level==null ? "Kitchen unavailable" : new KitchenProduction(level,c,c.upgrades().storage()).advance(j,false).status();
		}
		if (j.room().equals(GearPlans.ROOM)) {
			var template=c.upgrades().storage().automation().policy().gear().find(j.recipe());
			if (template==null) return "Template unavailable";
			if (!j.recipe().equals(j.step())) return "Working on "+j.step();
			return Math.ceilDiv(template.ticks()-j.elapsed(),20)+"s of enchanting left";
		}
		int left = duration(server,j) - j.elapsed();
		if (!valid(server,j)) return "Recipe unavailable";
		return left > 0 ? (left+19)/20 + "s" : garden(j.room()) ? GardenJobs.scan(server,c,j.room(),false).message : "Check station, stock, reserves and output space";
	}

	static CabinStorageState tick(ServerLevel pocket, CabinRecord cabin) {
		if (pocket == null) return cabin.upgrades().storage();
		return ProductionQueue.advance(pocket,cabin,20);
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
		if (recipe instanceof CraftingRecipe) {
			var plan = ProductionQueue.plan(pocket,cabin,storage,job);
			return plan.load()==null ? plan.result() : null;
		}

		return null;
	}

	private static boolean respects(CabinStorageState before,CabinStorageState after) {
		var ids = new HashSet<>(before.automation().reserves().keySet());
		ids.addAll(before.automation().policy().locks().keySet());
		for (var id : ids) {
			var item = BuiltInRegistries.ITEM.getOptional(id).orElse(null);
			if (item == null) continue;
			int a = count(before,item), b = count(after,item);
			if (b < a && b < before.automation().policy().held(before.automation(),new ItemStack(item),false)) return false;
		}
		return true;
	}
	private static int count(CabinStorageState storage,Item item) {
		return storage.stacks().stream().filter(s -> s.is(item) && CabinStation.ordinary(s)).mapToInt(ItemStack::getCount).sum();
	}

	// Allocation uses the same overlap-aware matcher as the manual kitchen.
	record Inputs(CabinStorageState storage,List<ItemStack> choices) {}
	private static Inputs allocate(CabinStorageState storage,List<CookingRecipe.Counted> demands) {
		return allocate(storage,demands,pool(storage));
	}

	static List<ItemStack> pool(CabinStorageState storage) {
		var pool = new ArrayList<ItemStack>();
		var state = storage.automation();
		for (var stack : storage.entries()) {
			int held = state.policy().held(state,stack,false);
			if (held >= stack.getCount()) continue;
			stack.shrink(held);
			pool.add(stack);
		}
		return pool;
	}

	static Inputs allocate(CabinStorageState storage,List<CookingRecipe.Counted> demands,List<ItemStack> pool) {
		return allocate(storage, demands, pool, java.util.Set.of());
	}

	static Inputs allocate(CabinStorageState storage, List<CookingRecipe.Counted> demands, List<ItemStack> pool,
			java.util.Set<ItemStack> liquids) {
		var amounts = CookingAllocation.allocate(demands,pool).orElse(null);
		if (amounts == null) return null;
		var choices = new ArrayList<ItemStack>();
		for (var row : amounts) {
			for (int i = 0; i < row.length; i++) if (row[i] > 0) {
				// Aggregated storage entries may represent multiple non-stackable bottles or buckets.
				var sample = pool.get(i);
				for (int left=row[i];left>0;) {
					int n=Math.min(left,sample.getMaxStackSize());
					if (liquids.contains(sample)) {
						for (int k=0; k<n; k++) {
							storage = LiquidStorage.supply(storage, sample);
							if (storage == null) return null;
						}
						choices.add(sample.copyWithCount(n));
						left -= n;
						continue;
					}
					var transfer=storage.withdraw(sample,n);
					if (transfer.moved().getCount()!=n) return null;
					storage=transfer.state();
					choices.add(transfer.moved());
					left-=n;
				}
			}
		}
		return new Inputs(storage,choices);
	}

	static CabinStorageState craft(ServerLevel level,CabinStorageState storage,CraftingRecipe recipe) {
		var info = recipe.placementInfo();
		if (info.ingredients().isEmpty() || info.slotsToIngredientIndex().size() > 9) return null;
		var paid = allocate(storage,info.ingredients().stream().map(i -> new CookingRecipe.Counted(i,1)).toList());
		return craft(level,recipe,paid);
	}

	static CabinStorageState craft(ServerLevel level,CraftingRecipe recipe,Inputs paid) {
		if (paid == null) return null;
		var info = recipe.placementInfo();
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
		if (recipe.station().heated()) result = fuel(level,result,Math.max(1,recipe.time()),recipe.heat());
		if (recipe.water() > 0) result = put(result,new ItemStack(Items.BUCKET));
		if (recipe.oil() > 0) result = put(result,new ItemStack(Items.GLASS_BOTTLE,recipe.oil()));
		for (var remainder : recipe.remainders()) result = put(result,remainder.create());
		return put(result,recipe.result().create());
	}

	static CabinStorageState put(CabinStorageState storage,ItemStack stack) {
		if (storage == null || stack.isEmpty()) return null;
		var t = storage.deposit(stack,stack.getCount());
		return t.moved().getCount() == stack.getCount() ? t.state() : null;
	}
	private static CabinStorageState fuel(ServerLevel level,CabinStorageState storage,int ticks,Optional<CookingHeat> heat) {
		// Avoid burning arbitrary wooden equipment or construction materials.
		for (var item : List.of(Items.COAL,Items.CHARCOAL,Items.STICK,Items.BLAZE_ROD)) {
			var stack = new ItemStack(item);
			var fuels = level.fuelValues();
			int burn = fuels.burnDuration(stack);
			if (burn <= 0 || heat.isPresent() && !heat.equals(CookingHeat.ofFuel(stack,fuels))) continue;
			int n = Math.min(Math.ceilDiv(ticks,burn),Math.min(64,CabinAutomation.available(storage,stack)));
			if (n > 0) storage = storage.withdraw(stack,n).state();
			ticks -= n*burn;
			if (ticks <= 0) return storage;
		}
		return null;
	}

	static Block station(CookingStation kind) {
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
			case MEAT_GRINDER -> Butchery.MEAT_GRINDER;
			case SAUSAGE_STUFFER -> Butchery.SAUSAGE_STUFFER;
			case DRYING -> CookingBlocks.DRYING_RACK;
			case AEBLESKIVE_PAN -> CookingBlocks.AEBLESKIVE_PAN;
			default -> null;
		};
	}
}
