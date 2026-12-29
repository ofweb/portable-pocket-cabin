package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.List;
import java.util.UUID;
import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.ProductionQueue.*;

final class FurnaceProduction {
	record Load(ItemStack input, ItemStack fuel) {}
	record Update(CabinStorageState storage, Job job, boolean completed) {}

	static Plan prepare(ServerLevel level, BlockPos pos, ProductionRecipe product, RoomJobs.Inputs paid,Integer forecastHeat) {
		var storage = paid.storage();
		var furnace = (FurnaceWork) level.getBlockEntity(pos);
		var recipe = (AbstractCookingRecipe) product.recipe();
		// Vanilla decrements existing heat before cooking each tick.
		int heat = forecastHeat == null ? furnace.cabinHeat() : forecastHeat;
		int needed = recipe.cookingTime() - Math.max(0, heat-1);
		var fuel = ItemStack.EMPTY;
		if (needed > 0) {
			for (var item : List.of(Items.COAL, Items.CHARCOAL, Items.STICK, Items.BLAZE_ROD)) {
				var sample = new ItemStack(item);
				int burn = level.fuelValues().burnDuration(sample) / (recipe instanceof BlastingRecipe ? 2 : 1);
				if (burn <= 0) continue;
				int count = Math.ceilDiv(needed,burn);
				if (count > sample.getMaxStackSize() || CabinAutomation.available(storage,sample) < count) continue;
				var transfer = storage.withdraw(sample,count);
				fuel = transfer.moved();
				storage = transfer.state();
				break;
			}
			if (fuel.isEmpty()) {
				var lava = new ItemStack(Items.LAVA_BUCKET);
				int burn = level.fuelValues().burnDuration(lava) / (recipe instanceof BlastingRecipe ? 2 : 1);
				var paidLava = burn >= needed ? LiquidStorage.supply(storage, lava) : null;
				if (paidLava == null) return new Plan(Status.FUEL);
				storage = paidLava;
				fuel = lava;
			}
		}
		if (RoomJobs.put(storage,product.result()) == null) return new Plan(Status.FULL);
		return new Plan(Status.READY,product,pos,storage,ItemStack.EMPTY,new Load(paid.choices().getFirst(),fuel));
	}

	static Job start(ServerLevel level, Plan plan, Job job) {
		var furnace = (AbstractFurnaceBlockEntity) level.getBlockEntity(plan.station());
		var token = UUID.randomUUID();
		furnace.setItem(0,plan.load().input().copy());
		furnace.setItem(1,plan.load().fuel().copy());
		((FurnaceWork) furnace).cabinBatch(token);
		return job.firing(plan.recipe().key(),0,token);
	}

	static AbstractFurnaceBlockEntity find(ServerLevel level,CabinRecord cabin,Job job) {
		for (var pos : CabinSmelting.stations(cabin,cabin.upgrades().smelting().level()).keySet()) {
			if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity f
				&& job.batch().orElseThrow().equals(((FurnaceWork)f).cabinBatch())) return f;
		}
		return null;
	}

	// Cancel after persisting the queue change. Leave fuel, input, XP and the eventual
	// output in the vanilla furnace. An unloaded furnace has no matching order on reload.
	static void detachCancelled(ServerLevel level, CabinRecord before, CabinAutomationState after) {
		for (var job : before.upgrades().storage().automation().jobs()) {
			if (job.batch().isEmpty() || after.jobs().stream().anyMatch(j -> j.batch().equals(job.batch()))) continue;
			var furnace = find(level,before,job);
			if (furnace != null) ((FurnaceWork) furnace).cabinBatch(null);
		}
	}

	static Update advance(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job,int ticks) {
		return advance(level,cabin,storage,job,ticks,true);
	}

	static Update advance(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job,int ticks,boolean collectBucket) {
		var furnace = find(level,cabin,job);
		var product = ProductionRecipe.lookup(level.getServer(),job.step());
		if (furnace == null && CabinSmelting.stations(cabin,cabin.upgrades().smelting().level())
			.keySet().stream().anyMatch(pos -> !level.isLoaded(pos))) return new Update(storage,job,false);
		if (furnace == null || product == null) return new Update(storage,job.step(job.recipe(),0),false);
		var work = (FurnaceWork) furnace;
		var pos = furnace.getBlockPos();
		if (!work.cabinFinished()) {
			var input = furnace.getItem(0);
			if (input.getCount()!=1 || !product.inputs().getFirst().test(input) || !CabinStation.ordinary(input)
				|| !furnace.getItem(2).isEmpty() || (work.cabinHeat()<=1 && furnace.getItem(1).isEmpty())) {
				work.cabinBatch(null);
				return new Update(storage,job.step(job.recipe(),0),false);
			}
			// Live vanilla ticks already advanced the arrow. Replay only the missing part of this slice.
			int missing = Math.min(ticks,job.elapsed()+ticks-work.cabinProgress());
			for (int i=0; i<missing && !work.cabinFinished(); i++)
				AbstractFurnaceBlockEntity.serverTick(level,pos,furnace.getBlockState(),furnace);
			furnace.setChanged();
			if (!work.cabinFinished())
				return new Update(storage,job.firing(job.step(),Math.min(job.elapsed()+ticks,work.cabinProgress()),work.cabinBatch()),false);
		}
		// A player can take the result while inspecting the station. Never synthesize a replacement.
		var output = furnace.getItem(2);
		if (!output.isEmpty()) {
			if (!ItemStack.matches(output,product.result())) return new Update(storage,job,false);
			var deposited = RoomJobs.put(storage,output.copy());
			if (deposited == null) return new Update(storage,job,false);
			furnace.removeItem(2,output.getCount());
			storage = deposited;
		}
		// Vanilla leaves the real bucket in the fuel slot. A player may already have taken it.
		if (collectBucket && ItemStack.matches(furnace.getItem(1), new ItemStack(Items.BUCKET))) {
			var returned = RoomJobs.put(storage, furnace.getItem(1).copy());
			if (returned != null) {
				furnace.removeItem(1,1);
				storage = returned;
			}
		}
		furnace.setChanged();
		int left = job.remaining() - (job.recipe().equals(job.step()) ? 1 : 0);
		return new Update(storage,left > 0 ? job.progress(left,0) : null,true);
	}
}
