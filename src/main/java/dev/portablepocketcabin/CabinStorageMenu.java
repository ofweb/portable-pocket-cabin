package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import java.util.List;
import java.util.UUID;

final class CabinStorageMenu extends AbstractContainerMenu {
	static final int ENTRY_SLOTS = 1728;
	static final MenuType<CabinStorageMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
		PortablePocketCabin.id("central_storage"), new ExtendedMenuType<>(CabinStorageMenu::new, UUIDUtil.STREAM_CODEC));
	private final UUID cabinId;
	private final ServerPlayer serverPlayer;
	private final Inventory inventory;
	private final SimpleContainer display = new SimpleContainer(ENTRY_SLOTS);
	private final SimpleContainerData data = new SimpleContainerData(OFFSET + 3 + LiquidStorage.vessels().size() * 7);
	private final java.util.ArrayList<ItemStack> identities = new java.util.ArrayList<>();
	private final java.util.Map<CabinStorageState.Identity, Integer> identitySlots = new java.util.HashMap<>();
	private boolean exhausted;
	private List<ItemStack> displayedStacks;
	private ProductionPolicy displayedPolicy;
	private int displayedCapacity = -1;
	boolean inventoryTab;

	CabinStorageMenu(int id, Inventory inventory, UUID cabinId) {
		super(TYPE, id);
		this.cabinId = cabinId;
		this.inventory = inventory;
		serverPlayer = inventory.player instanceof ServerPlayer player ? player : null;
		for (int i = 0; i < ENTRY_SLOTS; i++) addSlot(new EntrySlot(i));
		for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
			addSlot(new Slot(inventory, col + row * 9 + 9, 9 + col * 18, 68 + row * 18) {
				@Override public boolean isActive() { return inventoryTab; }
			});
		for (int col = 0; col < 9; col++) addSlot(new Slot(inventory, col, 9 + col * 18, 126));
		for (int i = 0; i < 5; i++) {
			var original = inventory.player.inventoryMenu.slots.get(i == 4 ? 45 : 5 + i);
			int x = i == 4 ? 117 : 9 + i * 18;
			addSlot(new Slot(original.container, original.getContainerSlot(), x, 40) {
				@Override public boolean isActive() { return inventoryTab; }
				@Override public boolean mayPlace(ItemStack stack) { return original.mayPlace(stack); }
				@Override public boolean mayPickup(Player player) { return original.mayPickup(player); }
				@Override public int getMaxStackSize() { return original.getMaxStackSize(); }
				@Override public net.minecraft.resources.Identifier getNoItemIcon() { return original.getNoItemIcon(); }
				@Override public void setByPlayer(ItemStack stack, ItemStack previous) { original.setByPlayer(stack, previous); }
			});
		}
		addDataSlots(data);
		if (serverPlayer != null) refresh();
	}
	static void register() { }
	int entryCount() { return data.get(0); }
	int quantity(int entry) { return (data.get(3 + entry * 2) & 0xffff) | (data.get(4 + entry * 2) << 16); }
	int used() { return data.get(1); }
	int capacity() { return data.get(2); }
	boolean recent(int slot) { return data.get(4 + ENTRY_SLOTS * 2 + slot) % 2 != 0; }
	int protection(int slot) { return data.get(4 + ENTRY_SLOTS * 2 + slot) / 2; }
	boolean inbox() { return data.get(3 + ENTRY_SLOTS * 2) != 0; }

	static final int LIQUID_BASE = 16 + ENTRY_SLOTS;
	private static final int OFFSET = 4 + ENTRY_SLOTS * 3;
	private LiquidStorage displayedLiquids;
	int liquidLevel() { return Math.abs(data.get(OFFSET)); }
	boolean liquidOwner() { return data.get(OFFSET) > 0; }
	int liquidUsed() { return number(OFFSET + 1); }
	private int number(int offset) { return (data.get(offset) & 0xffff) | data.get(offset + 1) << 16; }
	private void number(int offset, int value) {
		data.set(offset, value & 0xffff);
		data.set(offset + 1, value >>> 16);
	}
	LiquidStorage.Tank tank(int index) {
		int base = OFFSET + 3 + index * 7;
		int flags = data.get(base);
		return new LiquidStorage.Tank(number(base+1), (flags & 1) == 0, (flags & 2) != 0, number(base+3), number(base+5));
	}
	private void refreshLiquids(CabinStorageState storage, boolean owner) {
		data.set(OFFSET, storage != null && storage.hasLiquids() ? owner ? storage.level() : -storage.level() : 0);
		var liquids = liquidLevel() == 0 ? LiquidStorage.EMPTY : storage.liquids();
		if (liquids.equals(displayedLiquids)) return;
		displayedLiquids = liquids;
		number(OFFSET + 1, liquids.used());
		int offset = OFFSET + 3;
		for (var vessel : LiquidStorage.vessels()) {
			var tank = liquids.get(vessel);
			data.set(offset, (tank.autoEmpty() ? 0 : 1) | (tank.locked() ? 2 : 0));
			number(offset+1, tank.amount());
			number(offset+3, tank.reserve());
			number(offset+5, tank.cap());
			offset += 7;
		}
	}

	private boolean liquidButton(int button) {
		int index = button / 16, action = button % 16;
		if (index >= LiquidStorage.vessels().size() || action > 11 || !getCarried().isEmpty()) return false;
		var registry = CabinRegistry.get(serverPlayer.level().getServer());
		synchronized (registry) {
			var cabin = registry.find(cabinId).orElseThrow();
			var storage = cabin.upgrades().storage();
			if (!storage.hasLiquids() || cabin.upgrades().operationInProgress()) return false;
			var vessel = LiquidStorage.vessels().get(index);
			if (action < 2) {
				var main = new java.util.ArrayList<ItemStack>();
				for (int i=0; i<36; i++) main.add(inventory.getItem(i).copy());
				var next = exchange(storage, vessel, main, action == 0);
				if (next == null) {
					serverPlayer.sendSystemMessage(net.minecraft.network.chat.Component.literal(action == 0
						? "Check liquid level, empty container and inventory space."
						: "Check filled container and free storage space."), true);
					return false;
				}
				storage = next;
				for (int i=0; i<36; i++)
					if (!ItemStack.matches(main.get(i), inventory.getItem(i))) inventory.setItem(i, main.get(i));
				inventory.setChanged();
			} else {
				if (!cabin.owner().equals(serverPlayer.getUUID())) return false;
				var tank = storage.liquids().get(vessel);
				int delta = (action % 2 == 0 ? -1 : 1) * (action >= 8 ? 64 : 1) * vessel.units();
				int target = action >= 8 ? action - 4 : action;
				int max = LiquidStorage.capacity(storage.level());
				int reserve = target == 4 || target == 5 ? Math.clamp((long)tank.reserve() + delta, 0, max) : tank.reserve();
				int cap = target == 6 || target == 7 ? Math.clamp((long)tank.cap() + delta, 0, max) : tank.cap();
				var next = new LiquidStorage.Tank(tank.amount(), tank.autoEmpty() ^ action == 2, tank.locked() ^ action == 3, reserve, cap);
				storage = storage.withLiquids(storage.liquids().with(vessel, next));
			}
			registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(storage));
			if (action < 2) checkpoint();
			else CabinRegistry.flush(serverPlayer.level().getServer());
			refresh();
			return true;
		}
	}

	/** Work on a private inventory copy. The caller applies both snapshots only on success. */
	static CabinStorageState exchange(CabinStorageState storage, LiquidStorage.Vessel vessel, List<ItemStack> main, boolean fill) {
		var next = LiquidStorage.change(storage, vessel, fill ? -1 : 1, false);
		if (next == null) return null;
		var input = fill ? vessel.empty() : vessel.filled();
		var slot = main.stream().filter(stack -> ItemStack.isSameItemSameComponents(stack, input))
			.min(java.util.Comparator.comparingInt(ItemStack::getCount)).orElse(null);
		if (slot != null) slot.shrink(1);
		else {
			var transfer = next.withdraw(input, 1);
			if (transfer.moved().isEmpty()) return null;
			next = transfer.state();
		}
		if (fill) return CabinKitchenStorage.insert(main, vessel.filled()).isEmpty() ? next : null;
		return RoomJobs.put(next, vessel.empty());
	}

	@Override public boolean clickMenuButton(Player player, int button) {
		if (serverPlayer == null || !stillValid(player) || button < 0) return false;
		if (button >= LIQUID_BASE) return liquidButton(button - LIQUID_BASE);
		if (button==4) return getCarried().isEmpty() && AutomationMenu.open(serverPlayer,cabinId,AutomationMenu.CRAFT,null);
		if (button>=16) {
			int slot=button-16;
			return slot<entryCount() && !display.getItem(slot).isEmpty() && getCarried().isEmpty()
				&& AutomationMenu.open(serverPlayer,cabinId,AutomationMenu.STORAGE,display.getItem(slot).getItem());
		}
		if (button>3) return false;
		if (button == 3) return getCarried().isEmpty() && LoadoutMenu.open(serverPlayer,cabinId);
		if (button == 2) {
			if (!inbox() || !getCarried().isEmpty()) return false;
			return CabinMailbox.openStorage(serverPlayer, cabinId);
		}
		inventoryTab = button == 1;
		return true;
	}
	@Override public boolean stillValid(Player player) {
		if (serverPlayer == null) return true;
		CabinRecord cabin = CabinRegistry.get(serverPlayer.level().getServer()).find(cabinId).orElse(null);
		if (exhausted || player != serverPlayer || !player.level().dimension().equals(PocketDimension.LEVEL_KEY)
			|| !CabinStorage.mayUse(cabin, player.getUUID()) || cabin.upgrades().storage().level() == 0
			|| !PocketDimension.isWithinUsable(cabin.cellIndex(), cabin.progression().generalSize(), player.blockPosition())) return false;
		var control = CabinStorage.control(cabin);
		return player.distanceToSqr(control.getX() + .5, control.getY() + .5, control.getZ() + .5) <= 64
			&& player.level().getBlockState(control).is(Blocks.CHISELED_BOOKSHELF);
	}

	@Override public void clicked(int slot, int button, ContainerInput input, Player player) {
		if (serverPlayer == null || !stillValid(player) || input == ContainerInput.THROW
			|| slot < 0 && input == ContainerInput.PICKUP) return;
		if (slot >= 0 && slot < ENTRY_SLOTS) {
			if (input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE) return;
			ItemStack held = getCarried();
			if (!held.isEmpty() && input == ContainerInput.PICKUP) {
				deposit(held, button == 1 ? 1 : held.getCount());
			} else if ((held.isEmpty() || input == ContainerInput.QUICK_MOVE) && slot < entryCount()) {
				withdraw(display.getItem(slot).copy(), button == 1 ? 1 : display.getItem(slot).getMaxStackSize(),
					input == ContainerInput.QUICK_MOVE);
			}
		} else {
			super.clicked(slot, button, input, player);
		}
		checkpoint();
	}

	private void deposit(ItemStack source, int limit) {
		CabinRegistry registry = CabinRegistry.get(serverPlayer.level().getServer());
		synchronized (registry) {
			if (!stillValid(serverPlayer)) return;
			CabinRecord cabin = registry.find(cabinId).orElseThrow();
			if (cabin.upgrades().operationInProgress()) return;
			CabinStorageState.Transfer transfer = cabin.upgrades().storage().receive(source, limit, new java.util.ArrayList<>());
			if (transfer.moved().isEmpty()) return;
			registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(transfer.state()));
			source.shrink(transfer.moved().getCount());
			inventory.setChanged();
		}
		checkpoint();
		refresh();
	}

	private void withdraw(ItemStack selected, int limit, boolean toInventory) {
		CabinRegistry registry = CabinRegistry.get(serverPlayer.level().getServer());
		synchronized (registry) {
			if (!stillValid(serverPlayer)) return;
			CabinRecord cabin = registry.find(cabinId).orElseThrow();
			if (cabin.upgrades().operationInProgress()) return;
			int fits = toInventory ? inventorySpace(inventory, selected) : limit;
			var transfer = cabin.upgrades().storage().withdraw(selected, Math.min(limit, fits));
			if (transfer.moved().isEmpty()) return;
			registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(transfer.state()));
			if (toInventory) inventory.add(transfer.moved());
			else setCarried(transfer.moved());
		}
		checkpoint();
		refresh();
	}

	static int inventorySpace(Inventory inventory, ItemStack selected) {
		int count = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack stack = inventory.getItem(i);
			if (stack.isEmpty()) count += selected.getMaxStackSize();
			else if (ItemStack.isSameItemSameComponents(stack, selected)) count += stack.getMaxStackSize() - stack.getCount();
		}
		ItemStack offhand = inventory.getItem(Inventory.SLOT_OFFHAND);
		if (!offhand.isEmpty() && ItemStack.isSameItemSameComponents(offhand, selected))
			count += Math.max(0, offhand.getMaxStackSize() - offhand.getCount());
		return count;
	}
	@Override public ItemStack quickMoveStack(Player player, int slot) {
		if (serverPlayer == null || !stillValid(player) || slot < ENTRY_SLOTS || slot >= ENTRY_SLOTS + 41) return ItemStack.EMPTY;
		if (!slots.get(slot).mayPickup(player)) return ItemStack.EMPTY;
		ItemStack source = slots.get(slot).getItem();
		ItemStack original = source.copy();
		deposit(source, source.getCount());
		return source.getCount() == original.getCount() ? ItemStack.EMPTY : original;
	}
	@Override public void broadcastChanges() {
		if (serverPlayer != null) { checkpoint(); refresh(); }
		super.broadcastChanges();
	}
	private void checkpoint() {
		if (serverPlayer == null) return;
		var registry = CabinRegistry.get(serverPlayer.level().getServer());
		synchronized (registry) {
			var cabin = registry.find(cabinId).orElse(null);
			if (cabin == null) return;
			var items = new java.util.ArrayList<ItemStack>();
			for (int i = 0; i < inventory.getContainerSize(); i++) items.add(inventory.getItem(i).copy());
			var previous = cabin.upgrades().storage().sessions().stream()
				.filter(s -> s.player().equals(serverPlayer.getUUID())).findFirst().orElse(null);
			if (previous != null && ItemStack.matches(previous.cursor(), getCarried())
				&& sameItems(previous.inventory(), items)) return;
			registry.updateUpgradeState(cabinId, cabin.upgrades().withStorage(cabin.upgrades().storage().withSession(
				CabinStorage.receipt(serverPlayer, getCarried()))));
			CabinRegistry.flush(serverPlayer.level().getServer());
		}
	}
	private static boolean sameItems(List<ItemStack> first, List<ItemStack> second) {
		if (first.size() != second.size()) return false;
		for (int i = 0; i < first.size(); i++) if (!ItemStack.matches(first.get(i), second.get(i))) return false;
		return true;
	}
	@Override public void removed(Player player) {
		if (serverPlayer == null) return;
		checkpoint();
		setCarried(ItemStack.EMPTY);
		CabinStorage.recover(serverPlayer);
	}

	private void refresh() {
		CabinRecord cabin = CabinRegistry.get(serverPlayer.level().getServer()).find(cabinId).orElse(null);
		boolean allowed = CabinStorage.mayUse(cabin, serverPlayer.getUUID());
		data.set(3 + ENTRY_SLOTS * 2, allowed && cabin.owner().equals(serverPlayer.getUUID())
			&& CabinMailbox.installed(serverPlayer.level().getServer(), cabin) ? 1 : 0);
		refreshLiquids(allowed ? cabin.upgrades().storage() : null, allowed && cabin.owner().equals(serverPlayer.getUUID()));
		List<ItemStack> stacks = allowed ? cabin.upgrades().storage().stacks() : List.of();
		int capacity = allowed ? cabin.upgrades().storage().capacity() : 0;
		var policy = allowed ? cabin.upgrades().storage().automation().policy() : ProductionPolicy.EMPTY;
		if (displayedStacks != null && displayedPolicy.locks().equals(policy.locks()) && displayedCapacity == capacity && sameItems(displayedStacks, stacks)) return;
		displayedPolicy=policy;
		displayedStacks = stacks;
		displayedCapacity = capacity;
		List<ItemStack> entries = allowed ? cabin.upgrades().storage().entries() : List.of();
		var current = new java.util.HashMap<CabinStorageState.Identity, ItemStack>();
		for (ItemStack entry : entries) {
			var identity = new CabinStorageState.Identity(entry);
			current.put(identity, entry);
			if (!identitySlots.containsKey(identity)) {
				if (identities.size() == ENTRY_SLOTS) { exhausted = true; break; }
				identitySlots.put(identity, identities.size());
				identities.add(entry.copyWithCount(1));
			}
		}
		var recent = allowed ? cabin.upgrades().storage().automation().profile(serverPlayer.getUUID()).removed() : List.<ItemStack>of();
		for (int i = 0; i < identities.size(); i++) {
			ItemStack entry = current.getOrDefault(new CabinStorageState.Identity(identities.get(i)), ItemStack.EMPTY);
			display.setItem(i, entry.isEmpty() ? ItemStack.EMPTY : entry.copyWithCount(1));
			int lock = policy.locks().getOrDefault(ProductionPolicy.id(entry),0);
			if (lock==0 && ProductionPolicy.special(entry)) lock=3;
			boolean removed = !entry.isEmpty() && recent.stream().anyMatch(s -> ItemStack.isSameItemSameComponents(s,entry));
			data.set(4 + ENTRY_SLOTS * 2 + i,lock*2+(removed ? 1 : 0));
			data.set(3 + i * 2, entry.getCount() & 0xffff);
			data.set(4 + i * 2, entry.getCount() >>> 16);
		}
		data.set(0, identities.size());
		data.set(1, CabinStorage.mayUse(cabin, serverPlayer.getUUID()) ? cabin.upgrades().storage().used() : 0);
		data.set(2, CabinStorage.mayUse(cabin, serverPlayer.getUUID()) ? cabin.upgrades().storage().capacity() : 0);
	}
	private final class EntrySlot extends Slot {
		EntrySlot(int index) { super(display, index, -1000, -1000); }
		@Override public boolean mayPlace(ItemStack stack) { return false; }
		@Override public boolean mayPickup(Player player) { return false; }
		@Override public boolean isActive() { return false; }
		@Override public boolean isFake() { return true; }
	}
}
