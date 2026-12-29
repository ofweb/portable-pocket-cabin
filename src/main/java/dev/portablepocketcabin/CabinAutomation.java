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
	static final List<String> ROOMS = List.of("craft","smelt","cook",GearPlans.ROOM,"harvest","replant","grove");
	static final String HELP = "/cabin auto • status | unlock <room> | reserve <count> | loadout | reclaim | preview <craft|smelt> <recipe> <count> | run <room> [recipe] <count> | enchant | cancel <room>";
	static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 != 0) return;
			var registry = CabinRegistry.get(server);
			for (var cabin : registry.cabins()) {
				var storage = cabin.upgrades().storage();
				if (!ready(server,cabin)) continue;
				var greenhouse=cabin.upgrades().greenhouse();
				if (greenhouse.level()>0 && greenhouse.garden().tier()>0) {
					var pocket=server.getLevel(PocketDimension.LEVEL_KEY);
					if (pocket==null || CabinGreenhouseGrowth.hasPending(server,cabin.uuid())) continue;
					long now=server.overworld().getGameTime();
					var change=greenhouse.garden().advance(storage,now,pocket.getRandom());
					if (!change.garden().equals(greenhouse.garden()) || change.storage()!=storage) {
						cabin=registry.updateUpgradeState(cabin.uuid(),change.apply(cabin.upgrades()));
						storage=change.storage();
					}
					AlchemicalGarden.display(pocket,cabin,now);
				}
				if (storage.automation().jobs().isEmpty()
					&& !BrewingProduction.stock(storage.automation()) && !GearProduction.stock(storage.automation()) && !KitchenProduction.active(storage.automation())
					&& storage.automation().policy().recipes().values().stream().noneMatch(r -> r.mode()==ProductionPolicy.STOCK)) continue;
				var level = server.getLevel(PocketDimension.LEVEL_KEY);
				if (level == null) continue;
				var next = ProductionQueue.catchUp(level,cabin,server.overworld().getGameTime());
				var current = next == storage ? cabin : registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(next));
				GearProduction.show(level,current);
			}
		});
	}

	static boolean ready(MinecraftServer server, CabinRecord cabin) {
		var u = cabin.upgrades();
		return CabinSimulation.shouldSimulate(cabin) && u.storage().level() > 0 && u.storage().sessions().isEmpty()
			&& u.kitchen().pending().isEmpty() && !CabinCorridors.hasPending(server, cabin.uuid());
	}

	static int available(CabinStorageState storage, ItemStack sample) {
		return available(storage,sample,false);
	}
	static int available(CabinStorageState storage, ItemStack sample,boolean loadout) {
		int total = storage.count(sample);
		return Math.max(0, total - storage.automation().policy().held(storage.automation(),sample,loadout));
	}

	static LiteralArgumentBuilder<CommandSourceStack> commands() {
		var root = Commands.literal("auto").executes(c -> execute(c.getSource().getPlayerOrException(), "status"));
		for (String verb : List.of("status","unlock","reserve","loadout","reclaim","preview","run","enchant","cancel")) {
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

	static CabinAutomationState cancel(CabinAutomationState state, Job job) {
		var policy = state.policy();
		var rule = policy.recipes().get(job.recipe());
		if (job.stock() && rule != null)
			policy = policy.recipe(job.recipe(),rule.targets(ProductionPolicy.DEMAND,rule.min(),rule.max()));
		return state.jobs(state.jobs().stream().filter(j -> j!=job).toList()).policy(policy);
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
			state.policy().recipes().forEach((recipe,rule) -> {
				if (rule.completed()>0) reply(player,"Stock "+recipe+" • "+rule.completed()+" completed batches",1);
			});
			for (var j : state.jobs()) {
				String status=RoomJobs.status(server,cabin,j);
				if (ProductionQueue.production(j.room())) {
					var plan=ProductionQueue.preview(player.level(),cabin,storage,j);
					var hold=state.craft().filter(h -> h.owns(j)).orElse(null);
					if (hold!=null) {
						var step=hold.current();
						int ticks=step.fire().map(CraftReservation.Fire::ticks).orElse(100);
						status="Step "+(hold.index()+1)+"/"+hold.steps().size()+" • "+step.recipe()
							+" • "+Math.ceilDiv(Math.max(0,ticks-j.elapsed()),20)+"s left";
						reply(player,hold.describe(state),1);
					}
					if (!plan.ready()) status="Paused • "+plan.status()+(plan.missing().isEmpty() ? "" : " "+plan.missing());
				}
				reply(player,j.room() + " " + j.recipe() + " ×" + j.remaining() + " • " + status,1);
			}
			return 1;
		}
		try {
			if (action.equals("enchant")) return GearMenu.open(player,cabin.uuid(),false) ? 1 : 0;
			if (action.equals("loadout")) return LoadoutMenu.open(player,cabin.uuid()) ? 1 : 0;
			boolean preview=action.equals("preview");
			if (preview && !ProductionQueue.production(key)) return reply(player,HELP,0);
			if (!owner && !((preview || action.equals("run")) && key.equals("craft")))
				return reply(player,"Only the cabin owner manages other jobs and reserves.",0);
			switch (action) {
				case "reserve" -> {
					int count = Integer.parseInt(key);
					if (!CabinStation.ordinary(held) || count < 0 || count > 1000000) return reply(player,"Hold a plain item and specify a nonnegative reserve.",0);
					var reserves = new HashMap<>(state.reserves());
					var item = BuiltInRegistries.ITEM.getKey(held.getItem());
					if (count == 0) reserves.remove(item); else reserves.put(item,count);
					state = state.reserves(reserves);
				}
				case "unlock" -> {
					if (key.equals("loadout") || key.equals("loadout_book"))
						return reply(player,"Install a Loadout Book in Cabin Upgrades > Books.",0);
					return reply(player,"Install the matching Automation Book in Cabin Upgrades > Books.",0);
				}
				case "cancel" -> {
					if (key.equals(BrewingPlans.ROOM)) return reply(player,"Use the brewing controls.",0);
					if (key.equals(KitchenPlans.KITCHEN) || key.equals(KitchenPlans.BUTCHERY)) return reply(player,"Use the kitchen controls.",0);
					if (key.equals(GearPlans.ROOM)) return reply(player,"Cancel individual equipment orders in Automation > Gear.",0);
					if (state.jobs().stream().noneMatch(j -> j.room().equals(key))) return reply(player,"No matching job.",0);
					for (var job : state.jobs()) if (job.room().equals(key)) state = cancel(state,job);
				}
				case "preview", "run" -> {
					if (key.equals("cook")) return reply(player,"Use the kitchen panel and deposit ten samples first.",0);
					String room = key;
					if (room.equals(GearPlans.ROOM) || room.equals("enchant"))
						return reply(player,"Use the Automation panel for equipment.",0);
					if (!state.unlocked().contains(room) || !RoomJobs.installed(cabin,room) || !ROOMS.contains(room))
						return reply(player,"Unlock that room first.",0);
					if (state.jobs().stream().anyMatch(j -> j.room().equals(room))) return reply(player,"Finish or cancel the current job first.",0);
					boolean garden = RoomJobs.garden(room);
					if (args.length != (garden ? 3 : 4)) return reply(player,HELP,0);
					var recipe = Identifier.tryParse(garden ? room : args[2]);
					int n = Integer.parseInt(args[args.length - 1]);
					if (recipe == null || n < 1 || n > 64) return reply(player,"Check the ID and amount (1–64).",0);
					var job = new Job(room,recipe, BuiltInRegistries.ITEM.getKey(Items.AIR),1,n,0);
					if (ProductionQueue.production(room)) {
						var product = ProductionRecipe.lookup(server,recipe);
						if (product == null || !product.enabled(state.policy())) return reply(player,"Learn and enable this recipe in Automation first.",0);
					}
					if (!RoomJobs.valid(server,job)) return reply(player,"Unknown or unsupported recipe for this room.",0);
					var jobs = new ArrayList<>(state.jobs());
					jobs.add(job);
					if (state.jobs().isEmpty()) state = state.policy(state.policy().checked(server.overworld().getGameTime()));
					state = state.jobs(jobs);
					if (ProductionQueue.production(room)) {
						var first=ProductionQueue.plan(player.level(),cabin,storage,job);
						var trial=CraftReservation.prepare(player.level(),cabin,storage,job,first);
						if (trial.status()==ProductionQueue.Status.READY) {
							var hold=trial.storage().automation().craft().orElseThrow();
							if (preview) return reply(player,hold.describe(state),1);
							if (room.equals("craft") || hold.steps().stream().anyMatch(step -> !step.recipe().equals(recipe))) {
								storage=trial.storage();
								state=state.craft(Optional.of(hold));
							}
						} else if (preview || !owner) {
							return reply(player,"Cannot reserve this order: "+trial.status(),0);
						}
					}
				}
				default -> { return reply(player,HELP,0); }
			}
		} catch (NumberFormatException e) { return reply(player,HELP,0); }
		registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withStorage(storage.withAutomation(state)));
		CabinRegistry.flush(server);
		if (action.equals("cancel")) FurnaceProduction.detachCancelled(player.level(),cabin,state);
		return reply(player,"Updated • " + line,1);
	}
}
