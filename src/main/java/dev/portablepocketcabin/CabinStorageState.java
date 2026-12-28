package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

record CabinStorageState(boolean revealed, int level, List<ItemStack> stacks, List<Session> sessions, CabinMail mail, CabinAutomationState automation, LiquidStorage liquids) {
	static final int[] CAPACITIES = {0, 54, 108, 216, 432, 864, 1728};
	static final CabinStorageState EMPTY = new CabinStorageState(false, 0, List.of());
	static final Codec<CabinStorageState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("revealed", false).forGetter(CabinStorageState::revealed),
		Codec.INT.optionalFieldOf("level", 0).forGetter(CabinStorageState::level),
		StoredStacks.CODEC.optionalFieldOf("stacks", List.of()).forGetter(CabinStorageState::stacks),
		Session.CODEC.listOf().optionalFieldOf("sessions", List.of()).forGetter(CabinStorageState::sessions),
		CabinMail.CODEC.optionalFieldOf("mail", CabinMail.EMPTY).forGetter(CabinStorageState::mail),
		CabinAutomationState.CODEC.optionalFieldOf("automation", CabinAutomationState.EMPTY).forGetter(CabinStorageState::automation),
		LiquidStorage.CODEC.optionalFieldOf("liquids", LiquidStorage.EMPTY).forGetter(CabinStorageState::liquids)
	).apply(instance, CabinStorageState::new));

	CabinStorageState {
		if (level < 0 || level > 6 || level > 0 && !revealed)
			throw new IllegalArgumentException("Invalid storage installation");
		if (liquids.used() > LiquidStorage.capacity(level)) throw new IllegalArgumentException("Liquid capacity exceeded");
		stacks = copies(stacks);
		sessions = List.copyOf(sessions);
		if (sessions.stream().map(Session::player).distinct().count() != sessions.size())
			throw new IllegalArgumentException("Duplicate storage custody session");
		if (stacks.size() + automation.craft().map(CraftReservation::slots).orElse(0) > CAPACITIES[level] || stacks.stream().anyMatch(stack ->
			stack.isEmpty() || stack.getCount() > stack.getMaxStackSize()))
			throw new IllegalArgumentException("Invalid storage contents");
	}

	CabinStorageState(boolean revealed, int level, List<ItemStack> stacks) {
		this(revealed, level, stacks, List.of(), CabinMail.EMPTY, CabinAutomationState.EMPTY, LiquidStorage.EMPTY);
	}
	CabinStorageState(boolean revealed, int level, List<ItemStack> stacks, List<Session> sessions) {
		this(revealed, level, stacks, sessions, CabinMail.EMPTY, CabinAutomationState.EMPTY, LiquidStorage.EMPTY);
	}
	boolean hasLiquids() { return level > 0 && automation.unlocked().contains(LiquidStorage.BOOK); }
	CabinStorageState withLiquids(LiquidStorage next) {
		return new CabinStorageState(revealed, level, stacks, sessions, mail, automation, next);
	}
	CabinStorageState withAutomation(CabinAutomationState next) {
		// Both menu and command cancellation remove the order. Return the original
		// inputs atomically before dropping its hold. A completed craft clears it explicitly.
		var hold = next.craft().orElse(null);
		if (hold != null && next.jobs().stream().noneMatch(hold::owns)) {
			return hold.release(withAutomation(next.craft(java.util.Optional.empty())),false);
		}
		return new CabinStorageState(revealed, level, stacks, sessions, mail, next, liquids);
	}
	CabinStorageState withMail(CabinMail value) {
		return new CabinStorageState(revealed, level, stacks, sessions, value, automation, liquids);
	}
	CabinStorageState withStacks(List<ItemStack> values) {
		return new CabinStorageState(revealed, level, values, sessions, mail, automation, liquids);
	}
	CabinStorageState withSession(Session value) {
		List<Session> updated = new ArrayList<>(sessions.stream().filter(s -> !s.player().equals(value.player())).toList());
		updated.add(value);
		return new CabinStorageState(revealed, level, stacks, updated, mail, automation, liquids);
	}
	CabinStorageState withoutSession(java.util.UUID player) {
		return new CabinStorageState(revealed, level, stacks, sessions.stream().filter(s -> !s.player().equals(player)).toList(), mail, automation, liquids);
	}
	record Escrow(ItemStack stack, boolean storage) {
		static final Codec<Escrow> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			ItemStack.CODEC.fieldOf("stack").forGetter(Escrow::stack),
			Codec.BOOL.fieldOf("storage").forGetter(Escrow::storage)
		).apply(instance, Escrow::new));
		Escrow { stack = stack.copy(); }
		@Override public ItemStack stack() { return stack.copy(); }
	}

	record Delivery(net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension,
		net.minecraft.core.BlockPos position) {
		static final Codec<Delivery> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			net.minecraft.resources.ResourceKey.codec(net.minecraft.core.registries.Registries.DIMENSION)
				.fieldOf("dimension").forGetter(Delivery::dimension),
			net.minecraft.core.BlockPos.CODEC.fieldOf("position").forGetter(Delivery::position)
		).apply(instance, Delivery::new));
	}
	record Session(java.util.UUID player, List<ItemStack> inventory, ItemStack cursor, java.util.UUID operation, Delivery delivery, List<Escrow> escrow) {
		static final Codec<Session> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			net.minecraft.core.UUIDUtil.STRING_CODEC.fieldOf("player").forGetter(Session::player),
			ItemStack.OPTIONAL_CODEC.listOf().fieldOf("inventory").forGetter(Session::inventory),
			ItemStack.OPTIONAL_CODEC.fieldOf("cursor").forGetter(Session::cursor),
			net.minecraft.core.UUIDUtil.STRING_CODEC.fieldOf("operation").forGetter(Session::operation),
			Delivery.CODEC.fieldOf("delivery").forGetter(Session::delivery),
			Escrow.CODEC.listOf().optionalFieldOf("escrow", List.of()).forGetter(Session::escrow)
		).apply(instance, Session::new));
		Session { inventory = copies(inventory); cursor = cursor.copy(); escrow = List.copyOf(escrow); }
		Session(java.util.UUID player, List<ItemStack> inventory, ItemStack cursor, java.util.UUID operation, Delivery delivery) {
			this(player, inventory, cursor, operation, delivery, List.of());
		}
		@Override public List<ItemStack> inventory() { return copies(inventory); }
		@Override public ItemStack cursor() { return cursor.copy(); }
	}

	@Override public List<ItemStack> stacks() { return copies(stacks); }
	int count(ItemStack sample) {
		int total=0;
		for (var stack : stacks) if (ItemStack.isSameItemSameComponents(stack,sample)) total+=stack.getCount();
		return total;
	}
	int capacity() { return CAPACITIES[level] - automation.craft().map(CraftReservation::slots).orElse(0); }
	int used() { return stacks.size(); }
	CabinStorageState reveal() { return new CabinStorageState(true, level, stacks, sessions, mail, automation, liquids); }
	CabinStorageState upgrade(int target) {
		if (target != level + 1) throw new IllegalArgumentException("Storage requires the previous level");
		return new CabinStorageState(revealed, target, stacks, sessions, mail, automation, liquids);
	}

	record Transfer(CabinStorageState state, ItemStack moved) { }

	// Unpack only at player deposit boundaries. Returning receipt escrow must preserve exact stack identity.
	Transfer receive(ItemStack offered,int limit,List<ItemStack> recent) {
		var unpacked = new ArrayList<ItemStack>();
		if (automation.policy().unpack() && offered.getCount() == 1 && limit > 0) {
			var empty = offered.copy();
			var box = offered.getOrDefault(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
			var bundle = offered.getOrDefault(DataComponents.BUNDLE_CONTENTS,BundleContents.EMPTY);
			box.nonEmptyItemCopyStream().forEach(unpacked::add);
			if (!unpacked.isEmpty()) empty.set(DataComponents.CONTAINER,ItemContainerContents.EMPTY);
			if (!bundle.isEmpty()) {
				bundle.itemCopyStream().forEach(unpacked::add);
				empty.set(DataComponents.BUNDLE_CONTENTS,BundleContents.EMPTY);
			}
			if (!unpacked.isEmpty()) {
				unpacked.add(empty);
				var trial = this;
				var received = new ArrayList<ItemStack>();
				for (var part : unpacked) {
					var transfer = trial.receivePart(part,part.getCount(), received);
					if (transfer.moved().getCount() != part.getCount()) {
						trial = null;
						break;
					}
					trial = transfer.state();
				}
				if (trial != null) {
					recent.addAll(received);
					return new Transfer(trial,offered.copy());
				}
			}
		}
		return receivePart(offered, limit, recent);
	}

	private Transfer receivePart(ItemStack offered, int limit, List<ItemStack> recent) {
		int count = Math.min(limit, offered.getCount());
		if (hasLiquids() && count > 0) {
			var vessel = LiquidStorage.find(offered);
			if (vessel != null && liquids.get(vessel).autoEmpty()) {
				var filled = LiquidStorage.change(this, vessel, count, false);
				if (filled != null) {
					var returned = filled.deposit(vessel.empty().copyWithCount(count), count);
					if (returned.moved().getCount() == count) {
						recent.add(returned.moved());
						return new Transfer(returned.state(), offered.copyWithCount(count));
					}
				}
			}
		}
		var intact = deposit(offered,limit);
		if (!intact.moved().isEmpty()) {
			recent.add(intact.moved());
			var policy = automation.policy().remember(intact.moved());
			if (policy != automation.policy())
				return new Transfer(intact.state().withAutomation(automation.policy(policy)), intact.moved());
		}
		return intact;
	}

	Transfer deposit(ItemStack offered, int limit) {
		List<ItemStack> result = new ArrayList<>(stacks());
		int remaining = Math.min(Math.max(0, limit), offered.getCount());
		int requested = remaining;
		for (ItemStack stack : result) {
			if (!ItemStack.isSameItemSameComponents(stack, offered)) continue;
			int count = Math.min(remaining, stack.getMaxStackSize() - stack.getCount());
			stack.grow(count);
			remaining -= count;
		}
		while (remaining > 0 && result.size() < capacity()) {
			int count = Math.min(remaining, offered.getMaxStackSize());
			result.add(offered.copyWithCount(count));
			remaining -= count;
		}
		result.sort(Comparator.comparing(stack -> BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
		return new Transfer(new CabinStorageState(revealed, level, result, sessions, mail, automation, liquids),
			requested == remaining ? ItemStack.EMPTY : offered.copyWithCount(requested - remaining));
	}

	Transfer withdraw(ItemStack selected, int limit) {
		List<ItemStack> result = new ArrayList<>(stacks());
		int remaining = Math.min(Math.max(0, limit), selected.getMaxStackSize());
		int requested = remaining;
		for (ItemStack stack : result) {
			if (!ItemStack.isSameItemSameComponents(stack, selected)) continue;
			int count = Math.min(remaining, stack.getCount());
			stack.shrink(count);
			remaining -= count;
		}
		result.removeIf(ItemStack::isEmpty);
		return new Transfer(new CabinStorageState(revealed, level, result, sessions, mail, automation, liquids),
			requested == remaining ? ItemStack.EMPTY : selected.copyWithCount(requested - remaining));
	}

	record Identity(ItemStack stack) {
		Identity { stack = stack.copyWithCount(1); }
		@Override public boolean equals(Object other) {
			return other instanceof Identity identity && ItemStack.isSameItemSameComponents(stack, identity.stack);
		}
		@Override public int hashCode() { return ItemStack.hashItemAndComponents(stack); }
	}

	List<ItemStack> entries() {
		var result = new java.util.LinkedHashMap<Identity, ItemStack>();
		for (ItemStack stack : stacks) {
			var identity = new Identity(stack);
			ItemStack entry = result.get(identity);
			if (entry == null) result.put(identity, stack.copy());
			else entry.grow(stack.getCount());
		}
		return new ArrayList<>(result.values());
	}

	private static List<ItemStack> copies(List<ItemStack> values) {
		return values.stream().map(ItemStack::copy).toList();
	}
}
