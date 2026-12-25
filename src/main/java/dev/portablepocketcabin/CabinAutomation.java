package dev.portablepocketcabin;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import java.util.*;
import static dev.portablepocketcabin.CabinAutomationState.*;

final class CabinAutomation {
	static final List<String> ROOMS = List.of("craft","smelt","cook","enchant","harvest","replant","grove");
	static final String HELP = "/cabin auto • status | unlock <room> | reserve <count> | loadout | reclaim | run <room> [recipe] <count> | enchant <id> <level> | cancel <room>";
	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) return;
			var registry = CabinRegistry.get(server);
			for (var cabin : registry.cabins()) {
				var storage = cabin.upgrades().storage();
				if (storage.automation().jobs().isEmpty() || !ready(server, cabin)) continue;
				var next = RoomJobs.tick(server.getLevel(PocketDimension.LEVEL_KEY), cabin);
				if (next != storage) registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withStorage(next));
			}
		});
	}

	static boolean ready(MinecraftServer server, CabinRecord cabin) {
		var u = cabin.upgrades();
		return CabinSimulation.shouldSimulate(cabin) && u.storage().level() > 0 && u.storage().sessions().isEmpty()
			&& u.kitchen().pending().isEmpty() && !CabinCorridors.hasPending(server, cabin.uuid());
	}

	static int available(CabinStorageState storage, ItemStack sample) {
		int total = storage.stacks().stream().filter(s -> ItemStack.isSameItemSameComponents(s, sample)).mapToInt(ItemStack::getCount).sum();
		return Math.max(0, total - storage.automation().reserves().getOrDefault(BuiltInRegistries.ITEM.getKey(sample.getItem()), 0));
	}

	static LiteralArgumentBuilder<CommandSourceStack> commands() {
		var root = Commands.literal("auto").executes(c -> execute(c.getSource().getPlayerOrException(), "status"));
		for (String verb : List.of("status","unlock","reserve","loadout","reclaim","run","enchant","cancel")) {
			root.then(Commands.literal(verb).executes(c -> execute(c.getSource().getPlayerOrException(), verb))
				.then(Commands.argument("options", StringArgumentType.greedyString()).executes(c ->
					execute(c.getSource().getPlayerOrException(), verb + " " + StringArgumentType.getString(c,"options")))));
		}
		return root;
	}

	private static int reply(ServerPlayer player, String text, int code) {
		player.sendSystemMessage(Component.literal(text));
		return code;
	}

	static int execute(ServerPlayer player, String line) {
		var server = player.level().getServer();
		var registry = CabinRegistry.get(server);
		var id = player.getUUID();
		if (line.equals("reclaim")) return CabinLoadouts.reclaim(player);
		var cabin = registry.findByCell(PocketDimension.cellIndexAt(player.blockPosition()).orElse(-1)).orElse(null);
		if (!player.level().dimension().equals(PocketDimension.LEVEL_KEY) || player.isSpectator()
			|| !CabinStorage.mayUse(cabin, id) || !ready(server, cabin))
			return reply(player,"Stand inside your deployed household cabin with idle central storage.",0);
		var storage = cabin.upgrades().storage();
		var state = storage.automation();
		var args = line.trim().split("\\s+");
		var action = args[0];
		var key = args.length > 1 ? args[1] : "";
		var held = player.getMainHandItem();
		boolean owner = id.equals(cabin.owner());
		if (action.equals("status")) {
			reply(player,HELP + "\nRooms " + ROOMS + "\nUnlocked " + state.unlocked() + " • Reserves " + state.reserves(),1);
			for (var j : state.jobs()) reply(player,j.room() + " " + j.recipe() + " ×" + j.remaining() + " • " + RoomJobs.status(server,cabin,j),1);
			return 1;
		}
		try {
			if (action.equals("loadout")) return LoadoutMenu.open(player,cabin.uuid()) ? 1 : 0;
			if (!owner) return reply(player,"Only the cabin owner manages jobs and reserves.",0);
			switch (action) {
				case "reserve" -> {
					int count = Integer.parseInt(key);
					if (!CabinStation.ordinary(held) || count < 0 || count > 1000000) return reply(player,"Hold a plain item and specify a nonnegative reserve.",0);
					var reserves = new HashMap<>(state.reserves());
					var item = BuiltInRegistries.ITEM.getKey(held.getItem());
					if (count == 0) reserves.remove(item); else reserves.put(item,count);
					state = new CabinAutomationState(state.unlocked(),state.profiles(),state.jobs(),reserves,state.burnTicks());
				}
				case "unlock" -> {
					if (key.equals("loadout") || key.equals("loadout_book"))
						return reply(player,"Install a Loadout Book in Cabin Upgrades > Books.",0);
					if (!RoomJobs.installed(cabin,key) || state.unlocked().contains(key)) return reply(player,"Install the room first or check existing unlocks.",0);
					for (Item item : List.of(Items.BOOK,Items.AMETHYST_SHARD)) {
						int count = item == Items.BOOK ? 1 : 8;
						var stack = new ItemStack(item);
						if (available(storage,stack) < count) return reply(player,"Each unlock costs one book and eight amethyst shards from unreserved storage.",0);
						storage = storage.withdraw(stack,count).state();
					}
					var rooms = new ArrayList<>(state.unlocked());
					rooms.add(key);
					state = new CabinAutomationState(rooms,state.profiles(),state.jobs(),state.reserves(),state.burnTicks());
				}
				case "cancel" -> {
					if (state.jobs().stream().noneMatch(j -> j.room().equals(key))) return reply(player,"No matching job.",0);
					state = state.jobs(state.jobs().stream().filter(j -> !j.room().equals(key)).toList());
				}
				case "run","enchant" -> {
					boolean enchanting = action.equals("enchant");
					String room = enchanting ? "enchant" : key;
					if (!state.unlocked().contains(room) || !RoomJobs.installed(cabin,room) || room.equals("loadout")
						|| !enchanting && room.equals("enchant")) return reply(player,"Unlock that room first. Use /cabin auto enchant for equipment.",0);
					if (state.jobs().stream().anyMatch(j -> j.room().equals(room))) return reply(player,"Finish or cancel the current job first.",0);
					boolean garden = RoomJobs.garden(room);
					if (args.length != (enchanting || garden ? 3 : 4)) return reply(player,HELP,0);
					var recipe = Identifier.tryParse(garden ? room : enchanting ? key : args[2]);
					int n = Integer.parseInt(args[args.length - 1]);
					if (recipe == null || n < 1 || n > 64 || enchanting && !CabinStation.ordinary(held)) return reply(player,"Check the ID and amount (1–64). Hold a plain equipment sample for enchantment.",0);
					var job = new Job(room,recipe, BuiltInRegistries.ITEM.getKey(enchanting ? held.getItem() : Items.AIR),
						enchanting ? n : 1, enchanting ? 1 : n,0);
					if (!RoomJobs.valid(server,job)) return reply(player,"Unknown or unsupported recipe for this room.",0);
					var jobs = new ArrayList<>(state.jobs());
					jobs.add(job);
					state = state.jobs(jobs);
				}
				default -> { return reply(player,HELP,0); }
			}
		} catch (NumberFormatException e) { return reply(player,HELP,0); }
		registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withStorage(storage.withAutomation(state)));
		CabinRegistry.flush(server);
		return reply(player,"Updated • " + line,1);
	}
}
