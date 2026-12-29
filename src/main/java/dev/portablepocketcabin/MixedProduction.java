package dev.portablepocketcabin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.AbstractCookingRecipe;
import net.minecraft.world.item.crafting.BlastingRecipe;
import net.minecraft.world.item.crafting.SingleRecipeInput;

import java.util.Optional;

import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.ProductionQueue.*;

/** Walk the reserved route. The station owns a firing input until its real output is collected. */
final class MixedProduction {
	record Update(CabinStorageState storage, Job job) {}

	static Plan preview(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job,CraftReservation hold) {
		var step=hold.current();
		var product=ProductionRecipe.lookup(level.getServer(),step.recipe());
		if (product==null) return new Plan(Status.RECIPE);
		var state=storage.automation();
		if (!RoomJobs.installed(cabin,product.room()) || !state.unlocked().contains(product.room()))
			return new Plan(Status.LOCKED);
		if (!product.enabled(state.policy()) && (!step.recipe().equals(job.recipe())
			|| state.policy().recipes().containsKey(job.recipe()))) return new Plan(Status.RECIPE);
		var pos=ProductionQueue.station(level,cabin,product);
		if (pos==null) return new Plan(Status.STATION);
		var paid=step.debit(hold.pool());
		if (paid==null) return new Plan(Status.INPUT);
		if (step.fire().isEmpty()) {
			var result=step.produce(level,paid);
			if (result==null || result.used()>hold.peak()) return new Plan(Status.RECIPE);
			return new Plan(Status.READY,product,pos,result,ItemStack.EMPTY);
		}
		var fire=step.fire().get();
		var input=step.choices().getFirst();
		if (!(product.recipe() instanceof AbstractCookingRecipe recipe)
			|| fire.blast()!=(recipe instanceof BlastingRecipe) || fire.ticks()!=recipe.cookingTime()
			|| !ItemStack.matches(fire.result(),product.result())
			|| !recipe.matches(new SingleRecipeInput(input),level)) return new Plan(Status.RECIPE);
		var fuel=step.fuel();
		int heat=((FurnaceWork)level.getBlockEntity(pos)).cabinHeat();
		int burn=level.fuelValues().burnDuration(fuel)/(fire.blast()?2:1);
		if (Math.max(0,heat-1)+burn*fuel.getCount()<fire.ticks()) return new Plan(Status.FUEL);
		return new Plan(Status.READY,product,pos,paid,ItemStack.EMPTY,new FurnaceProduction.Load(input,fuel));
	}

	static Update advance(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job,
	                      CraftReservation hold,int ticks) {
		var state=storage.automation();
		var step=hold.current();
		CabinStorageState pool;
		if (job.batch().isPresent()) {
			var fire=step.fire().orElseThrow();
			var result=fire.result();
			var before=hold.pool();
			var product=ProductionRecipe.lookup(level.getServer(),step.recipe());
			if (product==null || !ItemStack.matches(product.result(),result)) return new Update(storage,job);
			var update=FurnaceProduction.advance(level,cabin,before,job,ticks,step.fuel().is(Items.LAVA_BUCKET));
			if (!update.completed() && update.job().batch().isPresent()) return new Update(storage,update.job());
			pool=update.storage();
			// A player took the result or replaced the input. Stop the order and
			// release only items still in custody. Never reconstruct the furnace contents.
			if (!update.completed() || pool.count(result)-before.count(result)!=result.getCount()) {
				return finish(storage,job,hold,pool,false);
			}
		} else {
			var plan=preview(level,cabin,storage,job,hold);
			if (!plan.ready()) return new Update(storage,job);
			if (plan.load()!=null) {
				var pending=hold.checkpoint(plan.result(),hold.index());
				return new Update(storage.withAutomation(state.craft(Optional.of(pending))),
					FurnaceProduction.start(level,plan,job));
			}
			int elapsed=(job.step().equals(step.recipe()) ? job.elapsed() : 0)+ticks;
			if (elapsed<100) return new Update(storage,job.step(step.recipe(),elapsed));
			pool=plan.result();
		}
		if (hold.index()+1==hold.steps().size()) return finish(storage,job,hold,pool,true);
		var next=hold.checkpoint(pool,hold.index()+1);
		var saved=storage.withAutomation(state.craft(Optional.of(next)));
		var following=job.step(next.current().recipe(),0);
		// Refill on the collection tick so consecutive loads use the entire burn.
		if (step.fire().isPresent() && next.current().fire().isPresent())
			return advance(level,cabin,saved,following,next,0);
		return new Update(saved,following);
	}

	private static Update finish(CabinStorageState storage,Job job,CraftReservation hold,CabinStorageState pool,boolean done) {
		var state=storage.automation().craft(Optional.empty());
		if (!done && job.stock()) state=CabinAutomation.cancel(state,job);
		var released=storage.withAutomation(state);
		for (var stack:pool.stacks()) released=java.util.Objects.requireNonNull(RoomJobs.put(released,stack));
		if (done && job.stock()) released=completedStockBatch(released,job);
		int left=job.remaining()-hold.batches();
		return new Update(released,done && left>0 ? job.progress(left,0) : null);
	}
}
