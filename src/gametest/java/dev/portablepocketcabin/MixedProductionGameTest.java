package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import java.util.*;

public final class MixedProductionGameTest {
	private static CabinRecord with(CabinRecord c,CabinStorageState storage) {
		return CabinRegistry.copyUpgrades(c,c.upgrades().withStorage(storage));
	}
	private static Identifier id(String path) { return Identifier.withDefaultNamespace(path); }

	private enum Route { ROUND_TRIP, CANCEL, SMELT, GLASS, TAKE, FULL_BURN, STOCK, LAVA }

	@GameTest public void craftBlastCraft(GameTestHelper h) { exercise(h,Route.ROUND_TRIP); }
	@GameTest public void cancelBurningOrder(GameTestHelper h) { exercise(h,Route.CANCEL); }
	@GameTest public void craftThenSmelt(GameTestHelper h) { exercise(h,Route.SMELT); }
	@GameTest public void furnaceThenCraft(GameTestHelper h) { exercise(h,Route.GLASS); }
	@GameTest public void playerTakesIntermediate(GameTestHelper h) { exercise(h,Route.TAKE); }

	@GameTest public void eightLoadsOneCoal(GameTestHelper h) { exercise(h,Route.FULL_BURN); }
	@GameTest public void mixedStockOrder(GameTestHelper h) { exercise(h,Route.STOCK); }

	@GameTest public void lavaBucketReturned(GameTestHelper h) { exercise(h,Route.LAVA); }

