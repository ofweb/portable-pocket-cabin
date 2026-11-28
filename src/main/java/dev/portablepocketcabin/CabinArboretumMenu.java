package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.*;

/**
 * The planting board's screen (B-0023). At the top, a slot takes saplings: fifteen of one kind teach the grove that
 * tree. Below, the taught trees are listed, and choosing one plants it or stops planting it. Guests may look but not
 * change anything. Saplings left in the slot go back to the player when the screen closes.
 */
final class CabinArboretumMenu extends AbstractContainerMenu {
	static final MenuType<CabinArboretumMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
		PortablePocketCabin.id("planting_board"), new ExtendedMenuType<>(CabinArboretumMenu::new, UUIDUtil.STREAM_CODEC));
	static final int TEACH = 0, PLANT_PAGE = 1, TEACH_PAGE = 2, CHOICE_BASE = 100;
	static final int SAPLING_SLOT = 1, INVENTORY_START = 2;
	static final int SAPLING_X = 8, SAPLING_Y = 50, INVENTORY_X = 8, INVENTORY_Y = 140;
	private final UUID cabinId;
	private final ServerPlayer serverPlayer;
	private final SimpleContainer display = new SimpleContainer(1);
	private final SimpleContainer offering = new SimpleContainer(1) {
		@Override public void setChanged() {
			super.setChanged();
			// What the slot holds changes what the board says and whether Teach is ready.
			if (serverPlayer != null) { status = ""; sync(); }
		}
	};
	private final SimpleContainerData data = new SimpleContainerData(5);
	private String status = "";

	CabinArboretumMenu(int id, Inventory inventory, UUID cabinId) {
		super(TYPE, id);
		this.cabinId = cabinId;
		serverPlayer = inventory.player instanceof ServerPlayer player ? player : null;
		addSlot(new Slot(display, 0, -1000, -1000) {
			@Override public boolean mayPickup(Player player) { return false; }
			@Override public boolean mayPlace(ItemStack stack) { return false; }
		});
		addSlot(new Slot(offering, 0, SAPLING_X, SAPLING_Y) {
			@Override public boolean mayPlace(ItemStack stack) { return CabinArboretumPlanting.types().contains(stack.getItem()); }
			// The slot belongs to the Teach page; on the Plant page it is hidden and takes nothing.
			@Override public boolean isActive() { return teaching(); }
		});
		addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
		addDataSlots(data);
		if (serverPlayer != null) {
			// A grove that knows no trees yet opens on the Teach page.
			var cabin = cabin();
			data.set(4, cabin == null || cabin.upgrades().arboretum().taught().isEmpty() ? 1 : 0);
			sync();
		}
	}

	static void register() { }

	static InteractionResult open(ServerPlayer player, BlockPos board) {
		var cabin = CabinArboretum.cabinAt(player.level().getServer(), board).orElse(null);
		if (cabin == null || !CabinArboretum.relative(cabin, board).equals(CabinArboretum.BOARD)) return InteractionResult.FAIL;
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer actor) { return cabin.uuid(); }
			public Component getDisplayName() { return Component.literal("Planting Board"); }
			public AbstractContainerMenu createMenu(int id, Inventory inventory, Player actor) { return new CabinArboretumMenu(id, inventory, cabin.uuid()); }
		}).isPresent() ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
	}

	private CabinRecord cabin() { return CabinRegistry.get(serverPlayer.level().getServer()).find(cabinId).orElse(null); }

	/** Grove size, 0 when gone. */
	int level() { return data.get(0); }
	int limit() { return CabinArboretumState.limit(level()); }
	int selectedCount() { return data.get(1); }
	boolean household() { return data.get(2) != 0; }
	boolean teachable() { return data.get(3) != 0; }
	/** Whether the Teach page is showing, rather than the Plant page. */
	boolean teaching() { return data.get(4) != 0; }
	String status() { return display.getItem(0).getHoverName().getString(); }

	private boolean mayChange(CabinRecord cabin) {
		return cabin != null && cabin.isHousehold(serverPlayer.getUUID()) && cabin.upgrades().arboretum().level() > 0
			&& CabinArboretum.inGrove(serverPlayer, cabin)
			&& !CabinGreenhouseGrowth.hasGrovePending(serverPlayer.level().getServer(), cabinId);
	}

	static String name(Item item) { return item.getName(new ItemStack(item)).getString().replace(" Sapling", "").replace(" Cutting", ""); }

	/** The taught tree types, in the board's fixed order. */
	private static List<Item> taught(CabinArboretumState state) {
		return CabinArboretumPlanting.types().stream().filter(type -> state.taught().contains(CabinArboretumPlanting.id(type))).toList();
	}

	/** What the saplings in the slot would do. */
	private String offered(CabinArboretumState state) {
		var stack = offering.getItem(0);
		if (stack.isEmpty()) return "";
		var type = stack.getItem();
		if (state.taught().contains(CabinArboretumPlanting.id(type))) return "The grove already knows " + name(type) + ".";
		if (!CabinStation.ordinary(stack)) return "Named saplings cannot teach the grove.";
		if (stack.getCount() < CabinArboretumPlanting.TEACH_COST)
			return name(type) + ": " + stack.getCount() + " of " + CabinArboretumPlanting.TEACH_COST + " saplings.";
		return "Ready to teach " + name(type) + ".";
	}

	private void sync() {
		var cabin = cabin();
		var state = cabin == null ? CabinArboretumState.EMPTY : cabin.upgrades().arboretum();
		boolean household = cabin != null && cabin.isHousehold(serverPlayer.getUUID());
		var stack = offering.getItem(0);
		data.set(0, state.level());
		data.set(1, state.selected().size());
		data.set(2, household ? 1 : 0);
		data.set(3, household && !stack.isEmpty() && CabinStation.ordinary(stack) && stack.getCount() >= CabinArboretumPlanting.TEACH_COST
			&& !state.taught().contains(CabinArboretumPlanting.id(stack.getItem())) ? 1 : 0);
		boolean teaching = data.get(4) != 0;
		String text = !status.isEmpty() ? status : !household ? "Only owners and residents can change the grove."
			: teaching ? (!offered(state).isEmpty() ? offered(state) : "The grove knows " + state.taught().size() + " of "
				+ CabinArboretumPlanting.types().size() + " trees.")
			: state.taught().isEmpty() ? "No trees taught yet: open Teach."
			: "Click a tree to plant it or stop.";
		var label = new ItemStack(Items.PAPER);
		label.set(DataComponents.CUSTOM_NAME, Component.literal(text));
		display.setItem(0, label);
		var entries = new ArrayList<CabinStationPayload.Entry>();
		for (var type : taught(state)) {
			boolean selected = state.selected().contains(CabinArboretumPlanting.id(type));
			entries.add(new CabinStationPayload.Entry(name(type) + (selected ? ": planting" : ""), new ItemStack(type), true, selected));
		}
		CabinStationPayload.send(serverPlayer, containerId, entries);
	}

	@Override
	public boolean clickMenuButton(Player actor, int button) {
		if (actor != serverPlayer) return false;
		if (button == PLANT_PAGE || button == TEACH_PAGE) {
			data.set(4, button == TEACH_PAGE ? 1 : 0); status = "";
			sync(); broadcastChanges(); return true;
		}
		var cabin = cabin();
		if (!mayChange(cabin)) {
			status = cabin != null && cabin.isHousehold(serverPlayer.getUUID()) ? "The grove cannot change right now."
				: "Only owners and residents can change the grove.";
			sync(); broadcastChanges(); return true;
		}
		var taught = taught(cabin.upgrades().arboretum());
		if (button == TEACH) status = teach();
		else if (button >= CHOICE_BASE && button - CHOICE_BASE < taught.size()) status = choose(cabin, taught.get(button - CHOICE_BASE));
		else return false;
		sync(); broadcastChanges(); return true;
	}

	/** Choosing a taught type plants it, or stops planting it. */
	private String choose(CabinRecord cabin, Item type) {
		var state = cabin.upgrades().arboretum();
		var id = CabinArboretumPlanting.id(type);
		var selected = new ArrayList<>(state.selected());
		if (selected.remove(id)) {
			update(cabin, state.select(selected));
			return name(type) + " is no longer planted. Grown trees stay.";
		}
		if (selected.size() >= CabinArboretumState.limit(state.level()))
			return "This grove plants " + CabinArboretumState.limit(state.level()) + " tree" + (state.level() == 1 ? "" : "s") + " at most. Stop one first.";
		selected.add(id);
		update(cabin, state.select(selected));
		return name(type) + " is now planted.";
	}

	private void update(CabinRecord cabin, CabinArboretumState state) {
		var server = serverPlayer.level().getServer();
		var registry = CabinRegistry.get(server);
		registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withArboretum(state));
		CabinRegistry.flush(server);
		CabinArboretumPlanting.applySelection(CabinArboretum.level(server), registry.find(cabin.uuid()).orElseThrow());
	}

	/** Consumes fifteen saplings from the slot and teaches the grove their tree for good. */
	private String teach() {
		var server = serverPlayer.level().getServer();
		var registry = CabinRegistry.get(server);
		synchronized (registry) {
			var cabin = registry.find(cabinId).orElse(null);
			if (!mayChange(cabin)) return "The grove cannot change right now.";
			var state = cabin.upgrades().arboretum();
			var stack = offering.getItem(0);
			if (stack.isEmpty()) return "Place " + CabinArboretumPlanting.TEACH_COST + " saplings of one tree in the slot first.";
			var type = stack.getItem();
			var id = CabinArboretumPlanting.id(type);
			if (state.taught().contains(id)) return "The grove already knows " + name(type) + ".";
			if (!CabinStation.ordinary(stack) || stack.getCount() < CabinArboretumPlanting.TEACH_COST) return offered(state);
			// The saplings go first, so a failure can never teach the tree and keep them as well.
			offering.removeItemNoUpdate(0);
			var rest = stack.copyWithCount(stack.getCount() - CabinArboretumPlanting.TEACH_COST);
			registry.updateUpgradeState(cabinId, cabin.upgrades().withArboretum(state.teach(id)));
			CabinRegistry.flush(server);
			offering.setItem(0, rest);
			return "Learned " + name(type) + ". Plant it on the Plant page.";
		}
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		var slot = slots.get(index);
		if (!slot.hasItem() || index == 0) return ItemStack.EMPTY;
		var stack = slot.getItem();
		var original = stack.copy();
		if (index == SAPLING_SLOT) {
			if (!moveItemStackTo(stack, INVENTORY_START, slots.size(), true)) return ItemStack.EMPTY;
		} else if (!teaching() || !slots.get(SAPLING_SLOT).mayPlace(stack) || !moveItemStackTo(stack, SAPLING_SLOT, SAPLING_SLOT + 1, false)) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY); else slot.setChanged();
		return original;
	}

	@Override
	public void removed(Player player) {
		super.removed(player);
		if (serverPlayer != null) clearContainer(player, offering);
	}

	@Override
	public boolean stillValid(Player player) {
		if (serverPlayer == null) return true;
		var cabin = cabin();
		return cabin != null && cabin.upgrades().arboretum().level() > 0 && CabinArboretum.inGrove(serverPlayer, cabin)
			&& serverPlayer.blockPosition().closerThan(CabinArboretum.world(cabin, CabinArboretum.BOARD), 8);
	}
}
