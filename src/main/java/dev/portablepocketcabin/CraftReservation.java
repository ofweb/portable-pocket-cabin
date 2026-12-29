package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.*;

import java.util.*;

import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.ProductionQueue.*;

/** One exclusive chain per cabin. Pure crafting keeps its original refund.
 * Mixed orders hold the actual outstanding stock after each station handoff. */
record CraftReservation(Identifier recipe, boolean stock, List<Step> steps, int index,
                        List<ItemStack> inputs, List<ItemStack> outputs, int peak) {
	private static final int LIMIT = 128;
	record Fire(ItemStack result, int ticks, boolean blast) {
		static final Codec<Fire> CODEC = RecordCodecBuilder.create(i -> i.group(
			ItemStack.CODEC.fieldOf("result").forGetter(Fire::result),
			Codec.intRange(1,Integer.MAX_VALUE).fieldOf("ticks").forGetter(Fire::ticks),
			Codec.BOOL.fieldOf("blast").forGetter(Fire::blast)
		).apply(i,Fire::new));
		Fire { result=result.copy(); }
		@Override public ItemStack result() { return result.copy(); }
	}
	// A furnace step stores the input followed by the fuel, if heat alone won't suffice.
	record Step(Identifier recipe, List<ItemStack> choices, Optional<Fire> fire, Optional<ItemStack> craftResult) {
		static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("recipe").forGetter(Step::recipe),
			ItemStack.CODEC.listOf(1,9).fieldOf("choices").forGetter(Step::choices),
			Fire.CODEC.optionalFieldOf("fire").forGetter(Step::fire),
			ItemStack.CODEC.optionalFieldOf("craft_result").forGetter(Step::craftResult)
		).apply(i,Step::new));
		Step { choices=copies(choices); craftResult=craftResult.map(ItemStack::copy); }
		@Override public Optional<ItemStack> craftResult() { return craftResult.map(ItemStack::copy); }
		ItemStack fuel() { return choices.size()==2 ? choices.get(1).copy() : ItemStack.EMPTY; }
		String station() { return fire.map(f -> f.blast ? "blast" : "furnace").orElse("craft"); }
		CabinStorageState debit(CabinStorageState pool) {
			for (var item : choices) {
				var debit=pool.withdraw(item,item.getCount());
				if (debit.moved().getCount()!=item.getCount()) return null;
				pool=debit.state();
			}
			return pool;
		}
		CabinStorageState produce(ServerLevel level,CabinStorageState paid) {
			if (paid==null) return null;
			if (fire.isPresent()) {
				var next=RoomJobs.put(paid,fire.get().result());
				return next!=null && fuel().is(Items.LAVA_BUCKET) ? RoomJobs.put(next,new ItemStack(Items.BUCKET)) : next;
			}
			var p=ProductionRecipe.lookup(level.getServer(),recipe);
			return p!=null && p.recipe() instanceof CraftingRecipe craft && choices.size()==p.inputs().size()
				&& craftResult.map(expected -> ItemStack.matches(expected,p.result())).orElse(true)
				? RoomJobs.craft(level,craft,new RoomJobs.Inputs(paid,choices())) : null;
		}
		@Override public List<ItemStack> choices() { return copies(choices); }
	}
	static final Codec<CraftReservation> CODEC = RecordCodecBuilder.create(i -> i.group(
		Identifier.CODEC.fieldOf("recipe").forGetter(CraftReservation::recipe),
		Codec.BOOL.fieldOf("stock").forGetter(CraftReservation::stock),
		Step.CODEC.listOf(1,LIMIT).fieldOf("steps").forGetter(CraftReservation::steps),
		Codec.intRange(0,LIMIT-1).fieldOf("index").forGetter(CraftReservation::index),
		StoredStacks.CODEC.fieldOf("inputs").forGetter(CraftReservation::inputs),
		StoredStacks.CODEC.fieldOf("outputs").forGetter(CraftReservation::outputs),
		Codec.intRange(0,1728).optionalFieldOf("peak",0).forGetter(CraftReservation::peak)
	).apply(i,CraftReservation::new));

	CraftReservation {
		steps=List.copyOf(steps);
		inputs=copies(inputs);
		outputs=copies(outputs);
		if (index<0 || index>=steps.size() || (peak==0 && inputs.isEmpty()) || outputs.isEmpty()) throw new IllegalArgumentException("Invalid crafting hold");
	}
	private static List<ItemStack> copies(List<ItemStack> stacks) { return stacks.stream().map(ItemStack::copy).toList(); }
	@Override public List<ItemStack> inputs() { return copies(inputs); }
	@Override public List<ItemStack> outputs() { return copies(outputs); }
	int slots() { return Math.max(peak,Math.max(inputs.size(),outputs.size())); }
	boolean mixed() { return peak>0; }
	String room() { return steps.getLast().fire.isPresent() ? "smelt" : "craft"; }
	boolean owns(Job job) { return job.room().equals(room()) && job.recipe().equals(recipe) && job.stock()==stock; }
	Step current() { return steps.get(index); }
	int batches() { return (int)steps.stream().filter(s -> s.recipe().equals(recipe)).count(); }
	String describe(CabinAutomationState state) {
		var chain=new LinkedHashMap<Identifier,Integer>();
		int ticks=0;
		var route=new StringJoiner(" → ");
		String previous="";
		for (var step : steps) {
			chain.merge(step.recipe(),1,Integer::sum);
			ticks+=step.fire.map(Fire::ticks).orElse(100);
			if (!previous.equals(step.station())) route.add(step.station());
			previous=step.station();
		}
		return route+" • Held "+inputs+" • Reserves "+state.reserves()+" • Steps "+chain
			+" • Outputs and returns "+outputs+" • "+slots()+" slots • "+Math.ceilDiv(ticks,20)+"s work";
	}
	CraftReservation advance() { return new CraftReservation(recipe,stock,steps,index+1,inputs,outputs,peak); }

	CabinStorageState pool() { return new CabinStorageState(true,6,inputs); }
	CraftReservation checkpoint(CabinStorageState pool,int next) {
		return new CraftReservation(recipe,stock,steps,next,pool.stacks(),outputs,peak);
	}

	CabinStorageState release(CabinStorageState storage,boolean complete) {
		for (var stack : complete ? outputs : inputs) storage=Objects.requireNonNull(RoomJobs.put(storage,stack));
		return storage;
	}

	// Re-run the exact chosen grids before publishing, including container returns.
	// A changed datapack cannot turn a saved preview into free items.
	boolean valid(ServerLevel level,ProductionPolicy policy) {
		var scratch=new CabinStorageState(true,6,inputs);
		for (var step : steps) {
			var p=ProductionRecipe.lookup(level.getServer(),step.recipe());
			if (p==null || !(p.recipe() instanceof CraftingRecipe craft) || p.inputs().size()!=step.choices.size()
					|| (!p.enabled(policy) && (!step.recipe().equals(recipe) || policy.recipes().containsKey(recipe)))) return false;
			for (var choice : step.choices) {
				var debit=scratch.withdraw(choice,choice.getCount());
				if (debit.moved().getCount()!=choice.getCount()) return false;
				scratch=debit.state();
			}
			scratch=RoomJobs.craft(level,craft,new RoomJobs.Inputs(scratch,step.choices()));
			if (scratch==null) return false;
		}
		for (var item : outputs) {
			var debit=scratch.withdraw(item,item.getCount());
			if (debit.moved().getCount()!=item.getCount()) return false;
			scratch=debit.state();
		}
		return scratch.used()==0;
	}

	// A stock trigger reserves one final batch at a time so withdrawals and target
	// edits can affect the next batch without changing already committed work.
	record Trial(Status status,CabinStorageState storage,ItemStack missing) {
		Trial(Status status) { this(status,null,ItemStack.EMPTY); }
	}
	static Trial prepare(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Job job,Plan first) {
		if (storage.automation().craft().isPresent()) return new Trial(Status.BUSY);
		var steps=new ArrayList<Step>();
		var held=new CabinStorageState(true,6,List.of());
		var staged=new CabinStorageState(true,6,List.of());
		var free=storage;
		var plan=first;
		var heat=new HashMap<BlockPos,Integer>();
		// Existing heat also decays while earlier table steps run.
		for (var pos : CabinSmelting.stations(cabin,cabin.upgrades().smelting().level()).keySet()) {
			if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof FurnaceWork furnace)
				heat.put(pos,furnace.cabinHeat());
		}
		boolean mixed=false;
		int remaining=job.stock() ? 1 : job.remaining();
		while (true) {
			if (!plan.ready()) return new Trial(plan.status(),null,plan.missing());
			if (steps.size()>=LIMIT) return new Trial(Status.CYCLE);
			Step step;
			if (plan.load()!=null) {
				mixed=true;
				var fuel=plan.load().fuel();
				var recipe=(AbstractCookingRecipe)plan.recipe().recipe();
				var fire=new Fire(plan.recipe().result(),recipe.cookingTime(),recipe instanceof BlastingRecipe);
				var choices=new ArrayList<ItemStack>();
				choices.add(plan.load().input());
				if (!fuel.isEmpty()) choices.add(fuel);
				step=new Step(plan.recipe().key(),choices,Optional.of(fire),Optional.empty());
				int available=heat.computeIfAbsent(plan.station(),pos -> ((FurnaceWork)level.getBlockEntity(pos)).cabinHeat());
				// The ignition tick cooks without decrementing the new burn.
				if (!fuel.isEmpty()) available=Math.max(1,available)+fuel.getCount()*(level.fuelValues().burnDuration(fuel)/(fire.blast ? 2 : 1));
				heat.put(plan.station(),available);
				heat.replaceAll((pos,ticks) -> Math.max(0,ticks-fire.ticks));
			} else {
				step=new Step(plan.recipe().key(),plan.choices(),Optional.empty(),Optional.of(plan.recipe().result()));
				// A table operation takes five slices. Starting the next physical
				// load takes one more scheduler slice after the last table step.
				int spent=steps.isEmpty() || steps.getLast().fire.isPresent() ? 120 : 100;
				heat.replaceAll((pos,ticks) -> Math.max(0,ticks-spent));
			}
			for (var input : step.choices) {
				if (step.fire.isPresent() && input.is(Items.LAVA_BUCKET)) {
					free=LiquidStorage.supply(free,input);
					if (free==null) return new Trial(Status.FUEL);
					held=RoomJobs.put(held,input);
					continue;
				}
				var debit=staged.withdraw(input,input.getCount());
				staged=debit.state();
				int n=input.getCount()-debit.moved().getCount();
				if (n==0) continue;
				var original=free.withdraw(input,n);
				if (original.moved().getCount()!=n) return new Trial(Status.INPUT);
				free=original.state();
				held=RoomJobs.put(held,original.moved());
			}
			staged=step.produce(level,staged);
			if (staged==null) return new Trial(Status.RECIPE);
			steps.add(step);
			if (plan.recipe().key().equals(job.recipe()) && --remaining==0) break;
			var simulation=plan.result();
			if (step.fire.isPresent()) {
				simulation=RoomJobs.put(simulation,step.fire.get().result());
				if (simulation!=null && step.fuel().is(Items.LAVA_BUCKET)) simulation=RoomJobs.put(simulation,new ItemStack(Items.BUCKET));
				if (simulation==null) return new Trial(Status.FULL);
			}
			plan=ProductionQueue.plan(level,cabin,simulation,job,heat);
		}
		var products=staged;
		if (held.entries().stream().allMatch(item -> products.count(item)>=item.getCount())) return new Trial(Status.CYCLE);
		// Include every cancellation point, even when intermediates occupy more
		// slots than either the initial ingredients or final outputs.
		int peak=0;
		if (mixed) {
			var pool=held;
			peak=pool.used();
			for (var step : steps) {
				pool=step.produce(level,step.debit(pool));
				if (pool==null) return new Trial(Status.RECIPE);
				peak=Math.max(peak,pool.used());
			}
		}
		var hold=new CraftReservation(job.recipe(),job.stock(),steps,0,held.stacks(),staged.stacks(),peak);
		if (free.used()+hold.slots()>free.capacity()) return new Trial(Status.FULL);
		var state=free.automation();
		if (state.jobs().stream().noneMatch(hold::owns)) {
			var jobs=new ArrayList<>(state.jobs());
			jobs.add(job);
			state=state.jobs(jobs);
		}
		return new Trial(Status.READY,free.withAutomation(state.craft(Optional.of(hold))),ItemStack.EMPTY);
	}
}
