package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;


/** The stall handles special orders. The villager keeps a normal trading screen for direct sales. */
final class BookOrderMenu extends AbstractContainerMenu {
	static final MenuType<BookOrderMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
		PortablePocketCabin.id("bookstall"), new ExtendedMenuType<>(BookOrderMenu::new, BlockPos.STREAM_CODEC));
	static final int COLLECT = 0, BUY = 1;
	private final BlockPos stall;
	private final Level level;
	private final ServerPlayer player;
	private final Villager vendor;
	private final SimpleContainerData data = new SimpleContainerData(6);
	private int ticks;

	BookOrderMenu(int id, Inventory inventory, BlockPos stall) {
		super(TYPE, id);
		this.stall = stall.immutable();
		level = inventory.player.level();
		player = inventory.player instanceof ServerPlayer server ? server : null;
		vendor = player == null ? null : level.getEntitiesOfClass(Villager.class, new AABB(stall).inflate(8),
			v -> BookVendors.worksAt(v, stall)).stream().findFirst().orElse(null);
		addDataSlots(data);
		if (player != null) sync();
	}

	static void register() { BookOrders.register(); }
	static void open(ServerPlayer player, BlockPos stall) {
		player.openMenu(new ExtendedMenuProvider<BlockPos>() {
			public BlockPos getScreenOpeningData(ServerPlayer actor) { return stall; }
			public Component getDisplayName() { return Component.translatable("bookstall.portable_pocket_cabin.title"); }
			public AbstractContainerMenu createMenu(int id, Inventory inventory, Player actor) { return new BookOrderMenu(id, inventory, stall); }
		});
	}

	@Override public boolean stillValid(Player actor) {
		return actor.level() == level && actor.isAlive() && !actor.isSpectator() && level.getBlockState(stall).is(BookVendors.BOOKSTALL)
			&& actor.isWithinBlockInteractionRange(stall, 1) && (player == null || actor == player);
	}

	private int currentTier() {
		if (vendor == null || !vendor.isAlive() || vendor.level() != level || vendor.isBaby() || vendor.isSleeping()
			|| !stall.closerToCenterThan(vendor.position(), 8) || !BookVendors.worksAt(vendor, stall)) return 0;
		return vendor.getVillagerData().level();
	}

	private void sync() {
		int tier = currentTier();
		data.set(0, tier);
		data.set(1, BookOrders.emeralds(player));
		var orders = BookOrders.pending(player);
		data.set(2, orders.size());
		data.set(3, orders.isEmpty() ? -1 : orders.getFirst().book().ordinal());
		data.set(4, orders.isEmpty() ? 0 : (int) Math.ceilDiv(Math.max(0, orders.getFirst().readyAt() - BookOrders.now(player)), 20));
		data.set(5, tier > 0 && orders.stream().anyMatch(order -> order.vendor().equals(vendor.getUUID())) ? 1 : 0);
	}

	@Override public void broadcastChanges() {
		if (player != null && ++ticks % 20 == 0) sync();
		super.broadcastChanges();
	}

	int tier() { return data.get(0); }
	boolean master() { return tier() == 5; }
	int emeralds() { return data.get(1); }
	int pending() { return data.get(2); }
	BookVendors.Book next() { return BookVendors.CATALOGUE.get(data.get(3)); }
	int seconds() { return data.get(4); }
	boolean busy() { return data.get(5) != 0; }

	@Override public boolean clickMenuButton(Player actor, int button) {
		if (player == null || !stillValid(actor)) return false;
		boolean changed;
		if (button == COLLECT) {
			changed = BookOrders.collect(player, BookOrders.now(player));
			if (!changed && pending() > 0 && seconds() == 0)
				player.sendSystemMessage(Component.translatable("bookstall.portable_pocket_cabin.full"));
		} else {
			int index = button - BUY;
			if (index < 0 || index >= BookVendors.CATALOGUE.size() || tier() < 4 || tier() != currentTier()) return false;
			changed = BookOrders.place(player, vendor.getUUID(), BookVendors.CATALOGUE.get(index), master());
		}
		// This screen has no inventory slots of its own. Refresh the visible hotbar as well.
		if (changed) player.inventoryMenu.broadcastChanges();
		sync();
		broadcastChanges();
		return changed;
	}

	@Override public ItemStack quickMoveStack(Player player, int index) { return ItemStack.EMPTY; }
}
