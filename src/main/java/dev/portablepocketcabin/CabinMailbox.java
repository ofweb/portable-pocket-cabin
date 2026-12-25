package dev.portablepocketcabin;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.UUID;

/** The exterior is send-only. Only owners get the inbox screen at storage or in the lounge. */
final class CabinMailbox extends ChestMenu {
	static final MenuType<ChestMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
		PortablePocketCabin.id("mailbox"), new ExtendedMenuType<>(
			(id, inventory, inbox) -> new CabinMailbox(id, inventory, inbox, null), ByteBufCodecs.BOOL));

	enum Access { EXTERIOR, LOUNGE, STORAGE }
	record Address(UUID cabinId, ServerLevel level, BlockPos pos, Access access) {
		CabinRecord resolve(ServerPlayer player, boolean inbox) {
			if (player.isSpectator() || player.level() != level || !player.isWithinBlockInteractionRange(pos, 1)) return null;
			var server = level.getServer();
			var cabin = CabinRegistry.get(server).find(cabinId).orElse(null);
			if (!installed(server, cabin) || cabin.upgrades().operationInProgress()
				|| inbox && !cabin.owner().equals(player.getUUID())) return null;
			boolean valid = switch (access) {
				case STORAGE -> inbox && level.dimension().equals(PocketDimension.LEVEL_KEY)
					&& pos.equals(CabinStorage.control(cabin)) && level.getBlockState(pos).is(Blocks.CHISELED_BOOKSHELF)
					&& PocketDimension.isWithinUsable(cabin.cellIndex(), cabin.progression().generalSize(), player.blockPosition());
				case EXTERIOR -> !inbox && level.getBlockState(pos).is(Blocks.COPPER_BLOCK.waxed().unaffected())
					&& cabin.exterior().filter(e -> level.dimension().equals(e.dimension()) && pos.equals(exterior(e))).isPresent();
				case LOUNGE -> CabinLounge.mailbox(level, pos).filter(found -> cabinId.equals(found.uuid())).isPresent();
			};
			return valid ? cabin : null;
		}
	}

	static boolean installed(MinecraftServer server, CabinRecord cabin) {
		return cabin != null && cabin.lifecycle() == CabinLifecycle.DEPLOYED && cabin.upgrades().storage().level() > 0
			&& CabinLounge.installed(server, cabin.uuid());
	}

	static BlockPos exterior(CabinExterior exterior) { return ExteriorCabin.local(exterior, -1, 0, 1); }

	static void register() {
		// Replace one protected front post, inside the existing footprint. Never load a remote cabin.
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) return;
			for (var cabin : CabinRegistry.get(server).cabins()) {
				if (!installed(server, cabin) || cabin.exterior().isEmpty()) continue;
				var site = cabin.exterior().get();
				var level = server.getLevel(site.dimension());
				var pos = exterior(site);
				if (level != null && level.hasChunkAt(pos) && level.getBlockState(pos).is(cabin.palette().walls().structuralWoodBlock()))
					level.setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
			}
		});
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (!(world instanceof ServerLevel level) || !(player instanceof ServerPlayer sender)
				|| !world.getBlockState(hit.getBlockPos()).is(Blocks.COPPER_BLOCK.waxed().unaffected())) return InteractionResult.PASS;
			var pos = hit.getBlockPos().immutable();
			var lounge = CabinLounge.mailbox(level, pos);
			if (lounge.isPresent()) {
				var cabin = lounge.get();
				return open(sender, new Address(cabin.uuid(), level, pos, Access.LOUNGE),
					cabin.owner().equals(sender.getUUID()) && !player.isShiftKeyDown());
			}
			for (var cabin : CabinRegistry.get(level.getServer()).cabins()) {
				if (cabin.exterior().filter(e -> level.dimension().equals(e.dimension()) && pos.equals(exterior(e))).isPresent())
					return open(sender, new Address(cabin.uuid(), level, pos, Access.EXTERIOR), false);
			}
			return InteractionResult.PASS;
		});
	}

	static boolean openStorage(ServerPlayer owner, UUID cabinId) {
		var cabin = CabinRegistry.get(owner.level().getServer()).find(cabinId).orElse(null);
		return cabin != null && open(owner, new Address(cabinId, owner.level(), CabinStorage.control(cabin), Access.STORAGE),
			true) == InteractionResult.SUCCESS_SERVER;
	}

	static InteractionResult open(ServerPlayer player, Address address, boolean inbox) {
		if (address.resolve(player, inbox) == null) return InteractionResult.FAIL;
		return player.openMenu(new ExtendedMenuProvider<Boolean>() {
			public Boolean getScreenOpeningData(ServerPlayer player) { return inbox; }
			public Component getDisplayName() {
				return Component.literal(inbox ? "Inbox - click to collect" : "Send mail - select a stack");
			}
			public ChestMenu createMenu(int id, Inventory inventory, Player user) {
				return new CabinMailbox(id, inventory, inbox, address);
			}
		}).isPresent() ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
	}

	private final Address address;
	private final boolean inbox;
	private final Inventory inventory;
	private int source = -1;
	private ItemStack preview = ItemStack.EMPTY;
	private static final int CONFIRM = 6;

	CabinMailbox(int id, Inventory inventory, boolean inbox, Address address) {
		super(TYPE, id, inventory, new SimpleContainer(inbox ? CabinMail.SLOTS : 9), inbox ? 3 : 1);
		this.inventory = inventory;
		this.inbox = inbox;
		this.address = address;
		if (address != null) {
			if (inbox) refresh();
			else status(Items.PAPER, "Click your stack or right-click for one. Select the green dye to send.");
		}
	}

	private void status(Item item, String message) {
		ItemStack icon = new ItemStack(item);
		icon.set(DataComponents.CUSTOM_NAME, Component.literal(message));
		getContainer().setItem(CONFIRM, icon);
	}

	private void refresh() {
		var cabin = address.resolve((ServerPlayer)inventory.player, true);
		var box = getContainer();
		box.clearContent();
		if (cabin == null) return;
		var items = cabin.upgrades().storage().mail().contents();
		for (int i = 0; i < items.size(); i++) box.setItem(i, items.get(i));
	}

	@Override public boolean stillValid(Player player) {
		return address == null || player == inventory.player && address.resolve((ServerPlayer)player, inbox) != null;
	}

	// No cursor transfers, drag, hotbar swaps or clone actions. The client never predicts a transfer.
	@Override public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

	@Override public void clicked(int slot, int button, ContainerInput input, Player user) {
		if (address == null || !(user instanceof ServerPlayer player) || !stillValid(player)
			|| (input != ContainerInput.PICKUP && input != ContainerInput.QUICK_MOVE)
			|| (button != 0 && button != 1) || slot < 0 || slot >= slots.size()) return;
		if (inbox) {
			if (slot >= CabinMail.SLOTS || getSlot(slot).getItem().isEmpty()) return;
			var stack = getSlot(slot).getItem();
			if (!commit(player, slot, button == 1 ? stack.copyWithCount(1) : stack.copy())) {
				player.sendSystemMessage(Component.literal("Cannot collect mail. Check your inventory space."));
			}
			refresh();
		} else if (slot >= 9) {
			var selected = getSlot(slot);
			if (selected.getItem().isEmpty() || !selected.mayPickup(player)) return;
			source = selected.getContainerSlot();
			preview = selected.getItem().copyWithCount(button == 1 ? 1 : selected.getItem().getCount());
			getContainer().setItem(2, preview.copy());
			status(Items.DYE.lime(), "Send selected items to the cabin owner");
		} else if (slot == CONFIRM && source >= 0) {
			boolean sent = commit(player, source, preview);
			source = -1;
			preview = ItemStack.EMPTY;
			getContainer().setItem(2, ItemStack.EMPTY);
			if (sent) status(Items.EMERALD, "Mail delivered");
			else status(Items.DYE.red(), "Delivery rejected. Check your item or try again later.");
		}
	}

	private boolean commit(ServerPlayer player, int slot, ItemStack selected) {
		var server = address.level().getServer();
		var registry = CabinRegistry.get(server);
		synchronized (registry) {
			var cabin = address.resolve(player, inbox);
			if (cabin == null || selected.isEmpty()) return false;
			var storage = cabin.upgrades().storage();
			// Never overwrite an earlier player's custody record while it still needs recovery.
			for (var other : registry.cabins()) {
				if (other.upgrades().storage().sessions().stream().anyMatch(s -> s.player().equals(player.getUUID()))
					|| other.upgrades().kitchen().pendingFor(player.getUUID()).isPresent()) return false;
			}
			var receipt = CabinStorage.receipt(player, ItemStack.EMPTY);
			var from = inbox ? storage.mail().contents() : receipt.inventory();
			if (slot >= from.size() || !ItemStack.isSameItemSameComponents(from.get(slot), selected)) return false;
			var result = storage.mail().transfer(receipt.inventory(), inbox, slot, selected.getCount()).orElse(null);
			if (result == null) return false;
			// Store the mailbox and post-transfer inventory together. CabinStorage.recover replays on join.
			var pending = new CabinStorageState.Session(receipt.player(), result.inventory(), ItemStack.EMPTY,
				receipt.operation(), receipt.delivery());
			var updated = storage.withMail(result.mail()).withSession(pending);
			registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withStorage(updated));
			CabinRegistry.flush(server);
			for (int i = 0; i < 36; i++) inventory.setItem(i, result.inventory().get(i));
			inventory.setChanged();
			if (!CabinPlayerSave.confirm(player)) {
				player.connection.disconnect(Component.literal("Mail transfer pending. Reconnect after inventory saves are available."));
				return false;
			}
			registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withStorage(updated.withoutSession(player.getUUID())));
			CabinRegistry.flush(server);
			return true;
		}
	}
}
