package dev.portablepocketcabin;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;

import java.util.Optional;
import java.util.UUID;

/** A shared, buildable room. Each doorway still uses the target cabin's own role and lifecycle. */
final class CabinLounge {
	private CabinLounge() { }

	static boolean installed(MinecraftServer server, UUID cabinId) {
		return CabinRegistry.get(server).find(cabinId).filter(c -> c.progression().lounge()).isPresent();
	}

	static void install(ServerLevel pocket, CabinRecord cabin) {
		CabinCorridors.applyWorldEffect(() -> {
			if (!cabin.progression().corridors().contains(CabinCorridor.EAST)) {
				CabinCorridorLayout.blocks(cabin.cellIndex(), cabin.progression().generalSize(), cabin.palette(), CabinCorridor.EAST)
					.forEach((pos, state) -> pocket.setBlock(pos, state, CabinCorridorSnapshot.FLAGS));
			}
			CabinLoungeRoom.placeDoor(pocket, CabinLoungeRoom.wingDoor(cabin), Direction.WEST);
		});
	}

	static void refreshDoor(MinecraftServer server, CabinRecord cabin) {
		var data = CabinLoungeData.get(server);
		int index = data.address(cabin.uuid());
		if (index < 0) return;
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		if (pocket == null) return;
		for (var member : data.hall(index).members()) {
			if (member.cabin().equals(cabin.uuid())) CabinLoungeRoom.update(pocket, index, member.slot(), member);
		}
	}

	static boolean protectedBlock(ServerLevel level, BlockPos pos) {
		if (!level.dimension().equals(PocketDimension.LEVEL_KEY)) return false;
		int index = CabinLoungeRoom.address(pos);
		return index >= 0 && CabinLoungeRoom.shell(index, pos) && CabinLoungeData.get(level.getServer()).hall(index) != null;
	}

	private static boolean active(MinecraftServer server, CabinRecord cabin) {
		return cabin != null && cabin.progression().lounge() && cabin.lifecycle() == CabinLifecycle.DEPLOYED
			&& cabin.exterior().isPresent() && !cabin.upgrades().operationInProgress()
			&& !CabinCorridors.hasPending(server, cabin.uuid());
	}

	static Optional<CabinRecord> mailbox(ServerLevel level, BlockPos pos) {
		if (!level.dimension().equals(PocketDimension.LEVEL_KEY)) return Optional.empty();
		int index = CabinLoungeRoom.address(pos);
		if (index < 0) return Optional.empty();
		var server = level.getServer();
		var hall = CabinLoungeData.get(server).hall(index);
		if (hall == null) return Optional.empty();
		for (var member : hall.members()) {
			if (pos.equals(CabinLoungeRoom.mailbox(index, member.slot()))) {
				return CabinRegistry.get(server).find(member.cabin())
					.filter(c -> active(server, c) && c.upgrades().storage().level() > 0);
			}
		}
		return Optional.empty();
	}

	private static boolean doorHit(BlockPos hit, BlockPos door) { return hit.equals(door) || hit.equals(door.above()); }

	static InteractionResult use(ServerPlayer player, BlockPos hit) {
		var level = player.level();
		if (!level.dimension().equals(PocketDimension.LEVEL_KEY)) return InteractionResult.PASS;
		var server = level.getServer();
		var registry = CabinRegistry.get(server);
		int index = CabinLoungeRoom.address(hit);
		if (index >= 0) {
			var hall = CabinLoungeData.get(server).hall(index);
			if (hall != null && CabinLoungeRoom.address(player.blockPosition()) == index) {
				for (var member : hall.members()) {
					if (!doorHit(hit, CabinLoungeRoom.door(index, member.slot()))) continue;
					var target = registry.find(member.cabin()).orElse(null);
					if (!active(server, target) || !CabinReconciliation.hasValidProjection(server, target))
						return denied(player, "This cabin is packed or unavailable. Use /cabin lounge exit to leave.");
					// PDR-0009 permits guests to visit. Do not copy the departing cabin's role.
					var destination = SafeDestinationResolver.search(level, CabinLoungeRoom.wingDoor(target).west(), player, 2)
						.filter(d -> CabinCorridorLayout.volume(target.cellIndex(), target.progression().generalSize(),
							CabinCorridor.EAST).contains(d.feet()) && !CabinCorridorLayout.isShell(target, d.feet()));
					if (destination.isEmpty() || !destination.get().teleport(player, Direction.WEST.toYRot()))
						return denied(player, "The east corridor is blocked. Use /cabin lounge exit to leave.");
					CabinOccupancyData.get(server).enter(player.getUUID(), target);
					CabinLoadouts.enter(player, target);
					player.sendSystemMessage(Component.literal(member.ownerName() + "'s cabin • " + target.role(player.getUUID())), true);
					return InteractionResult.SUCCESS_SERVER;
				}
			}
			return InteractionResult.PASS;
		}

		var source = registry.findByCell(PocketDimension.cellIndexAt(hit).orElse(-1)).orElse(null);
		if (source == null || !source.progression().lounge() || !doorHit(hit, CabinLoungeRoom.wingDoor(source)))
			return InteractionResult.PASS;
		if (!active(server, source) || !CabinReconciliation.isOccupant(player, source)
			|| !CabinReconciliation.hasValidProjection(server, source) || SafeDestinationResolver.resolveForCabin(player, source).isEmpty())
			return denied(player, "There is no safe route back through this cabin.");
		var data = CabinLoungeData.get(server);
		int address = data.address(source.uuid());
		if (address < 0) return denied(player, "The owner can connect a cabin with /cabin lounge invite <owner>.");
		var hall = data.hall(address);
		var member = hall.members().stream().filter(m -> m.cabin().equals(source.uuid())).findFirst().orElseThrow();
		CabinLoungeRoom.ensure(level, address, hall);
		Direction facing = member.slot() < 4 ? Direction.SOUTH : Direction.NORTH;
		var destination = SafeDestinationResolver.search(level, CabinLoungeRoom.door(address, member.slot()).relative(facing, 2), player, 3)
			.filter(d -> CabinLoungeRoom.address(d.feet()) == address && !CabinLoungeRoom.shell(address, d.feet()));
		if (destination.isEmpty() || !destination.get().teleport(player, facing.toYRot()))
			return denied(player, "The lounge entrance is blocked.");
		CabinOccupancyData.get(server).enter(player.getUUID(), source);
		player.sendSystemMessage(Component.literal("Shared lounge • Everyone can build here. Use /cabin lounge exit if a door is blocked."));
		return InteractionResult.SUCCESS_SERVER;
	}

