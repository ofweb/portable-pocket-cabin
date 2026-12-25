package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import net.minecraft.world.item.ItemStack;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Mail has a separate capacity. A rejected transfer leaves both inventories untouched. */
record CabinMail(List<ItemStack> contents) {
	static final int SLOTS = 27;
	static final CabinMail EMPTY = new CabinMail(List.of());
	static final Codec<CabinMail> CODEC = ItemStack.CODEC.listOf().xmap(CabinMail::new, CabinMail::contents);

	CabinMail {
		if (contents.size() > SLOTS || contents.stream().anyMatch(s -> s.isEmpty() || s.getCount() > s.getMaxStackSize()))
			throw new IllegalArgumentException("Invalid mailbox contents");
		contents = contents.stream().map(ItemStack::copy).toList();
	}

	@Override public List<ItemStack> contents() { return contents.stream().map(ItemStack::copy).toList(); }

	record Transfer(CabinMail mail, List<ItemStack> inventory) {}

	/** Only the 36 ordinary inventory slots, including the hotbar, participate. */
	Optional<Transfer> transfer(List<ItemStack> inventory, boolean collecting, int slot, int amount) {
		if (inventory.size() < 36 || slot < 0 || slot >= (collecting ? contents.size() : 36) || amount < 1)
			return Optional.empty();
		var items = inventory.stream().map(ItemStack::copy).toList();
		var player = new ArrayList<>(items);
		var box = new ArrayList<>(contents());
		var source = (collecting ? box : player).get(slot);
		if (source.isEmpty() || amount > source.getCount()) return Optional.empty();
		var destination = collecting ? player.subList(0, 36) : box;
		int remaining = amount;
		for (var stack : destination) {
			if (!ItemStack.isSameItemSameComponents(source, stack)) continue;
			int n = Math.min(remaining, stack.getMaxStackSize() - stack.getCount());
			stack.grow(n);
			remaining -= n;
			if (remaining == 0) break;
		}
		if (remaining > 0) {
			if (remaining > source.getMaxStackSize()) return Optional.empty();
			if (collecting) {
				int empty = 0;
				while (empty < 36 && !player.get(empty).isEmpty()) empty++;
				if (empty == 36) return Optional.empty();
				player.set(empty, source.copyWithCount(remaining));
			} else {
				if (box.size() == SLOTS) return Optional.empty();
				box.add(source.copyWithCount(remaining));
			}
		}
		source.shrink(amount);
		box.removeIf(ItemStack::isEmpty);
		return Optional.of(new Transfer(new CabinMail(box), player));
	}
}