	private static void exercise(GameTestHelper h,Route test) {
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),9830+test.ordinal(),CabinLifecycle.PACKED);
		cabin=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withCrafting(new CabinCraftingState(true,1))
			.withSmelting(new CabinSmeltingState(true,1)));
		var table=CabinCrafting.stations(cabin,1).keySet().iterator().next();
		boolean glass=test==Route.GLASS;
		boolean blast=test==Route.ROUND_TRIP || test==Route.CANCEL || test==Route.FULL_BURN;
		var block=blast?Blocks.BLAST_FURNACE:Blocks.FURNACE;
		var pos=CabinSmelting.stations(cabin,1).entrySet().stream().filter(e->e.getValue().is(block)).findFirst().orElseThrow().getKey();
		var oldTable=level.getBlockState(table);
		var oldStation=level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(table,Blocks.CRAFTING_TABLE.defaultBlockState());
			level.setBlockAndUpdate(pos,block.defaultBlockState());
			var furnace=(AbstractFurnaceBlockEntity)level.getBlockEntity(pos);
			var fire=glass?id("glass"):id("iron_ingot_from_"+(blast?"blasting":"smelting")+"_raw_iron");
			var root=test==Route.SMELT || test==Route.FULL_BURN ? fire : id(glass?"glass_pane":"iron_trapdoor");
			var policy=ProductionPolicy.EMPTY;
			for (var key:List.of(fire,root,id("raw_iron"))) {
				var product=ProductionRecipe.lookup(level.getServer(),key);
				policy=policy.recipe(key,new ProductionPolicy.Rule(ProductionPolicy.id(product.result())));
			}
			var job=ProductionRecipe.lookup(level.getServer(),root).job(test==Route.FULL_BURN?8:1);
			if (test==Route.STOCK) {
				policy=policy.recipe(root,new ProductionPolicy.Rule(root,ProductionPolicy.STOCK,1,1,0,List.of()));
				job=new CabinAutomationState.Job(job.room(),root,job.tool(),1,1,0,true,root);
			}
			var state=CabinAutomationState.EMPTY.install("craft").install("smelt").policy(policy).jobs(List.of(job));
			var raw=glass?new ItemStack(Items.SAND,6):new ItemStack(Items.RAW_IRON_BLOCK);
			var coal=new ItemStack(Items.COAL);
			var start=new CabinStorageState(true,1,List.of(raw,coal)).withAutomation(state);
			var locked=start.withAutomation(state.reserves(Map.of(id("coal"),1)));
			var blocked=ProductionQueue.advance(level,with(cabin,locked),20);
			h.assertTrue(blocked.count(raw)==raw.getCount() && blocked.automation().craft().isEmpty()
				&& furnace.isEmpty(),"A later fuel shortage never spends the first craft");
			boolean lava=test==Route.LAVA;
			if (lava) {
				var tank=new CabinStorageState(true,1,List.of(raw,new ItemStack(Items.BUCKET)))
					.withAutomation(state.install(LiquidStorage.BOOK));
				start=LiquidStorage.change(tank,LiquidStorage.find(new ItemStack(Items.LAVA_BUCKET)),1,false);
				var full=start;
				while (full.used()<full.capacity()) full=RoomJobs.put(full,new ItemStack(Items.STONE,64));
				var preview=ProductionQueue.preview(level,with(cabin,full),full,job);
				h.assertTrue(preview.status()==ProductionQueue.Status.FULL && furnace.isEmpty()
					&& full.liquids().used()==3,"Reserve space for the returned bucket before unpacking");
			}
			var trial=CraftReservation.prepare(level,cabin,start,job,ProductionQueue.plan(level,cabin,start,job));
			h.assertTrue(trial.status()==ProductionQueue.Status.READY,"Mixed plan should be feasible: "+trial.status());
			var plan=trial.storage().automation().craft().orElseThrow();
			h.assertTrue(plan.mixed() && plan.describe(state).contains(blast?"blast":"furnace")
				&& (lava?start.liquids().used()==3:start.count(coal)==1) && furnace.isEmpty(),"Preview has no station or storage side effects");
			if (test==Route.ROUND_TRIP) {
				var step=plan.current();
				var changed=new CraftReservation.Step(step.recipe(),step.choices(),Optional.empty(),
					Optional.of(new ItemStack(Items.DIAMOND)));
				h.assertTrue(changed.produce(level,changed.debit(plan.pool()))==null,"Reject a changed crafting output");
			}
			var storage=ProductionQueue.advance(level,with(cabin,start),20);
			h.assertTrue(storage.used()==0 && storage.automation().craft().isPresent(),"Hide all reserved materials");
			for (int i=0;i<12 && furnace.isEmpty();i++) storage=ProductionQueue.advance(level,with(cabin,storage),20);
			h.assertTrue(furnace.getItem(1).is(lava?Items.LAVA_BUCKET:Items.COAL),"A physical station receives reserved fuel");
			storage=ProductionQueue.advance(level,with(cabin,storage),20);
			var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			var tag=CabinStorageState.CODEC.encodeStart(ops,storage).getOrThrow();
			storage=CabinStorageState.CODEC.parse(ops,tag).getOrThrow();
			h.assertTrue(storage.automation().jobs().getFirst().batch().isPresent(),"Firing survives reload");
			if (test==Route.CANCEL) {
				var cancelled=storage.automation().jobs(List.of());
				FurnaceProduction.detachCancelled(level,with(cabin,storage),cancelled);
				storage=storage.withAutomation(cancelled);
				h.assertTrue(storage.count(new ItemStack(Items.RAW_IRON))==8 && storage.count(raw)==0
					&& storage.count(coal)==0 && furnace.getItem(0).is(Items.RAW_IRON)
					&& ((FurnaceWork)furnace).cabinBatch()==null,"Refund only unspent materials");
			} else {
				if (test==Route.TAKE) {
					for (int i=0;i<180;i++) AbstractFurnaceBlockEntity.serverTick(level,pos,furnace.getBlockState(),furnace);
					h.assertTrue(furnace.removeItem(2,1).is(Items.IRON_INGOT),"Take real intermediate");
				}
				for (int i=0;i<95;i++) {
					if (test==Route.FULL_BURN) for (int tick=0;tick<20;tick++)
						AbstractFurnaceBlockEntity.serverTick(level,pos,furnace.getBlockState(),furnace);
					storage=ProductionQueue.advance(level,with(cabin,storage),20);
				}
				if (test==Route.STOCK) h.assertTrue(storage.automation().policy().recipes().get(root).completed()==1,"Credit only the root batch");
				h.assertTrue(storage.automation().craft().isEmpty() && storage.automation().jobs().isEmpty(),
					"Finish the order once: "+storage.automation().jobs());
				if (lava) h.assertTrue(storage.liquids().used()==0 && storage.count(new ItemStack(Items.BUCKET))==1,
					"Use one tank bucket and return exactly one empty bucket");
				int left=switch(test) { case SMELT,TAKE->8; case GLASS->0; case FULL_BURN->1; default->5; };
				h.assertTrue(storage.count(new ItemStack(Items.RAW_IRON))==left && storage.count(coal)==0
					&& storage.count(new ItemStack(Items.IRON_INGOT))==(test==Route.FULL_BURN?8:test==Route.SMELT?1:0)
					&& storage.count(new ItemStack(Items.IRON_TRAPDOOR))==(test==Route.ROUND_TRIP || test==Route.STOCK || lava?1:0)
					&& storage.count(new ItemStack(Items.GLASS_PANE))==(glass?16:0),"Publish only actual results and byproducts");
			}
		} finally {
			level.setBlockAndUpdate(pos,oldStation);
			level.setBlockAndUpdate(table,oldTable);
		}
		h.succeed();
	}
}
