package dev.portablepocketcabin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUseAnimation;

import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static dev.portablepocketcabin.FoodFamily.*;

/** Nutrition is derived from the synced cookbook, so matching stacks always stack and grant identical benefits. */
public final class FoodBenefits {
	public record Profile(FoodSlot slot, Map<FoodFamily, Double> values, int ticks, int ingredients,
						  int processes, int processingPercent) {}
	private static final Profile EMPTY = new Profile(FoodSlot.SNACK, Map.of(), 0, 0, 0, 0);
	private static final ThreadLocal<FoodBenefits> CACHE = new ThreadLocal<>();
	private static final String MOD = PortablePocketCabin.MOD_ID + ":";

	private record Step(String technique, List<String> inputs) {}
	private record Key(String id, int quality, boolean drink) {}
	private final Iterable<CookingRecipe> source;
	private final Map<String, Step> steps = new HashMap<>();
	private final Map<Key, Profile> profiles = new HashMap<>();

	/** A new recipe collection after reload replaces the cache. Integrated server and client have separate graphs. */
	public static Profile describe(ItemStack stack, Iterable<CookingRecipe> recipes) {
		if (stack.isEmpty() || !stack.has(DataComponents.FOOD)) return EMPTY;
		FoodBenefits table = CACHE.get();
		if (table == null || table.source != recipes) {
			table = new FoodBenefits(recipes);
			CACHE.set(table);
		}
		var key = new Key(stack.typeHolder().getRegisteredName(), stack.getOrDefault(Seasoning.DISH_QUALITY, 0),
			stack.getUseAnimation() == ItemUseAnimation.DRINK);
		return table.profiles.computeIfAbsent(key, table::calculate);
	}

	// Stacks don't store ingredient choices. Pick one stable representative per tag and output;
	// never sum multiple alternative recipes or count seasoning the same dish as cooking it again.
	private FoodBenefits(Iterable<CookingRecipe> source) {
		this.source = source;
		Map<String, Step> byproducts = new HashMap<>();
		for (var recipe : source) {
			String output = recipe.result().item().getRegisteredName();
			var inputs = recipe.ingredients().stream().map(entry -> entry.ingredient().items()
				.map(holder -> holder.getRegisteredName()).min(String::compareTo).orElse(""))
				.distinct().sorted().toList();
			if (inputs.contains(output)) continue;
			var step = new Step(recipe.technique(), inputs);
			steps.merge(output, step, FoodBenefits::choose);
			for (var extra : recipe.remainders()) {
				String id = extra.item().getRegisteredName();
				if (id.startsWith(MOD) && !inputs.contains(id)) byproducts.merge(id, step, FoodBenefits::choose);
			}
		}
		byproducts.forEach(steps::putIfAbsent);
		// The seven smoking recipes use the vanilla smoker rather than a CookingRecipe serializer.
		Map.of("bacon", "cured_pork_belly", "cocktail_sausages", "poached_cocktail_sausages", "smoked_pork", "brined_pork",
			"smoked_pork_shoulder", "cured_pork_shoulder", "smoked_salmon", "cured_salmon",
			"smoked_sausage", "raw_smoked_sausage", "smoked_tuna_loin", "salted_tuna_loin")
			.forEach((out, in) -> steps.putIfAbsent(MOD + out, new Step("smoking", List.of(MOD + in))));
	}

	private static Step choose(Step a, Step b) {
		if (a.inputs.size() != b.inputs.size()) return a.inputs.size() < b.inputs.size() ? a : b;
		return a.toString().compareTo(b.toString()) <= 0 ? a : b;
	}

