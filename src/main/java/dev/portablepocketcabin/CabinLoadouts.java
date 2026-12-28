package dev.portablepocketcabin;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import java.util.*;

final class CabinLoadouts {
	record Plan(CabinStorageState storage, List<ItemStack> inventory, String report, boolean changed) {}

	static boolean matches(ItemStack wanted, ItemStack actual) {
		if (wanted.isEmpty() || actual.isEmpty() || !wanted.is(actual.getItem())) return false;
		if (wanted.isDamageableItem()) {
			wanted = wanted.copy();
			wanted.setDamageValue(actual.getDamageValue());
		}
		return ItemStack.isSameItemSameComponents(wanted, actual);
	}

	// Simulate the complete swap on copies. Player items take priority over storage.
	static Plan plan(CabinStorageState storage, List<ItemStack> inventory, UUID player, Set<Integer> locked) {
		return plan(storage,inventory,player,locked,null,null);
	}
	static Plan plan(CabinStorageState storage, List<ItemStack> inventory, UUID player, Set<Integer> locked,
		net.minecraft.server.level.ServerLevel level,CabinRecord cabin) {
		var profile = storage.automation().profile(player);
		if (!storage.automation().loadoutBookInstalled() || !profile.enabled()) return new Plan(storage,inventory,"",false);
		locked = new HashSet<>(locked);
		locked.addAll(profile.ignored());
		var targets = profile.slots();
		var pool = inventory.stream().map(ItemStack::copy).toList();
		var output = new ArrayList<>(inventory);
		var next = storage;
		int missing = 0, supplied = 0, stored = 0;
		for (int i = 0; i < 41; i++) {
			if (locked.contains(i)) continue;
			output.set(i,ItemStack.EMPTY);
			var wanted = targets.get(i);
			if (wanted.isEmpty()) continue;
			int need = wanted.getCount();
			for (int offset = 0; offset < 41 && need > 0; offset++) {
				int slot = (i + offset) % 41;
				var source = pool.get(slot);
				if (locked.contains(slot) || !matches(wanted,source)) continue;
				int count = Math.min(need,source.getCount());
				output.set(i,source.copyWithCount(output.get(i).getCount() + count));
				source.shrink(count);
				need -= count;
			}
			if (need > 0) {
				for (var stack : next.stacks()) {
					if (!matches(wanted,stack)) continue;
					int count = Math.min(need,CabinAutomation.available(next,stack,true));
					if (count <= 0) continue;
					next = next.withdraw(stack,count).state();
					output.set(i,stack.copyWithCount(output.get(i).getCount() + count));
					supplied += count;
					need -= count;
					break;
				}
			}
			// Refill plain containers from the household supply only after trying existing items.
			if (need > 0 && next.hasLiquids() && LiquidStorage.find(wanted) != null
				&& next.automation().policy().held(next.automation(),wanted,true) != Integer.MAX_VALUE) {
				while (need > 0) {
					var filled = LiquidStorage.supply(next, wanted, true);
					if (filled == null) break;
					next = filled;
					output.set(i,wanted.copyWithCount(output.get(i).getCount()+1));
					supplied++;
					need--;
				}
			}
			missing += need;
		}
		var removed = new ArrayList<ItemStack>();
		for (int i = 0; i < 41; i++) {
			var extra = pool.get(i);
			if (locked.contains(i) || extra.isEmpty()) continue;
			var transfer = next.receive(extra,extra.getCount(),removed);
			if (transfer.moved().getCount() != extra.getCount())
				return new Plan(storage,inventory,"Storage full. Inventory unchanged.",false);
			stored += extra.getCount();
			next = transfer.state();
		}
		int repaired=0, ordered=0;
		if (level!=null && cabin!=null) {
			if (!profile.repairs().isEmpty() && GearRepairs.ready(level,cabin)) {
				var repairs=GearRepairs.apply(next,output,profile,locked);
				next=repairs.storage();
				repaired=repairs.count();
			}
			if (missing>0) {
				int before=next.automation().jobs().size();
				next=BrewingProduction.demand(level,next,targets,output,locked);
				next=GearProduction.demand(level,cabin,next,targets,output,locked);
				ordered=next.automation().jobs().size()-before;
			}
		}
		boolean changed = ordered>0;
		for (int i = 0; i < 41; i++) if (!ItemStack.matches(inventory.get(i),output.get(i))) changed = true;
		if (!removed.isEmpty()) next = next.withAutomation(next.automation().save(
			new CabinAutomationState.Profile(player,true,targets,removed,profile.ignored(),profile.repairs())));
		String report = "Stored " + stored + " • supplied " + supplied + " • missing " + missing;
		if (repaired>0) report+=" • repaired "+repaired;
		if (ordered>0) report+=" • equipment orders "+ordered;
		if (!profile.ignored().containsAll(locked)) report += " • locked gear kept";
		return new Plan(next,output,report,changed);
	}

