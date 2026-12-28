package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Settings belong to a cabin. Keep them even when the last stored stack is withdrawn. */
record ProductionPolicy(Map<Identifier,Rule> recipes, Map<Identifier,Integer> locks, boolean unpack, long checked, GearPlans gear, KitchenPlans kitchen, BrewingPlans brewing, Set<Identifier> products) {
	static final ProductionPolicy EMPTY = new ProductionPolicy(Map.of(),Map.of(),true,-1,GearPlans.EMPTY,KitchenPlans.EMPTY,BrewingPlans.EMPTY,Set.of());
	static final int OFF = 0, DEMAND = 1, STOCK = 2;
	static final int PROTECTED = 1, LOADOUT = 2;
	static final int PREFER = 1, ONLY = 2;
	static final Codec<ProductionPolicy> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.unboundedMap(Identifier.CODEC,Rule.CODEC).fieldOf("recipes").forGetter(ProductionPolicy::recipes),
		Codec.unboundedMap(Identifier.CODEC,Codec.intRange(1,2)).fieldOf("locks").forGetter(ProductionPolicy::locks),
		Codec.BOOL.fieldOf("unpack").forGetter(ProductionPolicy::unpack),
		Codec.LONG.fieldOf("checked").forGetter(ProductionPolicy::checked),
		GearPlans.CODEC.optionalFieldOf("gear", GearPlans.EMPTY).forGetter(ProductionPolicy::gear),
		KitchenPlans.CODEC.optionalFieldOf("kitchen",KitchenPlans.EMPTY).forGetter(ProductionPolicy::kitchen),
		BrewingPlans.CODEC.optionalFieldOf("brewing",BrewingPlans.EMPTY).forGetter(ProductionPolicy::brewing),
		Identifier.CODEC.listOf().<Set<Identifier>>xmap(Set::copyOf, products -> products.stream().sorted().toList())
			.optionalFieldOf("products", Set.of()).forGetter(ProductionPolicy::products)
	).apply(i,ProductionPolicy::new));

	record Rule(Identifier product, int mode, int min, int max, int preference, List<Identifier> ingredients, long completed) {
		Rule(Identifier product,int mode,int min,int max,int preference,List<Identifier> ingredients) {
			this(product,mode,min,max,preference,ingredients,0);
		}
		Rule completedBatch() {
			return new Rule(product,mode,min,max,preference,ingredients,completed==Long.MAX_VALUE ? completed : completed+1);
		}
		static final Codec<Rule> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("product").forGetter(Rule::product),
			Codec.intRange(0,2).fieldOf("mode").forGetter(Rule::mode),
			Codec.intRange(1,1000000).fieldOf("min").forGetter(Rule::min),
			Codec.intRange(1,1000000).fieldOf("max").forGetter(Rule::max),
			Codec.intRange(0,2).fieldOf("preference").forGetter(Rule::preference),
			Identifier.CODEC.listOf().fieldOf("ingredients").forGetter(Rule::ingredients),
			Codec.LONG.optionalFieldOf("completed_stock_batches",0L).forGetter(Rule::completed)
		).apply(i,Rule::new));

		Rule { ingredients = List.copyOf(ingredients); }
		Rule(Identifier product) { this(product, DEMAND,32,128,0,List.of()); }
		Rule targets(int mode, int min, int max) {
			return new Rule(product,mode,min,max,preference,ingredients,completed);
		}
		Rule preferences(int preference,List<Identifier> ingredients) {
			return new Rule(product,mode,min,max,preference,ingredients,completed);
		}
		boolean preferred(ItemStack stack) { return preference != 0 && ingredients.contains(id(stack)); }

	}

	ProductionPolicy {
		recipes = Collections.unmodifiableMap(new LinkedHashMap<>(recipes));
		locks = Map.copyOf(locks);
		products = Set.copyOf(products);
	}
	ProductionPolicy recipe(Identifier id, Rule value) {
		var next = new LinkedHashMap<>(recipes);
		// Different recipes can make the same item. Only one recipe owns its stock target.
		if (value.mode()==STOCK) next.replaceAll((key,other) ->
			other.mode()==STOCK && other.product().equals(value.product())
				? other.targets(DEMAND,other.min(),other.max()) : other);
		next.put(id,value);
		return new ProductionPolicy(next,locks,unpack,checked,gear,kitchen,brewing,products);
	}
	ProductionPolicy lock(Identifier id,int mode) {
		var next = new HashMap<>(locks);
		if (mode == 0) next.remove(id); else next.put(id,mode);
		return new ProductionPolicy(recipes,next,unpack,checked,gear,kitchen,brewing,products);
	}
	ProductionPolicy toggleUnpacking() { return new ProductionPolicy(recipes,locks,!unpack,checked,gear,kitchen,brewing,products); }
	ProductionPolicy checked(long time) { return new ProductionPolicy(recipes,locks,unpack,time,gear,kitchen,brewing,products); }
	ProductionPolicy gear(GearPlans value) { return new ProductionPolicy(recipes,locks,unpack,checked,value,kitchen,brewing,products); }
	ProductionPolicy kitchen(KitchenPlans value) { return new ProductionPolicy(recipes,locks,unpack,checked,gear,value,brewing,products); }
	ProductionPolicy brewing(BrewingPlans value) { return new ProductionPolicy(recipes,locks,unpack,checked,gear,kitchen,value,products); }
	// A template remembers only an ordinary item ID for storage settings, never a recipe or item data.
	static boolean supportsTemplate(ItemStack stack) {
		if (special(stack)) return false;
		var namespace = id(stack).getNamespace();
		return namespace.equals("minecraft") || namespace.equals(PortablePocketCabin.MOD_ID);
	}
	ProductionPolicy remember(ItemStack stack) {
		if (!supportsTemplate(stack) || products.contains(id(stack))) return this;
		var next = new HashSet<>(products);
		next.add(id(stack));
		return new ProductionPolicy(recipes,locks,unpack,checked,gear,kitchen,brewing,next);
	}
	static Identifier id(ItemStack stack) { return BuiltInRegistries.ITEM.getKey(stack.getItem()); }
	static boolean special(ItemStack stack) {
		return !CabinStation.ordinary(stack) || stack.getItem() instanceof CabinBookItem
			|| stack.getItem() instanceof PackedCabinItem || stack.getItem() instanceof CookbookItem
			|| stack.is(CabinItems.DIMENSIONAL_ANCHOR) || stack.is(CabinItems.DIMENSIONAL_FOLDING_CORE)
			|| stack.is(CabinItems.DIMENSIONAL_LOGIC_CORE) || stack.is(CabinItems.DIMENSIONAL_FOUNDATION);
	}
	int held(CabinAutomationState state,ItemStack stack,boolean loadout) {
		int lock = locks.getOrDefault(id(stack),0);
		if (loadout && lock == LOADOUT) return 0;
		if (lock != 0 || !loadout && special(stack)) return Integer.MAX_VALUE;
		return state.reserves().getOrDefault(id(stack),0);
	}
}