	private Profile calculate(Key key) {
		Set<String> visited = new HashSet<>();
		EnumSet<FoodFamily> families = EnumSet.noneOf(FoodFamily.class);
		var pending = new ArrayDeque<String>();
		pending.push(key.id);
		int processes = 0, ingredients = 0, processing = 0;
		while (!pending.isEmpty()) {
			String id = pending.pop();
			if (!visited.add(id)) continue; // Shared intermediates, starter loops and repeated processing count once.
			Step step = steps.get(id);
			if (step != null) {
				pending.addAll(step.inputs);
				processes++;
				processing += bonus(step.technique);
			} else {
				var family = family(id);
				if (family != null) {
					families.add(family);
					// Herb leaves contribute vitality as well as extending the other effects, even in plain mint tea.
					if (family == HERB && (id.equals(MOD + "mint") || id.equals(MOD + "thyme"))) families.add(LEAF);
					ingredients++;
				}
			}
		}
		if (families.isEmpty()) return EMPTY;
		if (families.stream().allMatch(f -> f == HERB || f == SPICE)) families.add(LEAF);
		processing = Math.min(processing, 150);
		double factor = (1 + processing / 100.0) * (1 + 0.15 * key.quality);
		if (families.contains(SPICE)) factor *= 1.10;
		var values = new EnumMap<FoodFamily, Double>(FoodFamily.class);
		for (var family : families) {
			double base = switch (family) {
				case PORK, MUSHROOM, VEGETABLE, CAFFEINE -> 10;
				case FISH, SHELLFISH, LEAF, FRUIT, LEGUME, EGG, SUGAR -> 8;
				case RED_MEAT, GRAIN, NUT, DAIRY, CHOCOLATE -> 6;
				case POULTRY, ROOT -> 4;
				case HERB, SPICE -> 0;
			};
			values.put(family, family == HERB ? 20.0 : family == SPICE ? 10.0 : Math.round(base * factor * 10) / 10.0);
		}
		String name = key.id.substring(key.id.indexOf(':') + 1);
		FoodSlot slot = key.drink ? FoodSlot.DRINK : snack(name, processes) ? FoodSlot.SNACK : FoodSlot.MEAL;
		int seconds = duration(name, processes, ingredients);
		return new Profile(slot, Map.copyOf(values), seconds * (families.contains(HERB) ? 24 : 20), ingredients, processes, processing);
	}

	private static int duration(String name, int steps, int ingredients) {
		if (name.equals("omakase") || name.equals("deluxe_sushi_platter")) return 1200;
		if (steps == 0) return 30;
		if (steps == 1 && ingredients <= 1) return 60;
		if (steps <= 4 && ingredients <= 3) return 180;
		if (steps <= 10 && ingredients <= 6) return 300;
		// Ramen's condiments share long fermentation chains. It stays in the complex meal tier.
		if (name.equals("shoyu_ramen") || steps <= 18 && ingredients <= 12) return 600;
		return 900;
	}

	private static boolean snack(String name, int steps) {
		if (steps == 0 || name.endsWith("_nigiri") || name.endsWith("_maki") || name.endsWith("_temaki")
			|| name.endsWith("_gunkan") || name.endsWith("_sashimi") && !name.equals("assorted_sashimi")
			|| name.endsWith("_roll")) return true;
		return switch (name) {
			case "maki_sushi", "futomaki", "cookie", "pumpkin_pie", "caramel", "chocolate", "yogurt", "whipped_cream",
				"fried_doughnut", "berliner", "pretzel", "tarte_tatin", "profiteroles", "gougeres", "brigadeiros", "brunsviger",
				"rodgrod", "gammeldags_aeblekage", "rodgrod_med_flode", "madeleines", "kasekuchen", "dorayaki", "taiyaki",
				"daifuku_mochi", "gingerbread", "kammerjunkere", "rice_pudding", "vanilla_custard", "creme_brulee",
				"apfelstrudel", "bienenstich", "risalamande_med_kirsebaersauce", "koldskal_med_kammerjunkere", "aebleskiver",
				"mango_sticky_rice", "bua_loy", "khanom_krok", "tub_tim_grob", "sangkhaya_fak_thong", "churros", "flan_napolitano",
				"arroz_con_leche", "alfajores_de_maicena", "picarones", "conchas", "mitarashi_dango", "caneles",
				"schwarzwalder_kirschtorte", "mazamorra_morada", "dried_apple", "dried_sweet_berries", "jerky" -> true;
			default -> false;
		};
	}

	private static int bonus(String technique) {
		return switch (technique) {
			case "ageing", "ageing_mirin", "ageing_miso", "ripening" -> 30;
			case "fermenting", "brewing_sake", "brewing_soy_sauce", "making_wine", "culturing", "culturing_koji", "souring" -> 25;
			case "smoking", "curing", "curing_in_lime", "dry_curing", "salt_curing", "brining", "pickling" -> 20;
			case "cooking_in_wells", "grilling", "griddling", "roasting", "roasting_whole", "frying", "frying_paste", "frying_salsa", "frying_and_steaming",
				"deep_frying", "stir_frying", "shallow_frying", "sauteing", "searing", "baking", "baking_in_a_water_bath", "blind_baking" -> 15;
			case "boiling", "boiling_broth", "boiling_down", "steaming", "simmering", "simmering_stock", "stewing", "braising",
				"blanching", "poaching", "reducing", "cooking", "cooking_slowly", "brewing", "brewing_tea" -> 10;
			default -> 5;
		};
	}

