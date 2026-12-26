package dev.portablepocketcabin;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.UuidArgument;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Set;
import java.util.UUID;

final class CabinCommands {
	private CabinCommands() {
	}

	static void register(
		CommandDispatcher<CommandSourceStack> dispatcher,
		CommandBuildContext registryAccess,
		Commands.CommandSelection environment
	) {
		dispatcher.register(Commands.literal("cabin")
			.then(Commands.literal("status").executes(context -> status(context.getSource())))
			.then(CabinLounge.commands())
			.then(HouseCats.commands())
			.then(CabinAutomation.commands())
			.then(Commands.literal("create")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> createForSource(context.getSource()))
				.then(Commands.argument("player", EntityArgument.player())
					.executes(context -> create(
						context.getSource(),
						EntityArgument.getPlayer(context, "player")
					))))
			.then(Commands.literal("list")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> list(context.getSource())))
			.then(Commands.literal("inspect")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.argument("uuid", UuidArgument.uuid())
					.executes(context -> inspect(
						context.getSource(),
						UuidArgument.getUuid(context, "uuid")
					))))
			.then(Commands.literal("visit")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.argument("uuid", UuidArgument.uuid())
					.executes(context -> visit(
						context.getSource(),
						UuidArgument.getUuid(context, "uuid")
					))))
			.then(Commands.literal("preview")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> preview(context.getSource())))
			.then(Commands.literal("deploy")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> deploy(context.getSource())))
			.then(Commands.literal("pack")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> pack(context.getSource())))
			.then(Commands.literal("resident")
				.then(Commands.literal("add")
					.then(Commands.argument("player", GameProfileArgument.gameProfile())
						.executes(context -> resident(
							context.getSource(), GameProfileArgument.getGameProfiles(context, "player"), true
						))))
				.then(Commands.literal("remove")
					.then(Commands.argument("player", GameProfileArgument.gameProfile())
						.executes(context -> resident(
							context.getSource(), GameProfileArgument.getGameProfiles(context, "player"), false
						)))))
			.then(Commands.literal("household")
				.then(Commands.literal("list")
					.executes(context -> household(context.getSource()))))
			.then(Commands.literal("reconcile")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.argument("uuid", UuidArgument.uuid())
					.executes(context -> reconcile(
						context.getSource(),
						UuidArgument.getUuid(context, "uuid")
					))))
			.then(Commands.literal("recover-item")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.then(Commands.argument("uuid", UuidArgument.uuid())
					.then(Commands.argument("player", EntityArgument.player())
						.executes(context -> recoverItem(
							context.getSource(),
							UuidArgument.getUuid(context, "uuid"),
							EntityArgument.getPlayer(context, "player")
						)))))
			.then(Commands.literal("visit-test")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> visitTest(context.getSource())))
			.then(Commands.literal("leave-test")
				.requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
				.executes(context -> leaveTest(context.getSource()))));
	}

	private static int status(CommandSourceStack source) {
		boolean loaded = source.getServer().getLevel(PocketDimension.LEVEL_KEY) != null;
		CabinRegistry registry = CabinRegistry.get(source.getServer());
		int respawnMinimum = source.getServer().getGameRules().get(CabinRespawning.MIN_DISTANCE);
		int respawnMaximum = Math.max(
			respawnMinimum, source.getServer().getGameRules().get(CabinRespawning.MAX_DISTANCE)
		);
		String attunement = registry.worldAttunement()
			.map(value -> value.woodProfile() + "@v" + value.definitionVersion())
			.orElse("unresolved");
		String ownedProgression = source.getEntity() instanceof ServerPlayer player
			? registry.findByOwner(player.getUUID())
				.map(cabin -> " | general_space=" + cabin.progression().generalSize() + "x"
					+ cabin.progression().generalSize() + " | rooms=" + cabin.progression().rooms().size())
				.orElse("")
			: "";
		source.sendSuccess(() -> Component.literal(
			"Portable Pocket Cabin " + PortablePocketCabin.VERSION
				+ " | milestone=2-in-progress | pocket_dimension=" + (loaded ? "ready" : "missing")
				+ " | cabins=" + registry.size() + " | next_cell=" + registry.nextCellIndex()
				+ " | simulated_cabins=" + CabinSimulation.ticketedCabinCount(source.getServer())
				+ " | respawn_range=" + respawnMinimum + "-" + respawnMaximum
				+ " | world_attunement=" + attunement + ownedProgression
		), false);
		return loaded ? 1 : 0;
	}

	private static int createForSource(CommandSourceStack source) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("Specify an online player when running this command from the console."));
			return 0;
		}
		return create(source, player);
	}

	private static int create(CommandSourceStack source, ServerPlayer owner) {
		CabinRegistry registry = CabinRegistry.get(source.getServer());
		CabinRecord existing = registry.findByOwner(owner.getUUID()).orElse(null);
		if (existing != null) {
			source.sendFailure(Component.literal(owner.getGameProfile().name() + " already owns cabin ")
				.append(copyableUuid(existing.uuid())));
			return 0;
		}
		if (owner.getInventory().getFreeSlot() < 0) {
			source.sendFailure(Component.literal(owner.getGameProfile().name()
				+ " needs one free inventory slot for the packed cabin."));
			return 0;
		}

		CabinRecord cabin;
		try {
			cabin = registry.create(owner.getUUID());
		} catch (IllegalStateException exception) {
			source.sendFailure(Component.literal(exception.getMessage()));
			return 0;
		}
		CabinRegistry.flush(source.getServer());

		ServerLevel pocket = source.getServer().getLevel(PocketDimension.LEVEL_KEY);
		if (pocket != null) {
			PocketDimension.ensureDebugMarker(pocket, cabin.cellIndex());
		}
		if (!CabinItems.give(owner.getInventory(),
			CabinItems.createBound(cabin, cabin.packedItemGeneration(), false))) {
			throw new IllegalStateException("Reserved packed-cabin inventory slot became unavailable");
		}
		source.sendSuccess(() -> Component.literal("Created cabin ")
			.append(copyableUuid(cabin.uuid()))
			.append(" for " + owner.getGameProfile().name() + " at cell " + cabin.cellIndex() + "."), true);
		return 1;
	}

	private static int list(CommandSourceStack source) {
		List<CabinRecord> cabins = CabinRegistry.get(source.getServer()).cabins();
		if (cabins.isEmpty()) {
			source.sendSuccess(() -> Component.literal("No cabin records exist."), false);
			return 1;
		}

		source.sendSuccess(() -> Component.literal("Cabin records (" + cabins.size() + "):"), false);
		for (CabinRecord cabin : cabins) {
			source.sendSuccess(() -> format(cabin), false);
		}
		return cabins.size();
	}

	private static int inspect(CommandSourceStack source, UUID cabinId) {
		CabinRecord cabin = CabinRegistry.get(source.getServer()).find(cabinId).orElse(null);
		if (cabin == null) {
			source.sendFailure(Component.literal("No cabin record exists for " + cabinId + "."));
			return 0;
		}

		var center = PocketDimension.cellCenter(cabin.cellIndex());
		String exterior = cabin.exterior()
			.map(value -> " exterior=" + value.dimension().identifier() + "@"
				+ value.anchor().getX() + "," + value.anchor().getY() + "," + value.anchor().getZ()
				+ "," + value.facing().getSerializedName())
			.orElse(" exterior=none");
		String lastExterior = cabin.lastExterior()
			.map(value -> " last_exterior=" + value.dimension().identifier() + "@"
				+ value.anchor().getX() + "," + value.anchor().getY() + "," + value.anchor().getZ())
			.orElse(" last_exterior=none");
		source.sendSuccess(() -> format(cabin).copy()
			.append(" center=" + center.getX() + "," + center.getY() + "," + center.getZ()
				+ exterior + lastExterior + " interior_generated=" + cabin.interiorGenerated()
				+ " item_generation=" + cabin.packedItemGeneration()
				+ " cleanup_pending=" + cabin.exteriorCleanupPending()
				+ " palette=" + cabin.palette()
				+ " item_delivery_pending=" + cabin.deploymentItemDeliveryPending()
				+ " residents=" + cabin.residents()
				+ " general_size=" + cabin.progression().generalSize()
				+ " rooms=" + cabin.progression().rooms()), false);
		return 1;
	}

	private static int visit(CommandSourceStack source, UUID cabinId) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}

		CabinRecord cabin = CabinRegistry.get(source.getServer()).find(cabinId).orElse(null);
		if (cabin == null) {
			source.sendFailure(Component.literal("No cabin record exists for " + cabinId + "."));
			return 0;
		}

		ServerLevel pocket = source.getServer().getLevel(PocketDimension.LEVEL_KEY);
		if (pocket == null) {
			source.sendFailure(Component.literal("Pocket dimension is unavailable."));
			return 0;
		}

		if (!cabin.interiorGenerated()) {
			PocketDimension.ensureDebugMarker(pocket, cabin.cellIndex());
		}
		var destination = cabin.interiorGenerated()
			? PocketDimension.interiorEntrance(cabin.cellIndex(), cabin.progression().generalSize())
			: PocketDimension.cellCenter(cabin.cellIndex()).offset(0, 1, 2);
		player.teleportTo(
			pocket,
			destination.getX() + 0.5,
			destination.getY(),
			destination.getZ() + 0.5,
			Set.of(),
			180.0F,
			0.0F,
			false
		);
		source.sendSuccess(() -> Component.literal("Visited cabin ")
			.append(copyableUuid(cabin.uuid()))
			.append((cabin.interiorGenerated() ? " interior" : " debug marker")
				+ " at cell " + cabin.cellIndex() + "."), false);
		return 1;
	}

	static Component format(CabinRecord cabin) {
		return Component.empty()
			.append(copyableUuid(cabin.uuid()))
			.append(" owner=" + cabin.owner() + " cell=" + cabin.cellIndex()
				+ " state=" + cabin.lifecycle()
				+ " residents=" + cabin.residents().size()
				+ cabin.exterior().map(value -> " exterior=" + value.dimension().identifier() + "@"
					+ value.anchor().getX() + "," + value.anchor().getY() + "," + value.anchor().getZ())
					.orElse(""));
	}

	private static int preview(CommandSourceStack source) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}
		return CabinPlacement.preview(player);
	}

	private static int deploy(CommandSourceStack source) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}
		return CabinPlacement.deploy(player);
	}

	private static int pack(CommandSourceStack source) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}
		return CabinPacking.request(player);
	}

	private static int resident(
		CommandSourceStack source, java.util.Collection<net.minecraft.server.players.NameAndId> targets, boolean add
	) {
		ServerPlayer owner;
		try {
			owner = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by the cabin owner."));
			return 0;
		}
		if (targets.size() != 1) {
			source.sendFailure(Component.literal("Select exactly one player."));
			return 0;
		}
		var target = targets.iterator().next();
		if (add && !knownToServer(source.getServer(), target.id())) {
			source.sendFailure(Component.literal(target.name() + " has not joined this server."));
			return 0;
		}
		CabinRegistry registry = CabinRegistry.get(source.getServer());
		CabinRecord cabin = registry.findByOwner(owner.getUUID()).orElse(null);
		if (cabin == null) {
			source.sendFailure(Component.literal("You do not own a cabin."));
			return 0;
		}

		try {
			if (add) {
				registry.addResident(cabin.uuid(), owner.getUUID(), target.id());
			} else {
				registry.removeResident(cabin.uuid(), owner.getUUID(), target.id());
			}
			CabinRegistry.flush(source.getServer());
		} catch (IllegalStateException exception) {
			source.sendFailure(Component.literal(exception.getMessage() + "."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal(
			target.name() + (add ? " is now a resident." : " is no longer a resident.")
		), true);
		return 1;
	}

	// Name lookup can invent offline or unjoined profiles, so require a player who is online or has saved data.
	private static boolean knownToServer(net.minecraft.server.MinecraftServer server, UUID playerId) {
		return server.getPlayerList().getPlayer(playerId) != null || java.nio.file.Files.exists(server.getWorldPath(
			net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR).resolve(playerId + ".dat"));
	}

	private static int household(CommandSourceStack source) {
		ServerPlayer owner;
		try {
			owner = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by the cabin owner."));
			return 0;
		}
		CabinRecord cabin = CabinRegistry.get(source.getServer()).findByOwner(owner.getUUID()).orElse(null);
		if (cabin == null) {
			source.sendFailure(Component.literal("You do not own a cabin."));
			return 0;
		}
		var names = source.getServer().services().nameToIdCache();
		List<String> residents = cabin.residents().stream()
			.map(id -> names.get(id).map(net.minecraft.server.players.NameAndId::name).orElse(id.toString()))
			.toList();
		source.sendSuccess(() -> Component.literal("Owner: " + owner.getGameProfile().name()
			+ ". Residents: " + (residents.isEmpty() ? "none" : String.join(", ", residents))
			+ ". All other players are guests."), false);
		return 1;
	}

	private static int reconcile(CommandSourceStack source, UUID cabinId) {
		if (CabinRegistry.get(source.getServer()).find(cabinId).isEmpty()) {
			source.sendFailure(Component.literal("No cabin record exists for " + cabinId + "."));
			return 0;
		}
		String result = CabinReconciliation.reconcile(source.getServer(), cabinId);
		source.sendSuccess(() -> Component.literal("Cabin " + cabinId + ": " + result + "."), true);
		return 1;
	}

	private static int recoverItem(CommandSourceStack source, UUID cabinId, ServerPlayer target) {
		CabinRegistry registry = CabinRegistry.get(source.getServer());
		CabinRecord cabin = registry.find(cabinId).orElse(null);
		if (cabin == null) {
			source.sendFailure(Component.literal("No cabin record exists for " + cabinId + "."));
			return 0;
		}
		if (!cabin.owner().equals(target.getUUID())) {
			source.sendFailure(Component.literal("Recovery target must be the cabin owner."));
			return 0;
		}
		if (target.getInventory().getFreeSlot() < 0) {
			source.sendFailure(Component.literal("The cabin owner needs one free inventory slot."));
			return 0;
		}
		if (cabin.lifecycle() == CabinLifecycle.DEPLOYED
			&& CabinReconciliation.hasValidProjection(source.getServer(), cabin)) {
			source.sendFailure(Component.literal("Cannot recover an item while the deployed exterior is valid."));
			return 0;
		}

		CabinReconciliation.reconcile(source.getServer(), cabinId);
		cabin = registry.find(cabinId).orElseThrow();
		if (cabin.lifecycle() == CabinLifecycle.DEPLOYED) {
			source.sendFailure(Component.literal("Reconciliation restored the deployed exterior; no item was issued."));
			return 0;
		}
		CabinRecord packed = registry.recoverPacked(cabinId);
		CabinRegistry.flush(source.getServer());
		if (!CabinItems.give(target.getInventory(),
			CabinItems.createBound(packed, packed.packedItemGeneration(), false))) {
			source.sendFailure(Component.literal("The packed item could not be delivered."));
			return 0;
		}
		source.sendSuccess(() -> Component.literal("Issued packed cabin " + cabinId
			+ " generation " + packed.packedItemGeneration() + " to " + target.getGameProfile().name() + "."), true);
		return 1;
	}

	private static Component copyableUuid(UUID cabinId) {
		String value = cabinId.toString();
		return Component.literal(value).withStyle(style -> style
			.withColor(ChatFormatting.AQUA)
			.withUnderlined(true)
			.withClickEvent(new ClickEvent.CopyToClipboard(value))
			.withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to copy cabin UUID"))));
	}

	private static int visitTest(CommandSourceStack source) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}

		ServerLevel pocket = source.getServer().getLevel(PocketDimension.LEVEL_KEY);
		if (pocket == null) {
			source.sendFailure(Component.literal("Pocket dimension is unavailable."));
			return 0;
		}

		PocketDimension.ensureTestPlatform(pocket);
		player.teleportTo(pocket, 0.5, 64.0, 0.5, Set.of(), player.getYRot(), player.getXRot(), false);
		source.sendSuccess(() -> Component.literal("Entered the pocket-dimension test platform."), false);
		return 1;
	}

	private static int leaveTest(CommandSourceStack source) {
		ServerPlayer player;
		try {
			player = source.getPlayerOrException();
		} catch (Exception exception) {
			source.sendFailure(Component.literal("This command must be run by a player."));
			return 0;
		}

		if (!player.level().dimension().equals(PocketDimension.LEVEL_KEY)) {
			source.sendFailure(Component.literal("You are not in the pocket dimension."));
			return 0;
		}

		ServerLevel overworld = source.getServer().overworld();
		var spawn = overworld.getRespawnData().pos();
		player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY() + 1.0, spawn.getZ() + 0.5,
			Set.of(), player.getYRot(), player.getXRot(), false);
		source.sendSuccess(() -> Component.literal("Returned to the Overworld spawn."), false);
		return 1;
	}
}