	static void enter(ServerPlayer player, CabinRecord target) {
		var server = player.level().getServer();
		var registry = CabinRegistry.get(server);
		var id = player.getUUID();
		synchronized (registry) {
			var cabin = registry.find(target.uuid()).orElse(null);
			if (!CabinStorage.mayUse(cabin, id) || !CabinReconciliation.isOccupant(player, cabin)
				|| !CabinAutomation.ready(server, cabin) || player.containerMenu != player.inventoryMenu
				|| !player.containerMenu.getCarried().isEmpty() || player.isSpectator()) return;
			var storage = cabin.upgrades().storage();
			if (!storage.automation().loadoutBookInstalled() || !storage.automation().profile(id).enabled()) return;
			var receipt = CabinStorage.receipt(player, ItemStack.EMPTY);
			var locked = new HashSet<Integer>();
			var template = storage.automation().profile(id).slots();
			for (int i = 36; i < 40; i++) {
				var slot = player.inventoryMenu.getSlot(5 + 39 - i);
				if (!slot.mayPickup(player) || !template.get(i).isEmpty() && !slot.mayPlace(template.get(i))) locked.add(i);
			}
			var plan = plan(storage, receipt.inventory(), id, locked,player.level(),cabin);
			if (plan.changed() && !commit(player,cabin,plan.storage(),plan.inventory())) return;
			if (!plan.report().isEmpty()) player.sendSystemMessage(Component.literal("Loadout • " + plan.report()));
		}
	}

	// All edits, refunds and entry swaps use the same recoverable storage receipt.
	static boolean commit(ServerPlayer player, CabinRecord cabin, CabinStorageState next, List<ItemStack> items) {
		var server = player.level().getServer();
		var registry = CabinRegistry.get(server);
		var id = player.getUUID();
		// Registry records are immutable. Never apply an inventory plan based on a
		// superseded record (for example after removal from the household).
		if (registry.find(cabin.uuid()).orElse(null) != cabin) return false;
		for (var other : registry.cabins()) {
			if (other.upgrades().storage().sessions().stream().anyMatch(s -> s.player().equals(id))
				|| other.upgrades().kitchen().pendingFor(id).isPresent()) return false;
		}
		var receipt = CabinStorage.receipt(player,ItemStack.EMPTY);
		var session = new CabinStorageState.Session(id,items,ItemStack.EMPTY,receipt.operation(),receipt.delivery());
		registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(next.withSession(session)));
		CabinRegistry.flush(server);
		for (int i = 0; i < 41; i++) {
			if (!ItemStack.matches(player.getInventory().getItem(i),items.get(i)))
				player.getInventory().setItem(i,items.get(i).copy());
		}
		player.getInventory().setChanged();
		player.inventoryMenu.broadcastChanges();
		if (!CabinPlayerSave.confirm(player)) {
			player.connection.disconnect(Component.literal("Loadout pending. Reconnect to recover your inventory."));
			return false;
		}
		// Saving the player can invoke other mod callbacks. Retire only our own
		// receipt, preserving any subsequent changes to storage or household roles.
		var live = registry.find(cabin.uuid()).orElseThrow().upgrades();
		if (live.storage().sessions().stream().anyMatch(s -> s.player().equals(id)
			&& s.operation().equals(session.operation()))) {
			registry.updateUpgradeState(cabin.uuid(),live.withStorage(live.storage().withoutSession(id)));
		}
		CabinRegistry.flush(server);
		return true;
	}

	static boolean returnStack(List<ItemStack> items, ItemStack stack) {
		int left = stack.getCount();
		for (int pass = 0; pass < 2; pass++) for (int i = 0; i < 36 && left > 0; i++) {
			var current = items.get(i);
			if (pass == 0 ? !ItemStack.isSameItemSameComponents(stack,current) : !current.isEmpty()) continue;
			int n = Math.min(left,stack.getMaxStackSize()-current.getCount());
			items.set(i,stack.copyWithCount(current.getCount()+n));
			left -= n;
		}
		return left == 0;
	}

	static int reclaim(ServerPlayer player) {
		if (player.isSpectator() || player.containerMenu != player.inventoryMenu || !player.inventoryMenu.getCarried().isEmpty()) return 0;
		var id = player.getUUID();
		for (var cabin : CabinRegistry.get(player.level().getServer()).cabins()) {
			if (cabin.upgrades().operationInProgress()) continue;
			// Pre-book worlds may already hold paid deposits. Keep withdrawal available.
			if (cabin.isHousehold(id) && cabin.upgrades().storage().automation().loadoutBookInstalled()) continue;
			var storage = cabin.upgrades().storage();
			var profile = storage.automation().profiles().stream().filter(p -> p.player().equals(id)).findFirst().orElse(null);
			if (profile == null) continue;
			var items = new ArrayList<>(CabinStorage.receipt(player,ItemStack.EMPTY).inventory());
			var remaining = new ArrayList<>(profile.slots());
			boolean moved = false;
			for (int i = 0; i < remaining.size(); i++) {
				if (remaining.get(i).isEmpty()) continue;
				var trial = new ArrayList<>(items);
				if (!returnStack(trial,remaining.get(i))) continue;
				items = trial;
				remaining.set(i,ItemStack.EMPTY);
				moved = true;
			}
			if (!moved) continue;
			var state = storage.automation().save(new CabinAutomationState.Profile(id,false,remaining,List.of())).revoke(id);
			if (!commit(player,cabin,storage.withAutomation(state),items)) return 0;
			player.sendSystemMessage(Component.literal("Returned loadout items. Repeat to collect any remaining stacks."));
			return 1;
		}
		player.sendSystemMessage(Component.literal("No former household items fit. Check your inventory space."));
		return 0;
	}
}
