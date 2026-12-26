package dev.portablepocketcabin;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.BrewingStandMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import java.util.*;

import static dev.portablepocketcabin.BrewingPlans.*;
import static dev.portablepocketcabin.CabinAutomationState.Job;

/** A batch lives entirely in a real stand. The queue remembers only its mark and expected step. */
final class BrewingProduction {
	static boolean stock(CabinAutomationState state) {
		return state.policy().brewing().slots().values().stream().anyMatch(Slot::stock);
	}
	static Job order(Identifier key,int count,boolean stock) {
		return new Job(ROOM,key,Identifier.withDefaultNamespace("brewing_stand"),1,count,0,stock,key);
	}
	static void restock(ServerLevel level,CabinStorageState storage,List<Job> jobs) {
		if (!stock(storage.automation())) return;
		of(storage).slots().forEach((key,slot) -> {
			var route = BrewingRecipes.of(level).routes.get(key);
			if (!slot.stock() || !slot.matches(route) || jobs.stream().anyMatch(j -> j.recipe().equals(key))) return;
			int n = storage.count(route.output());
			if (n < slot.min()) jobs.add(order(key,slot.max()-n,true));
		});
	}
	static CabinStorageState demand(ServerLevel level,CabinStorageState storage,List<ItemStack> wanted,
		List<ItemStack> inventory,Set<Integer> locked) {
		var state = storage.automation();
		var jobs = new ArrayList<>(state.jobs());
		for (var entry : of(storage).slots().entrySet()) {
			var key = entry.getKey();
			var route = BrewingRecipes.of(level).routes.get(key);
			if (!entry.getValue().matches(route) || jobs.stream().anyMatch(j -> j.recipe().equals(key))
				|| state.policy().locks().getOrDefault(ProductionPolicy.id(route.output()),0)==ProductionPolicy.PROTECTED) continue;
			int need = 0;
			for (int i=0; i<41; i++) if (!locked.contains(i) && inventory.get(i).isEmpty()
				&& ItemStack.isSameItemSameComponents(wanted.get(i),route.output())) need++;
			if (need>0 && CabinAutomation.available(storage,route.output(),true)==0) jobs.add(order(key,need,false));
		}
		if (jobs.size()==state.jobs().size()) return storage;
		if (state.jobs().isEmpty()) state=state.policy(state.policy().checked(level.getServer().overworld().getGameTime()));
		return storage.withAutomation(state.jobs(jobs));
	}

	// Only the exact vanilla sample is eligible. Keep explicit protections and reserves even for potions.
	static int available(CabinStorageState storage,ItemStack sample) {
		var state = storage.automation();
		var id = ProductionPolicy.id(sample);
		return state.policy().locks().containsKey(id) ? 0 : Math.max(0,storage.count(sample)-state.reserves().getOrDefault(id,0));
	}
	static CabinStorageState pledge(CabinStorageState storage,BrewingRecipes.Route route) {
		var plans = of(storage);
		if (plans.slots().containsKey(route.key()) || plans.slots().size()>=plans.capacity()
			|| available(storage,route.output())<3) return null;
		var items = new ArrayList<ItemStack>();
		for (int i=0;i<3;i++) {
			var transfer = storage.withdraw(route.output(),1);
			storage = transfer.state();
			items.add(transfer.moved());
		}
		return plans.change(route.key(),new Slot(items,false,false,3,12)).apply(storage);
	}
	static CabinStorageState refund(CabinStorageState storage,Identifier key) {
		var plans = of(storage);
		if (!plans.slots().containsKey(key) || storage.automation().jobs().stream().anyMatch(j -> j.recipe().equals(key))) return null;
		for (var item : plans.slots().get(key).deposit()) {
			storage = RoomJobs.put(storage,item);
			if (storage == null) return null;
		}
		return plans.change(key,null).apply(storage);
	}
	static boolean open(ServerLevel level,BrewingStandBlockEntity stand) {
		return level.players().stream().anyMatch(p -> p.containerMenu instanceof BrewingStandMenu menu && menu.getSlot(0).container==stand);
	}
	static BrewingStandBlockEntity find(ServerLevel level,CabinRecord cabin,Job job) {
		for (var pos : CabinBrewing.stands(cabin,cabin.upgrades().brewing().level())) {
			if (!level.isLoaded(pos) || !(level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand)) continue;
			var work = (BrewingWork)stand;
			if (job.batch().isPresent() ? job.batch().get().equals(work.cabinBatch()) :
				work.cabinBatch()==null && work.cabinTime()==0 && stand.isEmpty() && !open(level,stand)) return stand;
		}
		return null;
	}
	static int index(BrewingRecipes.Route route,Job job) {
		if (job.batch().isEmpty()) return 0;
		for (int i=0;i<route.steps().size();i++)
			if (BrewingRecipes.key(route.steps().get(i).output()).equals(job.step())) return i;
		return 0;
	}
	record Update(CabinStorageState storage,Job job,String status) {}

