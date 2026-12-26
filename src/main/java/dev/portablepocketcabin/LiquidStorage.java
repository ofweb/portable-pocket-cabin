package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

/** All volumes, including reserves and collection limits, are measured in bottles. */
record LiquidStorage(Map<Identifier, Tank> tanks) {
	static final String BOOK = "liquid_storage";
	static final int MAX = Integer.MAX_VALUE / 3 * 3;
	private static final int[] BUCKETS = {0, 64, 256, 1024, 4096, 16384, MAX / 3};
	static int capacity(int level) { return BUCKETS[level] * 3; }
	static final LiquidStorage EMPTY = new LiquidStorage(Map.of());
	static final Codec<LiquidStorage> CODEC = Codec.unboundedMap(Identifier.CODEC, Tank.CODEC)
		.xmap(LiquidStorage::new, LiquidStorage::tanks);

	LiquidStorage {
		tanks = Map.copyOf(tanks);
		if (tanks.values().stream().mapToLong(Tank::amount).sum() > MAX)
			throw new IllegalArgumentException("Invalid total liquid volume");
	}

	record Tank(int amount, boolean autoEmpty, boolean locked, int reserve, int cap) {
		static final Tank EMPTY = new Tank(0, true, false, 0, 0);
		static final Codec<Tank> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.intRange(0, MAX).fieldOf("amount").forGetter(Tank::amount),
			Codec.BOOL.optionalFieldOf("auto_empty", true).forGetter(Tank::autoEmpty),
			Codec.BOOL.optionalFieldOf("locked", false).forGetter(Tank::locked),
			Codec.intRange(0, MAX).optionalFieldOf("reserve", 0).forGetter(Tank::reserve),
			Codec.intRange(0, MAX).optionalFieldOf("cap", 0).forGetter(Tank::cap)
		).apply(instance, Tank::new));
		Tank {
			if (amount < 0 || amount > MAX || reserve < 0 || reserve > MAX || cap < 0 || cap > MAX)
				throw new IllegalArgumentException("Invalid liquid quantity");
		}
		Tank volume(int next) { return new Tank(next, autoEmpty, locked, reserve, cap); }
		int available() { return locked ? 0 : Math.max(0, amount - reserve); }
	}

	int used() { return tanks.values().stream().mapToInt(Tank::amount).sum(); }
	Tank get(Vessel vessel) { return tanks.getOrDefault(vessel.key, Tank.EMPTY); }
	LiquidStorage with(Vessel vessel, Tank value) {
		var next = new HashMap<>(tanks);
		if (value.equals(Tank.EMPTY)) next.remove(vessel.key);
		else next.put(vessel.key, value);
		return new LiquidStorage(next);
	}

	/** A complete transaction returns a replacement snapshot. Failure leaves all inputs untouched. */
	static CabinStorageState change(CabinStorageState storage, Vessel vessel, int count, boolean automatic) {
		if (!storage.hasLiquids() || vessel == null || count == 0) return null;
		var liquids = storage.liquids();
		var tank = liquids.get(vessel);
		long delta = (long) count * vessel.units();
		if (delta > capacity(storage.level()) - liquids.used()) return null;
		if (-delta > (automatic ? tank.available() : tank.amount)) return null;
		if (automatic && delta > 0 && (!tank.autoEmpty || tank.cap > 0 && tank.amount + delta > tank.cap)) return null;
		return storage.withLiquids(liquids.with(vessel, tank.volume(tank.amount + (int) delta)));
	}

	/** Virtual choices only. Call supply for each selected unit before committing any transfer. */
	static List<ItemStack> choices(CabinStorageState storage) {
		if (storage == null || !storage.hasLiquids() || storage.liquids().used() == 0) return List.of();
		int buckets = CabinAutomation.available(storage, new ItemStack(Items.BUCKET));
		int bottles = CabinAutomation.available(storage, new ItemStack(Items.GLASS_BOTTLE));
		var samples = new ArrayList<ItemStack>();
		for (var vessel : vessels()) {
			int count = storage.liquids().get(vessel).available() / vessel.units();
			count = Math.min(count, vessel.container == Items.BUCKET ? buckets : bottles);
			if (count > 0) samples.add(vessel.sample.copyWithCount(count));
		}
		return samples;
	}

	/** Fill one real container for a station that will later return it or let a player take it. */
	static CabinStorageState supply(CabinStorageState storage, ItemStack filled) {
		return supply(storage, filled, false);
	}

	static CabinStorageState supply(CabinStorageState storage, ItemStack filled, boolean loadout) {
		var vessel = find(filled);
		var next = change(storage, vessel, -1, true);
		if (next == null || CabinAutomation.available(next, vessel.empty(), loadout) < 1) return null;
		return next.withdraw(vessel.empty(), 1).state();
	}

	record Vessel(Identifier key, ItemStack sample, Item container) {
		int units() { return container == Items.BUCKET ? 3 : 1; }
		ItemStack empty() { return new ItemStack(container); }
		ItemStack filled() { return sample.copy(); }
	}
	static Vessel find(ItemStack stack) {
		var vessel = Catalogue.BY_ITEM.get(stack.getItem());
		return vessel != null && ItemStack.isSameItemSameComponents(vessel.sample, stack) ? vessel : null;
	}
	static List<Vessel> vessels() { return Catalogue.ALL; }

	// Initialized after item registration. Only explicitly reversible, component-exact containers qualify.
	private static class Catalogue {
		static final List<Vessel> ALL = build();
		static final Map<Item,Vessel> BY_ITEM = ALL.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
			v -> v.sample.getItem(), v -> v));
		private static List<Vessel> build() {
			var all = new ArrayList<Vessel>();
			add(all, Items.WATER_BUCKET, Items.BUCKET);
			all.add(new Vessel(BuiltInRegistries.ITEM.getKey(Items.WATER_BUCKET),
				PotionContents.createItemStack(Items.POTION, Potions.WATER), Items.GLASS_BOTTLE));
			add(all, Items.MILK_BUCKET, Items.BUCKET);
			add(all, Items.LAVA_BUCKET, Items.BUCKET);
			add(all, Items.HONEY_BOTTLE, Items.GLASS_BOTTLE);
			for (String id : """
				blood sunflower_oil pumpkin_seed_oil seawater nigari cane_juice simple_syrup cream buttermilk
				creme_fraiche yeast_culture vegetable_rennet whey cider cider_vinegar caramel_sauce apple_juice
				sweet_berry_juice melon_juice carrot_juice unstrained_berry_cordial sweet_berry_cordial apple_syrup
				chocolat_chaud kalter_kakao skimmed_milk_bucket warm_milk_bucket soured_milk_bucket
				unstrained_duck_fat rendered_duck_fat malzkaffee blackcurrant_juice solbaersaft sirop_de_cassis
				citron_presse fruchtetee nam_krajeab agua_de_jamaica agua_de_tamarindo hyldeblomstsaft rabarbersaft
				koji_amazake lye_solution prepared_mustard mayonnaise white_grape_must white_wine wine_vinegar wort
				beer strawberry_jam raspberry_jam cassis_syrup unstrained_solbaersaft unstrained_redcurrant_jelly
				strained_redcurrant_jelly redcurrant_jelly sesame_oil soaked_tamarind tamarind_paste young_red_wine
				red_wine lemon_juice hot_hibiscus strained_hibiscus tamarind_water infused_elderflower
				unstrained_rabarbersaft lime_juice coconut_milk settled_coconut_milk coconut_cream
				unstrained_achiote_oil achiote_oil dende_oil unstrained_chancaca_syrup chancaca_syrup
				vanilla_infused_cream koldskal unstrained_hyldebaersaft sweet_coconut_sauce strong_thai_tea
				strained_thai_tea brewed_black_tea unstrained_nam_takrai strained_horchata unstrained_cafe_de_olla
				unstrained_chicha_morada strained_chicha_morada limonada_suica_mix limonada_de_coco_mix aguapanela
				kinderpunsch varm_hyldebaersaft nam_manao cha_yen cha_manao nam_takrai horchata_de_arroz champurrado
				cafe_de_olla chicha_morada aguapanela_con_limon limonada_suica terere limonada_de_coco
				chilled_koldskal soy_sauce sake rice_vinegar mirin oyster_sauce japanese_mayonnaise okonomi_sauce
				tentsuyu shoyu_tare yakitori_tare mitarashi_glaze sweet_chili_sauce kra_pao_sauce lomo_saltado_sauce
				rum kirsch brun_sovs kansui cocoa_butter condensed_milk evaporated_milk dulce_de_leche chocolate_sauce
				warm_cocoa sauerbraten_marinade unstrained_lard lard unstrained_tallow tallow unstrained_schmaltz
				schmaltz unstrained_beef_stock beef_stock unstrained_chicken_stock chicken_stock unstrained_pork_stock
				pork_stock unstrained_pork_bone_broth pork_bone_broth calf_rennet unstrained_prawn_stock prawn_stock
				unstrained_fish_stock fish_stock fish_sauce herring_pickling_liquid unstrained_dashi dashi
				unstrained_worcestershire_sauce worcestershire_sauce tonkatsu_sauce som_tam_dressing pad_thai_sauce
				palm_sap sweet_berry_jam unsettled_olive_oil olive_oil unstrained_soy_milk soy_milk unstrained_mint_syrup
				mint_syrup mugicha menthe_a_leau citronnade_maison pfefferminztee sencha hojicha matcha
				""".strip().split("\\s+")) {
				var key = Identifier.fromNamespaceAndPath("portable_pocket_cabin", id);
				add(all, BuiltInRegistries.ITEM.getOptional(key).orElseThrow(), id.endsWith("_bucket") ? Items.BUCKET : Items.GLASS_BOTTLE);
			}
			return List.copyOf(all);
		}
		private static void add(List<Vessel> all, Item item, Item empty) {
			all.add(new Vessel(BuiltInRegistries.ITEM.getKey(item), new ItemStack(item), empty));
		}
	}
}
