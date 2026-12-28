package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;

import java.util.*;

import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.ProductionQueue.*;

/**
 * A single crafting table queue owns one hold. Inputs leave accessible storage
 * before work begins. Intermediates are simulated only, so cancellation can always
 * restore the original inputs. Reserve whole slots for the larger of either outcome.
 */
record CraftReservation(Identifier recipe, boolean stock, List<Step> steps, int index,
                        List<ItemStack> inputs, List<ItemStack> outputs) {
	private static final int LIMIT = 128;
	record Step(Identifier recipe, List<ItemStack> choices) {
		static final Codec<Step> CODEC = RecordCodecBuilder.create(i -> i.group(
			Identifier.CODEC.fieldOf("recipe").forGetter(Step::recipe),
			ItemStack.CODEC.listOf(1,9).fieldOf("choices").forGetter(Step::choices)
		).apply(i,Step::new));
		Step { choices=copies(choices); }
		@Override public List<ItemStack> choices() { return copies(choices); }
	}
	static final Codec<CraftReservation> CODEC = RecordCodecBuilder.create(i -> i.group(
		Identifier.CODEC.fieldOf("recipe").forGetter(CraftReservation::recipe),
		Codec.BOOL.fieldOf("stock").forGetter(CraftReservation::stock),
		Step.CODEC.listOf(1,LIMIT).fieldOf("steps").forGetter(CraftReservation::steps),
		Codec.intRange(0,LIMIT-1).fieldOf("index").forGetter(CraftReservation::index),
		StoredStacks.CODEC.fieldOf("inputs").forGetter(CraftReservation::inputs),
		StoredStacks.CODEC.fieldOf("outputs").forGetter(CraftReservation::outputs)
	).apply(i,CraftReservation::new));

	CraftReservation {
		steps=List.copyOf(steps);
		inputs=copies(inputs);
		outputs=copies(outputs);
		if (index<0 || index>=steps.size() || inputs.isEmpty() || outputs.isEmpty()) throw new IllegalArgumentException("Invalid crafting hold");
	}
	private static List<ItemStack> copies(List<ItemStack> stacks) { return stacks.stream().map(ItemStack::copy).toList(); }
	@Override public List<ItemStack> inputs() { return copies(inputs); }
	@Override public List<ItemStack> outputs() { return copies(outputs); }
	int slots() { return Math.max(inputs.size(),outputs.size()); }
	boolean owns(Job job) { return job.room().equals("craft") && job.recipe().equals(recipe) && job.stock()==stock; }
	Step current() { return steps.get(index); }
	int batches() { return (int)steps.stream().filter(s -> s.recipe().equals(recipe)).count(); }
	String describe(CabinAutomationState state) {
		var chain=new LinkedHashMap<Identifier,Integer>();
		for (var step : steps) chain.merge(step.recipe(),1,Integer::sum);
		return "Inputs "+inputs+" • Reserves "+state.reserves()+" • Steps "+chain
			+" • Outputs and returns "+outputs+" • "+slots()+" slots • "+steps.size()*5+"s";
	}
	CraftReservation advance() { return new CraftReservation(recipe,stock,steps,index+1,inputs,outputs); }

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
		var steps=new ArrayList<Step>();
		var held=new CabinStorageState(true,6,List.of());
		var staged=new CabinStorageState(true,6,List.of());
		var free=storage;
		var plan=first;
		int remaining=job.stock() ? 1 : job.remaining();
		while (true) {
			if (!plan.ready()) return new Trial(plan.status(),null,plan.missing());
			if (steps.size()>=LIMIT) return new Trial(Status.CYCLE);
			// A real furnace must run in its own inventory. Finish the preceding
			// craft segment first and plan the rest after the furnace returns.
			if (plan.load()!=null && !steps.isEmpty()) break;
			if (!(plan.recipe().recipe() instanceof CraftingRecipe craft)) return new Trial(Status.STATION);
			for (var input : plan.choices()) {
				var debit=staged.withdraw(input,input.getCount());
				staged=debit.state();
				int n=input.getCount()-debit.moved().getCount();
				if (n==0) continue;
				var original=free.withdraw(input,n);
				if (original.moved().getCount()!=n) return new Trial(Status.INPUT);
				free=original.state();
				held=RoomJobs.put(held,original.moved());
			}
			staged=RoomJobs.craft(level,craft,new RoomJobs.Inputs(staged,plan.choices()));
			if (staged==null) return new Trial(Status.RECIPE);
			steps.add(new Step(plan.recipe().key(),plan.choices()));
			if (plan.recipe().key().equals(job.recipe()) && --remaining==0) break;
			plan=ProductionQueue.plan(level,cabin,plan.result(),job);
		}
		var products=staged;
		if (held.entries().stream().allMatch(item -> products.count(item)>=item.getCount())) return new Trial(Status.CYCLE);
		var hold=new CraftReservation(job.recipe(),job.stock(),steps,0,held.stacks(),staged.stacks());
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