	/** Classify the raw end of each branch only. Water, fuel, containers, salt and tools have no food family. */
	private static FoodFamily family(String id) {
		if (!id.startsWith(MOD) && !id.startsWith("minecraft:")) return null;
		String name = id.substring(id.indexOf(':') + 1);
		if (name.startsWith("beef_") || name.startsWith("lamb_") || name.startsWith("goat_")
			|| name.startsWith("rabbit_") || name.startsWith("chevon_")) return RED_MEAT;
		if (name.startsWith("pork_") || name.startsWith("pig_")) return PORK;
		if (name.startsWith("chicken_") || name.startsWith("duck_")) return POULTRY;
		return switch (name) {
			case "salmon", "cod", "pufferfish", "tropical_fish", "anchovy", "herring", "skipjack_tuna", "salmon_fillet",
				"white_fish_fillet", "tuna_loin", "salmon_roe", "cod_roe", "salmon_skin", "fish_bones", "fish_guts",
				"fish_head", "freshwater_eel" -> FISH;
			case "prawns", "prawn_shells", "crab", "oyster", "mussels", "squid", "squid_tentacles" -> SHELLFISH;
			case "beef", "mutton", "rabbit", "leg_of_lamb", "stew_beef", "suet", "blood", "oxtail", "tripe",
				"marrow_bones", "calf_stomach" -> RED_MEAT;
			case "chicken", "dressed_chicken", "dressed_duck" -> POULTRY;
			case "porkchop", "back_fat", "ham", "spare_ribs" -> PORK;
			case "potato", "carrot", "golden_carrot", "beetroot", "onion", "red_onion", "shallot",
				"garlic", "radish", "daikon", "cassava", "sweet_potato", "water_chestnut" -> ROOT;
			case "lettuce", "cabbage", "red_cabbage", "celery", "betel_leaf", "kelp", "laver", "sea_lettuce", "wakame",
				"spring_onion", "dandelion" -> LEAF;
			case "tomato", "tomatillo", "aubergine", "bell_pepper", "courgette", "asparagus", "cactus", "cucumber",
				"pumpkin", "thai_aubergine", "rhubarb", "green_olive", "black_olive" -> VEGETABLE;
			case "brown_mushroom", "red_mushroom", "oyster_mushroom" -> MUSHROOM;
			case "apple", "golden_apple", "enchanted_golden_apple", "sweet_berries", "glow_berries", "melon_slice",
				"chorus_fruit", "avocado", "blackcurrant", "cherry", "elderberry", "grape", "green_papaya", "lemon", "lime",
				"mango", "orange", "pineapple", "plum", "raspberry", "red_grape", "redcurrant", "rosehip", "strawberry",
				"tamarind_pod", "ume_plum", "white_grape", "apricot", "coconut", "oil_palm_fruit", "kirsch" -> FRUIT;
			case "wheat", "barley", "rye", "rice", "glutinous_rice", "corn", "corn_kernels", "blue_corn", "purple_corn" -> GRAIN;
			case "white_bean", "black_bean", "azuki_bean", "long_bean", "chickpea", "soybean" -> LEGUME;
			case "milk_bucket", "skimmed_milk_bucket", "buttermilk", "whey" -> DAIRY;
			case "egg", "blue_egg", "brown_egg" -> EGG;
			case "peanut", "almond", "sunflower", "sesame_seed", "pumpkin_seeds", "rapeseed" -> NUT;
			case "basil", "bay_laurel_leaf", "cilantro", "dill", "elderflower", "holy_basil", "hops", "lemongrass",
				"makrut_lime_leaf", "marjoram", "mint", "oregano", "pandan_leaf", "parsley", "roselle", "rosemary",
				"savory", "thai_basil", "thyme" -> HERB;
			case "aji_amarillo", "allspice", "anise_seed", "annatto_seed", "birds_eye_chili", "caraway_seed", "cardamom_pod",
				"cinnamon_bark", "clove_bud", "coriander_seed", "cumin_seed", "galangal", "ginger", "green_chili",
				"mustard_seed", "nutmeg_seed", "paprika_pepper", "peppercorn", "poblano_chili", "red_chili",
				"star_anise_pod", "turmeric", "vanilla_pod", "wasabi_root" -> SPICE;
			case "honey_bottle", "sugar", "sugar_cane", "palm_sap", "rum" -> SUGAR;
			case "cocoa_beans", "cocoa_press_cake" -> CHOCOLATE;
			case "coffee_cherry", "tea_leaf", "shaded_tea_leaf", "yerba_mate_leaf" -> CAFFEINE;
			default -> null;
		};
	}
}
