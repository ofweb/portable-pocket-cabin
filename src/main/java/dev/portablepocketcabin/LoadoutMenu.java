package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

final class LoadoutMenu extends AbstractContainerMenu {
	static final MenuType<LoadoutMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
		PortablePocketCabin.id("loadout"),new ExtendedMenuType<>(LoadoutMenu::new, UUIDUtil.STREAM_CODEC));
	static final int SIZE = 41, WIDTH = 224, HEIGHT = 222;
	static final int IGNORE = 0, RESET = 1, SAVE = 2, OFF = 3, REPAIR = 4;
	private final UUID cabin;
	private final Inventory inventory;
	private final SimpleContainer display = new SimpleContainer(SIZE * 2);
	private final SimpleContainerData data = new SimpleContainerData(4 + 2*SIZE);
	private List<ItemStack> original;
	private CabinAutomationState.Profile starting;

	static void register() {}
	static boolean open(ServerPlayer player, UUID id) {
		var record = CabinRegistry.get(player.level().getServer()).find(id).orElse(null);
		if (!CabinStorage.mayUse(record,player.getUUID()) || !CabinReconciliation.isOccupant(player,record)
			|| player.isSpectator() || !player.containerMenu.getCarried().isEmpty()) return false;
		if (!record.upgrades().storage().automation().loadoutBookInstalled()) {
			player.sendSystemMessage(Component.literal("The owner must install a Loadout Book in Cabin Upgrades > Books."));
			return false;
		}
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer user) { return id; }
			public Component getDisplayName() { return Component.literal("Entry loadout"); }
			public LoadoutMenu createMenu(int sync, Inventory inventory, Player user) { return new LoadoutMenu(sync,inventory,id); }
		}).isPresent();
	}

	LoadoutMenu(int sync, Inventory inventory, UUID cabin) {
		super(TYPE,sync);
		this.inventory = inventory;
		this.cabin = cabin;
		for (int n = 0; n < SIZE * 2; n++) {
			int i = n % SIZE;
			int x = i < 36 ? 31 + i % 9 * 18 : i == 40 ? 198 : 8;
			int y = (n < SIZE ? 18 : 113) + (i < 9 || i == 40 ? 58 : i < 36 ? (i / 9 - 1) * 18 : (39 - i) * 18);
			addSlot(new Slot(display,n,x,y) {
				@Override public boolean mayPickup(Player p) { return false; }
				@Override public boolean mayPlace(ItemStack stack) { return false; }
				private boolean nIgnored() { return index < SIZE && ignored(i); }
				@Override public boolean isFake() { return true; }
				@Override public net.minecraft.resources.Identifier getNoItemIcon() {
					return i < 36 || nIgnored() ? null : inventory.player.inventoryMenu.getSlot(i == 40 ? 45 : 44 - i).getNoItemIcon();
				}
			});
		}
		addDataSlots(data);
		if (inventory.player instanceof ServerPlayer player) {
			starting = record(player).upgrades().storage().automation().profile(player.getUUID());
			original = CabinStorage.receipt(player,ItemStack.EMPTY).inventory();
			reset();
		}
	}

	private void reset() {
		var deposits = starting.slots();
		for (int i = 0; i < SIZE; i++) {
			display.setItem(i,deposits.get(i).copy());
			display.setItem(i+SIZE,original.get(i).copy());
			data.set(3+i,starting.ignored().contains(i) ? 1 : 0);
			data.set(3+SIZE+i,starting.repairs().getOrDefault(i,0));
		}
		var state=record((ServerPlayer)inventory.player).upgrades().storage().automation();
		data.set(3+SIZE*2,state.unlocked().contains(GearPlans.REPAIR) && state.policy().gear().repair() ? 1 : 0);
		data.set(0,starting.enabled() ? 1 : 0);
		data.set(1,0);
		data.set(2,0);
	}
	boolean marking() { return data.get(2) == 1; }
	boolean repairs() { return data.get(3+SIZE*2)==1; }
	boolean repairing() { return data.get(2)==2; }
	int threshold(int i) { return data.get(3+SIZE+i); }
	boolean ignored(int i) { return data.get(3+i) != 0; }
	boolean enabled() { return data.get(0) == 1; }
	int selection() { return data.get(1) - 1; }
	private CabinRecord record(ServerPlayer p) { return CabinRegistry.get(p.level().getServer()).find(cabin).orElse(null); }
	@Override public boolean stillValid(Player user) {
		if (!(user instanceof ServerPlayer p)) return true;
		var c = record(p);
		return p == inventory.player && !p.isSpectator() && CabinStorage.mayUse(c,p.getUUID())
			&& c.upgrades().storage().automation().loadoutBookInstalled()
			&& CabinReconciliation.isOccupant(p,c) && CabinAutomation.ready(p.level().getServer(),c);
	}
	// Both grids are a draft. Inventory changes only once, when the player confirms.
	@Override public ItemStack quickMoveStack(Player user,int slot) { return ItemStack.EMPTY; }
	@Override public void clicked(int slot,int button,ContainerInput input,Player user) {
		if (!(user instanceof ServerPlayer) || !stillValid(user) || slot < 0 || slot >= SIZE*2
			|| input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE || button < 0 || button > 1) return;
		if (repairing()) {
			if (slot>=SIZE || ignored(slot) || !display.getItem(slot).isDamageableItem()
				|| !display.getItem(slot).has(net.minecraft.core.component.DataComponents.REPAIRABLE)) return;
			data.set(3+SIZE+slot,Math.floorMod(threshold(slot)+(button==1 ? -25 : 25),125));
			return;
		}
		if (slot >= SIZE) {
			int source = slot - SIZE;
			if (marking() || display.getItem(slot).isEmpty()) { data.set(1,0); return; }
			if (input == ContainerInput.QUICK_MOVE) place(user,source,source,false);
			else data.set(1,selection() == source ? 0 : source + 1);
			return;
		}
		var current = display.getItem(slot);
		if (marking() || selection() < 0 && button == 1 && current.isEmpty()) {
			if (!current.isEmpty()) {
				user.sendSystemMessage(Component.literal("Take back the deposit before ignoring this slot."));
				return;
			}
			data.set(3+slot,ignored(slot) ? 0 : 1);
			return;
		}
		if (ignored(slot)) return;
		if (selection() >= 0) {
			place(user,selection(),slot,button == 1);
			return;
		}
		if (current.isEmpty()) return;
		int n = button == 1 ? 1 : current.getCount();
		var items = new ArrayList<ItemStack>();
		for (int i = 0; i < SIZE; i++) items.add(display.getItem(SIZE+i));
		if (!CabinLoadouts.returnStack(items,current.copyWithCount(n))) {
			user.sendSystemMessage(Component.literal("Make room in your inventory first."));
			return;
		}
		for (int i = 0; i < 36; i++) display.setItem(SIZE+i,items.get(i));
		display.setItem(slot,current.copyWithCount(current.getCount()-n));
		if (display.getItem(slot).isEmpty()) data.set(3+SIZE+slot,0);
	}

	private void place(Player player,int source,int slot,boolean single) {
		var sample = display.getItem(SIZE+source);
		var current = display.getItem(slot);
		if (ignored(slot) || sample.isEmpty() || !current.isEmpty() && !ItemStack.isSameItemSameComponents(sample,current)) return;
		if (source >= 36 && source < 40 && !player.inventoryMenu.getSlot(44-source).mayPickup(player)) return;
		boolean armor = slot >= 36 && slot < 40;
		if (armor && !player.inventoryMenu.getSlot(44-slot).mayPlace(sample)) return;
		int count = Math.min(single ? 1 : sample.getCount(),(armor ? 1 : sample.getMaxStackSize())-current.getCount());
		if (count <= 0) return;
		display.setItem(slot,sample.copyWithCount(current.getCount()+count));
		display.setItem(SIZE+source,sample.copyWithCount(sample.getCount()-count));
		if (!single || sample.getCount() == count) data.set(1,0);
	}

	@Override public boolean clickMenuButton(Player user,int action) {
		if (!(user instanceof ServerPlayer p) || !stillValid(user)) return false;
		data.set(1,0);
		if (action == RESET) { reset(); return true; }
		if (action == REPAIR && repairs()) { data.set(2,repairing() ? 0 : 2); return true; }
		if (action == IGNORE) { data.set(2,marking() ? 0 : 1); return true; }
		if (action != SAVE && action != OFF) return false;
		var c = record(p);
		var storage = c.upgrades().storage();
		var state = storage.automation();
		var old = state.profile(p.getUUID());
		var slots = new ArrayList<ItemStack>();
		var items = new ArrayList<>(CabinStorage.receipt(p,ItemStack.EMPTY).inventory());
		var skipped = new HashSet<Integer>();
		var thresholds = new HashMap<Integer,Integer>();
		var previous = old.slots();
		var expected = starting.slots();
		for (int i = 0; i < SIZE; i++) {
			if (!ItemStack.matches(items.get(i),original.get(i)) || !ItemStack.matches(previous.get(i),expected.get(i))
				|| i >= 36 && i < 40 && !ItemStack.matches(items.get(i),display.getItem(SIZE+i))
					&& !p.inventoryMenu.getSlot(44-i).mayPickup(p)) {
				p.closeContainer();
				p.sendSystemMessage(Component.literal("Inventory changed. No edits saved. Reopen Loadout."));
				return false;
			}
			items.set(i,display.getItem(SIZE+i).copy());
			slots.add(display.getItem(i));
			if (ignored(i)) skipped.add(i);
			else if (state.unlocked().contains(GearPlans.REPAIR) && state.policy().gear().repair()
				&& threshold(i)>0 && display.getItem(i).isDamageableItem()) thresholds.put(i,threshold(i));
		}
		var profile = new CabinAutomationState.Profile(p.getUUID(),action == SAVE,slots,old.removed(),skipped,thresholds);
		if (!CabinLoadouts.commit(p,c,storage.withAutomation(state.save(profile)),items)) return false;
		p.closeContainer();
		p.sendSystemMessage(Component.literal(action == SAVE ? "Loadout saved and enabled." : "Loadout saved and paused."));
		return true;
	}
}
