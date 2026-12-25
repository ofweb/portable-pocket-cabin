package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;

import java.util.Set;
import java.util.UUID;

/** Real dimensions, protected doors, two independent households and a visit after a server restart. */
final class CabinLoungeStartupCheck {
	private static final UUID FIRST = UUID.fromString("00000000-0000-0000-0000-000000000091");
	private static final UUID SECOND = UUID.fromString("00000000-0000-0000-0000-000000000092");

	private CabinLoungeStartupCheck() { }

	static void onServerStarted(MinecraftServer server) {
		var mode = System.getProperty("portable-pocket-cabin.lounge-test", "");
		if (mode.isEmpty()) return;
		server.schedule(new TickTask(server.getTickCount() + 10, () -> {
			try {
				if ("seed".equals(mode)) seed(server);
				else verify(server);
			} catch (Exception exception) {
				PortablePocketCabin.LOGGER.error("Lounge integration check failed", exception);
			} finally {
				server.halt(false);
			}
		}));
	}

	private static void check(boolean value, String message) {
		if (!value) throw new IllegalStateException(message);
	}

	private static CabinRecord install(MinecraftServer server, UUID owner, int x) {
		var registry = CabinRegistry.get(server);
		var cabin = registry.create(owner);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		var exterior = new CabinExterior(Level.OVERWORLD, new BlockPos(x, 200, 0), Direction.NORTH);
		registry.beginDeployment(cabin.uuid(), owner, exterior);
		ExteriorCabin.place(server.overworld(), exterior);
		server.overworld().setBlockAndUpdate(ExteriorCabin.outsideDestination(exterior).below(), Blocks.STONE.defaultBlockState());
		PocketDimension.ensureCabinInterior(pocket, cabin.cellIndex(), cabin.palette(), 5);
		registry.markInteriorGenerated(cabin.uuid());
		registry.finishDeployment(cabin.uuid());
		cabin = registry.expandGeneralSpace(cabin.uuid(), owner, 3, 5, 21);
		var target = CabinUpgradeState.Target.lounge();
		var attunement = CabinUpgradeCatalog.resolveAttunement(registry, pocket, CabinUpgradeDefinitions.current());
		var requirements = CabinUpgradeCatalog.offer(cabin, target, attunement, CabinUpgradeDefinitions.current()).orElseThrow().requirements();
		var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
		cabin = registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)));
		var result = CabinUpgradeService.install(registry, cabin.uuid(), owner, target, cabin.upgrades().fundRevision(),
			attunement, CabinUpgradeDefinitions.current(), new CabinUpgradeEffect(server, pocket), () -> CabinRegistry.flush(server));
		check(result.success(), result.message());
		return registry.find(cabin.uuid()).orElseThrow();
	}

	private static void seed(MinecraftServer server) {
		var first = install(server, FIRST, 0);
		var second = install(server, SECOND, 60);
		var registry = CabinRegistry.get(server);
		var template = new java.util.ArrayList<>(java.util.Collections.nCopies(41, ItemStack.EMPTY));
		template.set(8, new ItemStack(Items.AMETHYST_SHARD, 4));
		var config = new CabinAutomationState(java.util.List.of("loadout_book"), java.util.List.of(
			new CabinAutomationState.Profile(FIRST, true, template, java.util.List.of())), java.util.List.of(), java.util.Map.of(), 0);
		registry.updateUpgradeState(first.uuid(), first.upgrades().withStorage(CabinStorageState.EMPTY.reveal().upgrade(1).withAutomation(config)));
		var data = CabinLoungeData.get(server);
		check(data.invite(first.uuid(), second.uuid(), 0) && data.accept(first.uuid(), "First", second.uuid(), "Second", 1) == 0,
			"Both owners accepted the lounge");
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		CabinLoungeRoom.ensure(pocket, 0, data.hall(0));
		pocket.setBlockAndUpdate(CabinLoungeRoom.center(0).above(), Blocks.DIAMOND_BLOCK.defaultBlockState());
		sendMail(server, first);
		server.saveEverything(false, true, false);
		PortablePocketCabin.LOGGER.info("LOUNGE_INSTALLATION_TEST_PASSED");
	}

	/** The second owner is a guest in the first cabin. Their gift must survive a real server restart. */
	private static void sendMail(MinecraftServer server, CabinRecord recipient) {
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(SECOND, "Second"), false);
		var sender = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, sender, cookie);
		try {
			var box = CabinLoungeRoom.mailbox(0, 0);
			sender.teleportTo(level, box.getX() + .5, box.getY() - 1, box.getZ() + 2.5, Set.of(), 0, 0, false);
			var address = new CabinMailbox.Address(recipient.uuid(), level, box, CabinMailbox.Access.LOUNGE);
			check(address.resolve(sender, true) == null, "Another owner must not inspect this inbox");
			var inventory = sender.getInventory();
			inventory.setItem(9, new ItemStack(Items.AMETHYST_SHARD, 6));
			var delivery = new CabinMailbox(41, inventory, false, address);
			delivery.clicked(9, 0, ContainerInput.PICKUP, sender);
			check(inventory.getItem(9).getCount() == 6, "Preview must not spend any items");
			delivery.clicked(6, 0, ContainerInput.PICKUP, sender);
			delivery.clicked(6, 0, ContainerInput.PICKUP, sender);
			var storage = CabinRegistry.get(server).find(recipient.uuid()).orElseThrow().upgrades().storage();
			check(inventory.getItem(9).isEmpty() && storage.mail().contents().size() == 1
				&& storage.mail().contents().getFirst().getCount() == 6 && storage.sessions().isEmpty(),
				"A guest delivery must settle exactly once");
		} finally {
			server.getPlayerList().remove(sender);
			channel.close();
		}
	}

	private static void verify(MinecraftServer server) {
		var level = server.getLevel(PocketDimension.LEVEL_KEY);
		var registry = CabinRegistry.get(server);
		var first = registry.findByOwner(FIRST).orElseThrow();
		var second = registry.findByOwner(SECOND).orElseThrow();
		var data = CabinLoungeData.get(server);
		check(data.address(first.uuid()) == 0 && data.address(second.uuid()) == 0, "Membership persisted");
		var door = CabinLoungeRoom.door(0, 0);
		check(level.getBlockState(door).is(Blocks.IRON_DOOR) && CabinProtection.isProtected(level, door)
			&& level.getBlockEntity(door.above(2)) instanceof SignBlockEntity sign && sign.isWaxed(), "Protected, labelled door persisted");
		check(CabinLounge.mailbox(level, CabinLoungeRoom.mailbox(0, 0)).orElseThrow().uuid().equals(first.uuid())
			&& CabinLounge.mailbox(level, CabinLoungeRoom.mailbox(0, 1)).isEmpty(), "Only a cabin with storage has mail access");
		var cookie = net.minecraft.server.network.CommonListenerCookie.createInitial(new com.mojang.authlib.GameProfile(FIRST, "First"), false);
		var player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
		var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
		var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
		server.getPlayerList().placeNewPlayer(connection, player, cookie);
		try {
			var entry = CabinLoungeRoom.wingDoor(first);
			player.teleportTo(level, entry.getX() - .5, entry.getY(), entry.getZ() + .5, Set.of(), 0, 0, false);
			check(CabinReconciliation.isOccupant(player, first), "Owner registered in source cabin");
			check(CabinReconciliation.hasValidProjection(server, first), "Source exterior present after restart");
			check(SafeDestinationResolver.resolveForCabin(player, first).isPresent(), "Source has a safe exit");
			check(CabinLounge.use(player, entry) == InteractionResult.SUCCESS_SERVER && CabinLoungeRoom.address(player.blockPosition()) == 0,
				"Owner can enter the lounge");
			var address = new CabinMailbox.Address(first.uuid(), level, CabinLoungeRoom.mailbox(0, 0), CabinMailbox.Access.LOUNGE);
			var inbox = new CabinMailbox(42, player.getInventory(), true, address);
			check(inbox.getSlot(0).getItem().is(Items.AMETHYST_SHARD) && inbox.getSlot(0).getItem().getCount() == 6,
				"Owner can inspect the delivery after restart");
			inbox.clicked(0, 0, ContainerInput.PICKUP, player);
			inbox.clicked(0, 0, ContainerInput.PICKUP, player);
			var storage = registry.find(first.uuid()).orElseThrow().upgrades().storage();
			check(storage.mail().contents().isEmpty() && storage.stacks().isEmpty() && storage.sessions().isEmpty()
				&& player.getInventory().countItem(Items.AMETHYST_SHARD) == 6, "Collection never duplicates or auto-deposits mail");
			check(CabinLounge.use(player, door) == InteractionResult.SUCCESS_SERVER, "Owner returns through the lounge");
			var refreshed = registry.find(first.uuid()).orElseThrow().upgrades().storage();
			check(player.getInventory().getItem(8).is(Items.AMETHYST_SHARD) && player.getInventory().getItem(8).getCount() == 4
				&& refreshed.stacks().size() == 1 && refreshed.stacks().getFirst().getCount() == 2
				&& refreshed.automation().profile(FIRST).removed().getFirst().getCount() == 2 && refreshed.sessions().isEmpty(),
				"Saved loadout applies once through the lounge after restart");
			check(CabinLounge.use(player, entry) == InteractionResult.SUCCESS_SERVER, "Return to the shared lounge");
			var build = CabinLoungeRoom.center(0).above();
			check(!CabinProtection.isProtected(level, build) && CabinCorridors.mayChange(level, FIRST, build)
				&& CabinCorridors.mayChange(level, SECOND, build), "Shared building space remains editable");
			registry.beginPacking(second.uuid(), SECOND);
			check(!CabinLounge.canDisconnect(server, first), "Simultaneous packing cannot remove the last safe exit");
			check(CabinLounge.use(player, CabinLoungeRoom.door(0, 1)) == InteractionResult.FAIL, "Cannot enter a packing cabin");
			registry.abortPacking(second.uuid());
			check(CabinLounge.use(player, CabinLoungeRoom.door(0, 1)) == InteractionResult.SUCCESS_SERVER
				&& CabinReconciliation.isOccupant(player, second) && !CabinCorridors.mayChange(level, FIRST, player.blockPosition()),
				"Visitor enters as a guest with no household permissions");
			check(CabinLounge.use(player, CabinLoungeRoom.wingDoor(second)) == InteractionResult.SUCCESS_SERVER,
				"A guest can return to the lounge through the cabin they visited");
			check(CabinLounge.recover(player) && CabinLoungeRoom.address(player.blockPosition()) == 0,
				"A returning guest stays when the source cabin is still connected and there is a safe exit");
			data.leave(second.uuid());
			CabinLoungeRoom.ensure(level, 0, data.hall(0));
			check(level.getBlockState(build).is(Blocks.DIAMOND_BLOCK) && level.getBlockState(door).is(Blocks.IRON_DOOR)
				&& !level.getBlockState(CabinLoungeRoom.door(0, 1)).is(Blocks.IRON_DOOR), "Leaving seals only one door and preserves builds");
			check(CabinLounge.recover(player) && player.level() == server.overworld()
				&& CabinOccupancyData.get(server).find(player.getUUID()).isEmpty(),
				"A guest whose source cabin left while offline returns outside with no stale occupancy");
		} finally {
			server.getPlayerList().remove(player);
			channel.close();
		}
		PortablePocketCabin.LOGGER.info("LOUNGE_RECOVERY_TEST_PASSED");
	}
}