	private static InteractionResult denied(ServerPlayer player, String reason) {
		player.sendSystemMessage(Component.literal(reason));
		return InteractionResult.FAIL;
	}

	private static Optional<SafeDestinationResolver.Destination> exit(ServerPlayer player, CabinLoungeData.Hall hall, UUID exclude) {
		var server = player.level().getServer();
		var registry = CabinRegistry.get(server);
		for (var member : hall.members()) {
			if (member.cabin().equals(exclude)) continue;
			var cabin = registry.find(member.cabin()).orElse(null);
			if (!active(server, cabin) || !CabinReconciliation.hasValidProjection(server, cabin)) continue;
			var destination = SafeDestinationResolver.resolveForCabin(player, cabin);
			if (destination.isPresent()) return destination;
		}
		return Optional.empty();
	}

	static boolean canDisconnect(MinecraftServer server, CabinRecord cabin) {
		if (!cabin.progression().lounge()) return true;
		var data = CabinLoungeData.get(server);
		int index = data.address(cabin.uuid());
		if (index < 0) return true;
		for (var player : server.getPlayerList().getPlayers()) {
			if (player.level().dimension().equals(PocketDimension.LEVEL_KEY)
				&& CabinLoungeRoom.address(player.blockPosition()) == index
				&& exit(player, data.hall(index), cabin.uuid()).isEmpty()) return false;
		}
		return true;
	}

	/** On login, an old guest cannot stay in a lounge their source cabin has left. */
	static boolean recover(ServerPlayer player) {
		if (!player.level().dimension().equals(PocketDimension.LEVEL_KEY)) return false;
		int index = CabinLoungeRoom.address(player.blockPosition());
		if (index < 0) return false;
		var server = player.level().getServer();
		var data = CabinLoungeData.get(server);
		var hall = data.hall(index);
		if (hall != null && CabinOccupancyData.get(server).find(player.getUUID()).filter(stay -> data.address(stay.cabinId()) == index).isPresent()
			&& exit(player, hall, null).isPresent()) {
			CabinLoungeRoom.ensure(player.level(), index, hall);
			return true;
		}
		leaveRoom(player, true);
		return true;
	}

	private static int leaveRoom(ServerPlayer player, boolean emergency) {
		var server = player.level().getServer();
		int index = CabinLoungeRoom.address(player.blockPosition());
		if (index < 0 || !player.level().dimension().equals(PocketDimension.LEVEL_KEY)) return message(player, "You are not in a lounge.");
		var hall = CabinLoungeData.get(server).hall(index);
		var occupancy = CabinOccupancyData.get(server);
		var source = occupancy.find(player.getUUID()).flatMap(stay -> CabinRegistry.get(server).find(stay.cabinId()));
		var destination = source.filter(c -> emergency || CabinLoungeData.get(server).address(c.uuid()) == index && active(server, c))
			.flatMap(c -> SafeDestinationResolver.resolveForCabin(player, c));
		if (destination.isEmpty() && hall != null && !emergency) destination = exit(player, hall, null);
		if (destination.isEmpty()) destination = CabinRespawning.worldSpawn(player);
		if (destination.isEmpty() || !destination.get().teleport(player, 0)) return message(player, "No safe exit. Ask a server operator for help.");
		occupancy.clear(player.getUUID());
		return 1;
	}

