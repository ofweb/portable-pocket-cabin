package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import java.util.*;

import static dev.portablepocketcabin.ProductionPolicy.*;

/** Deposits live outside accessible stock. Splitting them keeps unstackable meals valid in saved worlds. */
record KitchenPlans(int tier,int butcher,Map<Identifier,Slot> slots,Map<Identifier,Animal> animals) {
	static final String KITCHEN="kitchen_book", BUTCHERY="butchery_book";
	static final KitchenPlans EMPTY=new KitchenPlans(0,0,Map.of(),Map.of());
	static final Codec<KitchenPlans> CODEC=RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(0,5).fieldOf("tier").forGetter(KitchenPlans::tier),
		Codec.intRange(0,4).fieldOf("butcher").forGetter(KitchenPlans::butcher),
		Codec.unboundedMap(Identifier.CODEC,Slot.CODEC).fieldOf("slots").forGetter(KitchenPlans::slots),
		Codec.unboundedMap(Identifier.CODEC,Animal.CODEC).fieldOf("animals").forGetter(KitchenPlans::animals)
	).apply(i,KitchenPlans::new));
	KitchenPlans { slots=Map.copyOf(slots); animals=Map.copyOf(animals); }

	record Slot(List<ItemStack> held,Rule rule,boolean season) {
		Slot(List<ItemStack> held,Rule rule) { this(held,rule,false); }
		static final Codec<Slot> CODEC=RecordCodecBuilder.create(i -> i.group(
			ItemStack.CODEC.listOf(1,10).fieldOf("held").forGetter(Slot::held),
			Rule.CODEC.fieldOf("rule").forGetter(Slot::rule),
			Codec.BOOL.optionalFieldOf("season",false).forGetter(Slot::season)
		).apply(i,Slot::new));
		Slot { held=held.stream().map(ItemStack::copy).toList(); }
		@Override public List<ItemStack> held() { return held.stream().map(ItemStack::copy).toList(); }
		boolean covers(ItemStack product) {
			return rule.mode()!=OFF && held.stream().mapToInt(ItemStack::getCount).sum()==10
				&& held.stream().allMatch(s -> ItemStack.isSameItemSameComponents(s,product));
		}
	}
	record Animal(boolean enabled,int keep,boolean blood) {
		static final Codec<Animal> CODEC=RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.fieldOf("enabled").forGetter(Animal::enabled),
			Codec.intRange(0,256).fieldOf("keep").forGetter(Animal::keep),
			Codec.BOOL.fieldOf("blood").forGetter(Animal::blood)
		).apply(i,Animal::new));
	}
	Animal animal(Identifier key) { return animals.getOrDefault(key,new Animal(false,0,false)); }
	KitchenPlans animal(Identifier key,Animal rule) {
		var copy=new HashMap<>(animals);
		copy.put(key,rule);
		return new KitchenPlans(tier,butcher,slots,copy);
	}
	KitchenPlans slot(Identifier key,Slot value) {
		var copy=new HashMap<>(slots);
		if (value==null) copy.remove(key); else copy.put(key,value);
		return new KitchenPlans(tier,butcher,copy,animals);
	}
	static int capacity(int tier) { return tier==5 ? 12 : tier*2; }
	static int ingredients(int tier) { return switch(tier) { case 1->3; case 2->5; case 3->7; case 4->10; default->Integer.MAX_VALUE; }; }
	static int steps(int tier) { return switch(tier) { case 1->3; case 2->5; case 3->8; case 4->12; default->Integer.MAX_VALUE; }; }
	int price(boolean meat) { return 2 << (meat ? butcher : tier); }
	static CabinStorageState save(CabinStorageState storage,KitchenPlans plans) {
		var state=storage.automation();
		return storage.withAutomation(state.policy(state.policy().kitchen(plans)));
	}
	CabinStorageState purchase(CabinStorageState storage,boolean meat) {
		if (!storage.automation().unlocked().contains(meat ? BUTCHERY : KITCHEN) || (meat ? butcher>=4 : tier>=5)) return null;
		var sample=new ItemStack(meat ? Items.IRON_INGOT : Items.AMETHYST_SHARD);
		if (CabinAutomation.available(storage,sample)<price(meat)) return null;
		return save(storage.withdraw(sample,price(meat)).state(),new KitchenPlans(tier+(meat?0:1),butcher+(meat?1:0),slots,animals));
	}
	CabinStorageState deposit(CabinStorageState storage,KitchenRecipes recipes,Identifier key) {
		var recipe=recipes.get(key);
		if (recipe==null || !storage.automation().unlocked().contains(KITCHEN) || slots.size()>=capacity(tier)
			|| slots.containsKey(key) || recipes.complexity(key).tier()>tier) return null;
		var product=recipe.result().create();
		if (CabinAutomation.available(storage,product)<10 || slots.values().stream().anyMatch(s -> s.rule.product().equals(id(product)))) return null;
		var items=new ArrayList<ItemStack>();
		for (int left=10;left>0;) {
			var transfer=storage.withdraw(product,left);
			if (transfer.moved().isEmpty()) return null;
			items.add(transfer.moved());
			storage=transfer.state();
			left-=transfer.moved().getCount();
		}
		return save(storage,slot(key,new Slot(items,new Rule(id(product),DEMAND,4,16,0,List.of()))));
	}
	CabinStorageState reclaim(CabinStorageState storage,Identifier key) {
		var slot=slots.get(key);
		if (slot==null) return null;
		for (var item : slot.held) {
			storage=RoomJobs.put(storage,item);
			if (storage==null) return null;
		}
		var state=storage.automation();
		// Unclaimed batches remain in the physical station for manual collection.
		state=state.jobs(state.jobs().stream().filter(j -> !j.room().equals(KITCHEN) || !j.recipe().equals(key)).toList());
		return save(storage.withAutomation(state),slot(key,null));
	}
}
