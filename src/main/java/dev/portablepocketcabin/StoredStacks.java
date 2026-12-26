package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import net.minecraft.world.item.ItemStack;

/** Save components once per identity, retaining vanilla slot counts, order and capacity accounting. */
record StoredStacks(List<ItemStack> items, List<Integer> slots) {
	private static final int RADIX = 128; // vanilla max stack size is 99
	private static final Codec<StoredStacks> GROUPED = RecordCodecBuilder.create(instance -> instance.group(
		ItemStack.CODEC.listOf().fieldOf("items").forGetter(StoredStacks::items),
		Codec.INT.listOf().fieldOf("slots").forGetter(StoredStacks::slots)
	).apply(instance, StoredStacks::new));
	static final Codec<List<ItemStack>> CODEC = Codec.withAlternative(
		GROUPED.comapFlatMap(StoredStacks::unpack, StoredStacks::pack), ItemStack.CODEC.listOf());

	static StoredStacks pack(List<ItemStack> stacks) {
		var indices = new LinkedHashMap<CabinStorageState.Identity,Integer>();
		var slots = new ArrayList<Integer>();
		for (var stack : stacks) {
			int index = indices.computeIfAbsent(new CabinStorageState.Identity(stack), key -> indices.size());
			slots.add(index * RADIX + stack.getCount());
		}
		return new StoredStacks(indices.keySet().stream().map(CabinStorageState.Identity::stack).toList(), slots);
	}

	private DataResult<List<ItemStack>> unpack() {
		var stacks = new ArrayList<ItemStack>();
		for (int slot : slots) {
			int index = slot / RADIX;
			int count = slot % RADIX;
			if (count < 1 || index >= items.size() || count > items.get(index).getMaxStackSize())
				return DataResult.error(() -> "Invalid central storage slot");
			stacks.add(items.get(index).copyWithCount(count));
		}
		return DataResult.success(stacks);
	}
}