	static Update advance(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job,int ticks) {
		var slot = of(storage).slots().get(job.recipe());
		var route = BrewingRecipes.of(level).routes.get(job.recipe());
		if (slot==null || !slot.matches(route) || !CabinBrewing.installed(cabin)
			|| !storage.automation().unlocked().contains(BOOK)) return new Update(storage,job,"Brewing unavailable");
		if (job.stock() && job.batch().isEmpty()) {
			int deficit = slot.max()-storage.count(route.output());
			if (!slot.stock() || deficit<=0) return new Update(storage,null,"Stocked");
			job = job.progress(deficit,0);
		}
		var stand = find(level,cabin,job);
		if (stand == null) {
			if (job.batch().isPresent() && CabinBrewing.stands(cabin,cabin.upgrades().brewing().level()).stream().allMatch(level::isLoaded))
				return new Update(storage,null,"Stand removed");
			return new Update(storage,job,"Waiting for a free stand");
		}
		if (open(level,stand)) return new Update(storage,job,"Stand in use");
		var work = (BrewingWork)stand;
		var pos = stand.getBlockPos();
		int index = index(route,job);
		var step = route.steps().get(index);
		boolean start = job.batch().isEmpty();
		int n = start ? slot.exact() ? Math.min(3,job.remaining()) : 3 : job.level();
		if (!start) {
			boolean finished = work.cabinTime()==0 && stand.getItem(3).isEmpty();
			if (step.reagent().is(Items.DRAGON_BREATH) && stand.getItem(3).is(Items.GLASS_BOTTLE)) finished=true;
			boolean valid = stand.getItem(4).isEmpty() && (finished || work.cabinTime()>0 && ItemStack.matches(stand.getItem(3),step.reagent()));
			for (int i=0;i<3;i++) valid &= ItemStack.matches(stand.getItem(i),i>=n ? ItemStack.EMPTY : finished ? step.output() : step.input());
			if (!valid) {
				if (ticks>0) work.cabinBatch(null);
				return new Update(storage,null,"Stand taken over");
			}
			if (!finished) {
				// Credit only time not already ticked by the physical block. Never advance an altered stand.
				int target = Math.min(400,job.elapsed()+ticks);
				if (ticks>0) {
					for (int missing=work.cabinTime()-(400-target); missing>0; missing--)
						BrewingStandBlockEntity.serverTick(level,pos,stand.getBlockState(),stand);
					stand.setChanged();
				}
				Job running = job.firing(job.step(),target,work.cabinBatch());
				if (work.cabinTime()>0 || ticks==0) return new Update(storage,running,"Brewing step " + (index+1));
				return advance(level,cabin,storage,running,1);
			}
			if (index+1==route.steps().size()) {
				var result = storage;
				for (int i=0;i<n;i++) result = RoomJobs.put(result,stand.getItem(i));
				if (!stand.getItem(3).isEmpty()) result = RoomJobs.put(result,stand.getItem(3));
				if (result==null) return new Update(storage,job,"Storage full");
				if (ticks>0) {
					stand.clearContent();
					work.cabinBatch(null);
				}
				int remaining = job.remaining()-n;
				return new Update(result,remaining>0 ? job.progress(remaining,0) : null,"Ready to collect");
			}
			step = route.steps().get(++index);
		}

		var paid = storage;
		if (start) {
			var water = BrewingRecipes.water();
			var glass = new ItemStack(Items.GLASS_BOTTLE);
			for (int i=0;i<n;i++) {
				if (available(paid,water)>0) paid = paid.withdraw(water,1).state();
				else {
					var liquid = LiquidStorage.supply(paid,water);
					if (liquid!=null) paid = liquid;
					else if (available(paid,glass)>0 && level.getBlockState(CabinBrewing.basin(cabin)).is(Blocks.WATER_CAULDRON))
						paid = paid.withdraw(glass,1).state();
					else return new Update(storage,job,"Need water or glass bottles");
				}
			}
		}
		var powder = new ItemStack(Items.BLAZE_POWDER);
		boolean fuel = work.cabinFuel()==0;
		if (fuel) {
			if (available(paid,powder)==0) return new Update(storage,job,"Need blaze powder fuel");
			paid = paid.withdraw(powder,1).state();
		}
		if (available(paid,step.reagent())==0)
			return new Update(storage,job,"Need " + step.reagent().getHoverName().getString());
		paid = paid.withdraw(step.reagent(),1).state();
		if (start) {
			var trial = RoomJobs.put(paid,route.output().copyWithCount(n));
			if (route.output().is(Items.LINGERING_POTION)) trial = RoomJobs.put(trial,new ItemStack(Items.GLASS_BOTTLE));
			if (trial==null) return new Update(storage,job,"Storage full");
		}
		if (ticks==0) return new Update(storage,job,"Ready");
		var token = job.batch().orElseGet(UUID::randomUUID);
		if (start) for (int i=0;i<n;i++) stand.setItem(i,step.input().copy());
		if (fuel) stand.setItem(4,powder);
		stand.setItem(3,step.reagent().copy());
		work.cabinBatch(token);
		BrewingStandBlockEntity.serverTick(level,pos,stand.getBlockState(),stand);
		var running = new Job(ROOM,job.recipe(),job.tool(),n,job.remaining(),0,job.stock(),
			BrewingRecipes.key(step.output()),Optional.of(token));
		return new Update(paid,running,"Brewing step " + (index+1));
	}
}
