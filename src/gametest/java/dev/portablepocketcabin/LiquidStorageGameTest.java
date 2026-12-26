package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class LiquidStorageGameTest {
	private static CabinStorageState store(int level) {
		return new CabinStorageState(true,level,List.of()).withAutomation(CabinAutomationState.EMPTY.install(LiquidStorage.BOOK));
	}

	@GameTest public void containerRoundTrips(GameTestHelper h) {
		for (var vessel : LiquidStorage.vessels()) {
			var recent = new ArrayList<ItemStack>();
			var transfer = store(1).receive(vessel.filled(), 1, recent);
			var storage = transfer.state();
			h.assertTrue(storage.count(vessel.empty()) == 1 && storage.liquids().used() == vessel.units()
				&& ItemStack.matches(recent.getFirst(),vessel.empty()), "Exact empty for "+vessel.key());
			var inventory = new ArrayList<>(List.of(ItemStack.EMPTY));
			storage = CabinStorageMenu.exchange(storage, vessel, inventory, true);
			h.assertTrue(storage.used() == 0 && storage.liquids().used() == 0
				&& ItemStack.matches(inventory.getFirst(), vessel.filled()), "Exact refill for "+vessel.key());
			var custom = vessel.filled();
			custom.set(DataComponents.CUSTOM_NAME, Component.literal("Keep me"));
			h.assertTrue(storage.receive(custom,1,recent).state().count(custom) == 1, "Named containers stay intact");
		}
		h.succeed();
	}

	@GameTest public void sharedSpaceAndLimits(GameTestHelper h) {
		var water = LiquidStorage.find(new ItemStack(Items.WATER_BUCKET));
		var bottle = LiquidStorage.find(PotionContents.createItemStack(Items.POTION,Potions.WATER));
		var milk = LiquidStorage.find(new ItemStack(Items.MILK_BUCKET));
		var honey = LiquidStorage.find(new ItemStack(Items.HONEY_BOTTLE));
		var recent = new ArrayList<ItemStack>();
		var s = LiquidStorage.change(store(1), milk, 63, false);
		s = s.receive(water.filled(), 1, recent).state();
		h.assertTrue(s.liquids().get(bottle).amount()==3 && s.liquids().used()==192, "Water units shared across vessels");
		s = s.receive(honey.filled(), 1, recent).state();
		h.assertTrue(s.count(honey.filled())==1 && s.count(honey.empty())==0, "Full capacity keeps honey intact");
		var main = new ArrayList<>(List.of(bottle.empty()));
		s = CabinStorageMenu.exchange(s, bottle, main, true);
		h.assertTrue(s.liquids().get(water).amount()==2 && CookingAllocation.waterBottle(main.getFirst()), "Use carried bottle");
		h.assertTrue(CabinStorageMenu.exchange(s,water,main,true)==null, "Partial buckets cannot be drawn");
		var full = store(1).withStacks(Collections.nCopies(54,new ItemStack(Items.STONE,64)));
		h.assertTrue(full.receive(water.filled(),1,recent).moved().isEmpty(), "No space for empty means no transfer");
		s = LiquidStorage.change(store(6), water, LiquidStorage.MAX/3, false);
		h.assertTrue(s.liquids().used()==LiquidStorage.MAX && LiquidStorage.change(s,milk,Integer.MAX_VALUE,false)==null
			&& LiquidStorage.change(s,water,Integer.MIN_VALUE,false)==null, "Top tier cannot wrap");
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var loaded = CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,s).getOrThrow()).getOrThrow();
		h.assertTrue(loaded.hasLiquids() && loaded.liquids().equals(s.liquids()),"Exact saved capacity");
		h.succeed();
	}

	@GameTest public void policiesAndInventory(GameTestHelper h) {
		var milk = LiquidStorage.find(new ItemStack(Items.MILK_BUCKET));
		var s = store(1).withLiquids(LiquidStorage.EMPTY.with(milk,new LiquidStorage.Tank(6,false,true,3,9)));
		s = s.receive(milk.filled(),1,new ArrayList<>()).state();
		h.assertTrue(s.count(milk.filled())==1 && LiquidStorage.change(s,milk,-1,true)==null, "Auto off and locked");
		s = CabinStorageMenu.exchange(s,milk,List.of(),false);
		h.assertTrue(s.count(milk.empty())==1 && s.liquids().used()==9, "Manual drain from storage");
		s = s.withLiquids(s.liquids().with(milk,new LiquidStorage.Tank(9,true,false,6,9)));
		h.assertTrue(LiquidStorage.change(s,milk,1,true)==null && LiquidStorage.change(s,milk,-2,true)==null,
			"Collection cap and reserve");
		var filled = LiquidStorage.supply(s,milk.filled());
		h.assertTrue(filled.count(milk.empty())==0 && filled.liquids().used()==6, "Pay an empty bucket to load a machine");
		h.assertTrue(CabinStorageMenu.exchange(s,milk,new ArrayList<>(List.of(new ItemStack(Items.STONE,64))),true)==null,
			"No transfer into full inventory");
		h.succeed();
	}

	@GameTest public void personalRefills(GameTestHelper h) {
		var player = java.util.UUID.randomUUID();
		var targets = new ArrayList<>(Collections.nCopies(41,ItemStack.EMPTY));
		targets.set(0,new ItemStack(Items.HONEY_BOTTLE,3));
		var storage = store(1);
		storage = storage.withAutomation(storage.automation().installLoadoutBook().save(
			new CabinAutomationState.Profile(player,true,targets,List.of())));
		storage = storage.receive(targets.getFirst(),3,new ArrayList<>()).state();
		var inventory = Collections.nCopies(41,ItemStack.EMPTY);
		var plan = CabinLoadouts.plan(storage,inventory,player,java.util.Set.of());
		h.assertTrue(plan.storage().used()==0 && plan.storage().liquids().used()==0
			&& ItemStack.matches(plan.inventory().getFirst(),targets.getFirst()), "Loadout spends three bottles and their contents");
		h.assertTrue(!CabinLoadouts.plan(plan.storage(),plan.inventory(),player,java.util.Set.of()).changed(), "Repeat entry is safe");
		h.succeed();
	}

	@GameTest public void groupedAndLegacySaves(GameTestHelper h) {
		var pick = new ItemStack(Items.DIAMOND_PICKAXE);
		var used = pick.copy();
		used.setDamageValue(1);
		var healed = PotionContents.createItemStack(Items.POTION,Potions.HEALING);
		var strong = PotionContents.createItemStack(Items.POTION,Potions.STRONG_HEALING);
		var stacks = List.of(pick,used,pick,healed,healed,strong);
		h.assertTrue(LiquidStorage.find(healed)==null && StoredStacks.pack(stacks).items().size()==4, "Group only exact components");
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var legacy = ItemStack.CODEC.listOf().encodeStart(ops,stacks).getOrThrow();
		var s = store(1).withStacks(StoredStacks.CODEC.parse(ops,legacy).getOrThrow());
		var next = CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,s).getOrThrow()).getOrThrow();
		h.assertTrue(next.used()==6 && next.entries().size()==4 && next.count(pick)==2 && next.count(healed)==2,
			"Grouping preserves slot costs and counts");
		var draw = next.withdraw(pick,64);
		h.assertTrue(draw.moved().getCount()==1 && draw.state().count(used)==1 && draw.state().count(pick)==1,
			"Vanilla withdrawal limits");
		h.succeed();
	}
}
