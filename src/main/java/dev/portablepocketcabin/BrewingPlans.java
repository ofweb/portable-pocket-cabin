package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import java.util.*;

record BrewingPlans(int tier, Map<Identifier,Slot> slots) {
	static final String BOOK = "brew_book", ROOM = "brew";
	static final BrewingPlans EMPTY = new BrewingPlans(0,Map.of());
	static final Codec<BrewingPlans> CODEC = RecordCodecBuilder.create(i -> i.group(
		Codec.intRange(0,5).fieldOf("tier").forGetter(BrewingPlans::tier),
		Codec.unboundedMap(Identifier.CODEC,Slot.CODEC).fieldOf("slots").forGetter(BrewingPlans::slots)
	).apply(i,BrewingPlans::new));

	record Slot(List<ItemStack> deposit, boolean exact, boolean stock, int min, int max) {
		static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
			ItemStack.CODEC.listOf(3,3).fieldOf("deposit").forGetter(Slot::deposit),
			Codec.BOOL.fieldOf("exact").forGetter(Slot::exact),
			Codec.BOOL.fieldOf("stock").forGetter(Slot::stock),
			Codec.intRange(1,32767).fieldOf("min").forGetter(Slot::min),
			Codec.intRange(1,32767).fieldOf("max").forGetter(Slot::max)
		).apply(i,Slot::new));
		Slot {
			deposit = deposit.stream().map(ItemStack::copy).toList();
			if (min > max || deposit.size()!=3 || deposit.stream().anyMatch(s -> s.getCount()!=1))
				throw new IllegalArgumentException("Invalid brewing pledge or stock limits");
		}
		boolean matches(BrewingRecipes.Route route) {
			return route != null && deposit.stream().allMatch(s -> ItemStack.matches(s,route.output()));
		}
	}
	BrewingPlans {
		slots = Collections.unmodifiableMap(new LinkedHashMap<>(slots));
		if (slots.size() > CabinBrewing.count(tier)*2) throw new IllegalArgumentException("Excess brewing slots");
	}
	int capacity() { return CabinBrewing.count(tier)*2; }
	BrewingPlans change(Identifier key,Slot value) {
		var updated = new LinkedHashMap<>(slots);
		if (value == null) updated.remove(key); else updated.put(key,value);
		return new BrewingPlans(tier,updated);
	}
	static BrewingPlans of(CabinStorageState storage) { return storage.automation().policy().brewing(); }
	CabinStorageState apply(CabinStorageState storage) {
		var state = storage.automation();
		return storage.withAutomation(state.policy(state.policy().brewing(this)));
	}
}
