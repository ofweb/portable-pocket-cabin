package dev.portablepocketcabin;

import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import java.util.*;

import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.KitchenPlans.*;
import static dev.portablepocketcabin.ProductionPolicy.*;

/** One kitchen job owns at most one loaded workstation. Intermediates go through ordinary cabin stock. */
final class KitchenProduction {
	record Update(CabinStorageState storage,Job job,String status) {}
	record Step(Identifier key,CookingRecipe recipe,RoomJobs.Inputs inputs,String reason) {
		Step(String reason) { this(null,null,null,reason); }
	}
	final ServerLevel level;
	final CabinRecord cabin;
	final CabinStorageState storage;
	final KitchenPlans plans;
	final KitchenRecipes recipes;
	private int budget=64;

	KitchenProduction(ServerLevel level,CabinRecord cabin,CabinStorageState storage) {
		this.level=level;
		this.cabin=cabin;
		this.storage=storage;
		plans=storage.automation().policy().kitchen();
		recipes=KitchenRecipes.of(level.getServer());
	}
	static boolean active(CabinAutomationState state) {
		var plans=state.policy().kitchen();
		return plans.slots().values().stream().anyMatch(s -> s.rule().mode()==STOCK)
			|| plans.animals().values().stream().anyMatch(Animal::enabled);
	}
	static Job order(Identifier key,int count,boolean stock) {
		return new Job(KITCHEN,key,Identifier.withDefaultNamespace("air"),1,count,0,stock,key);
	}
	static void restock(ServerLevel level,CabinStorageState storage,List<Job> jobs) {
		var state=storage.automation();
		if (!active(state)) return;
		var plans=state.policy().kitchen();
		if (state.unlocked().contains(KITCHEN)) plans.slots().forEach((key,slot) -> {
			var rule=slot.rule();
			if (rule.mode()!=STOCK || jobs.stream().anyMatch(j -> j.room().equals(KITCHEN) && j.recipe().equals(key))) return;
			var recipe=KitchenRecipes.of(level.getServer()).get(key);
			if (recipe==null) return;
			var output=recipe.result().create();
			int have=KitchenSeasoning.count(storage,recipe);
			if (have<rule.min()) jobs.add(order(key,Math.ceilDiv(rule.max()-have,output.getCount()),true));
		});
		if (state.unlocked().contains(BUTCHERY) && plans.butcher()>0) plans.animals().forEach((key,rule) -> {
			if (!rule.enabled() || jobs.stream().anyMatch(j -> j.room().equals(BUTCHERY) && j.recipe().equals(key))) return;
			var data=CarcassData.all().get(key);
			if (data!=null && ButcherProduction.choose(storage,data,rule,plans.butcher())!=null)
				jobs.add(new Job(BUTCHERY,key,Identifier.withDefaultNamespace("air"),1,1,0));
		});
	}
	Update waitFor(Job job,String reason) { return new Update(storage,job,reason); }
	Update done(Job job,CabinStorageState result) {
		int left=job.remaining()-(job.room().equals(BUTCHERY) || job.recipe().equals(job.step()) ? 1 : 0);
		return new Update(result,left>0 ? job.progress(left,0) : null,"Finished");
	}
	Update advance(Job job,boolean commit) {
		if (!CabinKitchen.installed(cabin) || !storage.automation().unlocked().contains(job.room()))
			return waitFor(job,"Install the room and book");
		if (job.room().equals(BUTCHERY)) return ButcherProduction.advance(this,job,commit);
		var slot=plans.slots().get(job.recipe());
		var recipe=recipes.get(job.recipe());
		if (recipe==null || slot==null || !slot.covers(recipe.result().create()) || recipes.complexity(job.recipe()).tier()>plans.tier())
			return waitFor(job,"Check tier and deposit");
		if (job.batch().isPresent()) return KitchenStation.resume(this,job,recipes.get(job.step()),commit);
		if (KitchenSeasoning.finishing(recipe) && !slot.season()) return waitFor(job,"Enable seasoning for this finish");
		if (job.stock()) {
			int deficit=slot.rule().max()-KitchenSeasoning.count(storage,recipe);
			if (slot.rule().mode()!=STOCK || deficit<=0) return waitFor(null,"Target reached");
			job=job.progress(Math.ceilDiv(deficit,recipe.result().count()),0);
		}
		var step=plan(job.recipe(),slot.rule(),new HashSet<>());
		if (step.reason!=null) return waitFor(job,step.reason);
		return KitchenStation.start(this,job,step,commit);
	}

	Step plan(Identifier key,Rule rule,Set<Identifier> path) {
		if (--budget<0 || path.size()>=24 || !path.add(key)) return new Step("Circular or excessive preparation");
		var recipe=recipes.get(key);
		if (recipe==null) return new Step("Unknown recipe");
		var demands=CookbookAvailability.demands(recipe);
		var pool=RoomJobs.pool(storage);
		// Plain water is the only component-bearing ingredient allowed in the kitchen.
		var state=storage.automation();
		for (var stack : storage.entries()) if (CookingAllocation.waterBottle(stack) && !state.policy().locks().containsKey(id(stack))) {
			stack.shrink(state.reserves().getOrDefault(id(stack),0));
			if (!stack.isEmpty()) pool.add(stack);
		}
		// Containers inserted into physical slots must be real and removable. Keep the
		// source identity through preference sorting so reservations cannot be bypassed.
		var liquids = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<ItemStack,Boolean>());
		for (var sample : LiquidStorage.choices(storage)) {
			if (demands.stream().noneMatch(d -> d.ingredient().test(sample))) continue;
			liquids.add(sample);
			pool.add(sample);
		}
		pool.sort(Comparator.comparing(rule::preferred).reversed());
		for (int n=0;n<demands.size();n++) {
			var need=demands.get(n);
			var items=need.ingredient().items().map(it -> it.value()).sorted(Comparator.comparing(
				(Item item) -> rule.preferred(new ItemStack(item))).reversed()).toList();
			if (rule.preference()==ONLY) {
				var selected=items.stream().filter(it -> rule.preferred(new ItemStack(it))).toList();
				if (!selected.isEmpty()) {
					items=selected;
					demands.set(n,new CookingRecipe.Counted(Ingredient.of(items.stream()),need.count()));
				}
			}
			if (CookingAllocation.allocate(demands.subList(0,n+1),pool).isPresent()) continue;
			String name=items.isEmpty() ? "ingredient" : new ItemStack(items.getFirst()).getHoverName().getString();
			Step blocked=null;
			if (n<recipe.ingredients().size()) for (var item : items) {
				if (storage.automation().policy().locks().containsKey(id(new ItemStack(item)))) continue;
				for (var child : recipes.forItem(item)) {
					// A counter finish consumes the very dish we are trying to source.
					if (KitchenSeasoning.finishing(recipes.get(child))) continue;
					var slot=plans.slots().get(child);
					boolean automatic=slot!=null && slot.covers(recipes.get(child).result().create()) && recipes.complexity(child).tier()<=plans.tier();
					if (!automatic && !recipes.simple(child) && !KitchenRecipes.finish(recipe,recipes.get(child))) {
						if (blocked==null) blocked=new Step("Supply or enable "+name);
						continue;
					}
					var next=plan(child,automatic ? slot.rule() : rule,new HashSet<>(path));
					if (next.reason==null) return next;
					blocked=next;
					if (budget<=0) break;
				}
			}
			return blocked!=null ? blocked : new Step("Missing or reserved "+name);
		}
		var paid=RoomJobs.allocate(storage,demands,pool,liquids);
		return paid==null ? new Step("Check ingredients") : new Step(key,recipe,paid,null);
	}
}