	static LiteralArgumentBuilder<CommandSourceStack> commands() {
		return Commands.literal("lounge")
			.executes(ctx -> status(ctx.getSource().getPlayerOrException()))
			.then(Commands.literal("invite").then(Commands.argument("owner", EntityArgument.player())
				.executes(ctx -> connect(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "owner"), false))))
			.then(Commands.literal("accept").then(Commands.argument("owner", EntityArgument.player())
				.executes(ctx -> connect(ctx.getSource().getPlayerOrException(), EntityArgument.getPlayer(ctx, "owner"), true))))
			.then(Commands.literal("exit").executes(ctx -> leaveRoom(ctx.getSource().getPlayerOrException(), false)))
			.then(Commands.literal("leave").then(Commands.literal("confirm")
				.executes(ctx -> change(ctx.getSource().getPlayerOrException(), -1))))
			.then(Commands.literal("restore").then(Commands.argument("number", IntegerArgumentType.integer(1))
				.executes(ctx -> change(ctx.getSource().getPlayerOrException(), IntegerArgumentType.getInteger(ctx, "number") - 1))));
	}

	private static int message(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text));
		return 0;
	}

	private static int status(ServerPlayer player) {
		var server = player.level().getServer();
		var cabin = CabinRegistry.get(server).findByOwner(player.getUUID()).orElse(null);
		if (cabin == null || !cabin.progression().lounge())
			return message(player, "Expand to 5x5 and buy Lounge connection under Cabin Upgrades → Cabin.");
		var data = CabinLoungeData.get(server);
		int index = data.address(cabin.uuid());
		if (index < 0) return message(player, "Use /cabin lounge invite <owner> or /cabin lounge accept <owner>.");
		player.sendSystemMessage(Component.literal("Lounge " + (index + 1) + " • " +
			String.join(", ", data.hall(index).members().stream().map(CabinLoungeData.Member::ownerName).toList())
			+ ". Use /cabin lounge leave confirm to remove your door."));
		return 1;
	}

	private static int connect(ServerPlayer player, ServerPlayer other, boolean accepting) {
		var server = player.level().getServer();
		var registry = CabinRegistry.get(server);
		var host = accepting ? other : player;
		var guest = accepting ? player : other;
		var from = registry.findByOwner(host.getUUID()).orElse(null);
		var to = registry.findByOwner(guest.getUUID()).orElse(null);
		if (!active(server, from) || !active(server, to) || !CabinReconciliation.hasValidProjection(server, from)
			|| !CabinReconciliation.hasValidProjection(server, to))
			return message(player, "Both owners need deployed cabins with Lounge connection installed.");
		var data = CabinLoungeData.get(server);
		long now = server.overworld().getGameTime();
		if (!accepting) {
			if (!data.invite(from.uuid(), to.uuid(), now)) return message(player, "Choose another unconnected owner. A lounge has eight doors.");
			guest.sendSystemMessage(Component.literal(host.getGameProfile().name() + " invites your cabin to a shared lounge. "
				+ "Everyone visiting can build there. Use /cabin lounge accept " + host.getGameProfile().name() + " within two minutes."));
			player.sendSystemMessage(Component.literal("Lounge invitation sent."));
			return 1;
		}
		int index = data.accept(from.uuid(), host.getGameProfile().name(), to.uuid(), guest.getGameProfile().name(), now);
		if (index < 0) return message(player, "Invitation missing, changed or expired. Ask the owner to invite you again.");
		saveAndBuild(server, data, index);
		for (var owner : new ServerPlayer[]{host, guest})
			owner.sendSystemMessage(Component.literal("Lounge " + (index + 1) + " connected. Use the door at the end of the east corridor."));
		return 1;
	}

	private static int change(ServerPlayer player, int restore) {
		var server = player.level().getServer();
		var data = CabinLoungeData.get(server);
		var cabin = CabinRegistry.get(server).findByOwner(player.getUUID()).orElse(null);
		if (cabin == null || !cabin.progression().lounge()) return message(player, "No lounge upgrade installed.");
		if (restore >= 0) {
			if (!active(server, cabin) || !data.restore(restore, cabin.uuid(), player.getGameProfile().name()))
				return message(player, "Only the last owner to leave can restore an empty lounge with an unconnected deployed cabin.");
			saveAndBuild(server, data, restore);
			player.sendSystemMessage(Component.literal("Restored lounge " + (restore + 1) + "."));
		} else {
			if (!canDisconnect(server, cabin)) return message(player, "Someone in the lounge needs this exit.");
			int index = data.leave(cabin.uuid());
			if (index < 0) return message(player, "Your cabin has no connection.");
			saveAndBuild(server, data, index);
			player.sendSystemMessage(Component.literal("Disconnected. " + (data.hall(index).members().isEmpty()
				? "Your shared builds are saved. Use /cabin lounge restore " + (index + 1) + " to return."
				: "The other doors and shared builds remain.")));
		}
		return 1;
	}

	private static void saveAndBuild(MinecraftServer server, CabinLoungeData data, int index) {
		CabinRegistry.flush(server);
		CabinLoungeRoom.ensure(server.getLevel(PocketDimension.LEVEL_KEY), index, data.hall(index));
	}
}
