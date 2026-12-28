package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public final class LoadoutRecoveryGameTest {
	@GameTest
	public void interruptedEntryAndFormerResidentReclamation(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		var id = player.getUUID();
		var inventory = player.getInventory();
		var registry = CabinRegistry.get(h.getLevel().getServer());
		var owner = UUID.randomUUID();
		var key = registry.create(owner).uuid();
		registry.beginDeployment(key,owner,new CabinExterior(Level.OVERWORLD,new BlockPos(28000,100,0),Direction.NORTH));
		registry.markInteriorGenerated(key);
		registry.finishDeployment(key);
		var cabin = registry.addResident(key,owner,id);
		var paid = new ArrayList<>(Collections.nCopies(41,ItemStack.EMPTY));
		var pick = new ItemStack(Items.IRON_PICKAXE);
		pick.setDamageValue(12);
		pick.set(DataComponents.CUSTOM_NAME,Component.literal("Mine"));
		paid.set(0,pick);
		paid.set(1,new ItemStack(Items.TORCH,8));
		var profile = new CabinAutomationState.Profile(id,true,paid,List.of(new ItemStack(Items.STONE)));
		var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.TORCH,10)))
			.withAutomation(CabinAutomationState.EMPTY.installLoadoutBook().save(profile));
		cabin = registry.updateUpgradeState(key,cabin.upgrades().withStorage(storage));

		// A failed teleport leaves the player outside. Even a late entry callback must not swap items.
		inventory.setItem(0,new ItemStack(Items.STONE,3));
		CabinLoadouts.enter(player,cabin);
		h.assertTrue(inventory.getItem(0).is(Items.STONE) && CabinLoadouts.reclaim(player)==0,
			"No entry outside the cabin and no reclamation while still a resident");

		// Save just the authoritative registry half of an entry. Recovery must apply that exact
		// inventory without running the enabled profile again, even if stock has changed.
		var receipt = CabinStorage.receipt(player,ItemStack.EMPTY);
		var plan = CabinLoadouts.plan(storage,receipt.inventory(),id,java.util.Set.of());
		var pending = plan.storage().withSession(new CabinStorageState.Session(id,plan.inventory(),
			ItemStack.EMPTY,receipt.operation(),receipt.delivery()));
		pending = pending.deposit(pick,1).state();
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored = CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,pending).getOrThrow()).getOrThrow();
		registry.updateUpgradeState(key,cabin.upgrades().withStorage(restored));
		CabinStorage.recover(player);
		CabinStorage.recover(player);
		var active = registry.find(key).orElseThrow();
		storage = active.upgrades().storage();
		h.assertTrue(inventory.getItem(0).isEmpty() && inventory.getItem(1).is(Items.TORCH)
			&& inventory.getItem(1).getCount()==8 && storage.count(pick)==1
			&& storage.count(new ItemStack(Items.TORCH))==2 && storage.count(new ItemStack(Items.STONE))==3
			&& storage.sessions().isEmpty(),"Retry restores entry once without refreshing the profile");

		var revoked = registry.removeResident(key,owner,id);
		h.assertTrue(!CabinLoadouts.commit(player,active,storage,receipt.inventory())
			&& !revoked.upgrades().storage().automation().profile(id).enabled()
			&& revoked.upgrades().storage().automation().profile(id).removed().isEmpty(),
			"Stale inventory plan cannot restore a revoked resident's access or history");
		for (int i=0;i<36;i++) if (i!=1) inventory.setItem(i,new ItemStack(Items.STONE,64));
		h.assertTrue(CabinLoadouts.reclaim(player)==1 && inventory.getItem(1).getCount()==16
			&& CabinLoadouts.reclaim(player)==0,"Return only deposits that fit, without duplicate refunds");
		inventory.setItem(0,ItemStack.EMPTY);
		h.assertTrue(CabinLoadouts.reclaim(player)==1 && ItemStack.matches(inventory.getItem(0),pick)
			&& CabinLoadouts.reclaim(player)==0,"Return named damaged tool once");
		var after = registry.find(key).orElseThrow().upgrades().storage();
		h.assertTrue(after.automation().profiles().isEmpty() && after.sessions().isEmpty() && after.count(pick)==1,
			"Finish reclamation without disturbing household stock");
		h.succeed();
	}
}
