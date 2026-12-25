package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.GearPlans.*;
import static dev.portablepocketcabin.ProductionPolicy.*;
import static dev.portablepocketcabin.ProductionQueue.*;

final class GearProduction {
	static boolean stock(CabinAutomationState state) {
		return state.unlocked().contains(ROOM) && state.policy().gear().templates().stream().anyMatch(t -> t.mode()==STOCK);
	}

	static void restock(ServerLevel level,CabinRecord cabin,CabinStorageState storage,List<Job> jobs) {
		if (!stock(storage.automation())) return;
		for (var template : storage.automation().policy().gear().templates()) {
			if (template.mode()!=STOCK || jobs.stream().anyMatch(j -> j.recipe().equals(template.key()))) continue;
			var output = template.result(cabin.upgrades().enchanting(),level.registryAccess());
			if (output.isEmpty()) continue;
			int n=storage.count(output);
			if (n<template.min()) jobs.add(template.order(template.max()-n,true));
		}
	}

	// Queue just the shortage on entry. An existing order covers repeated visits until it finishes.
	static CabinStorageState demand(ServerLevel level,CabinRecord cabin,CabinStorageState storage,List<ItemStack> wanted,
		List<ItemStack> inventory,Set<Integer> locked) {
		var state=storage.automation();
		if (!state.unlocked().contains(ROOM)) return storage;
		var jobs=new ArrayList<>(state.jobs());
		for (var template : state.policy().gear().templates()) {
			if (template.mode()==OFF || jobs.stream().anyMatch(j -> j.recipe().equals(template.key()))) continue;
			var result = template.result(cabin.upgrades().enchanting(),level.registryAccess());
			if (result.isEmpty() || state.policy().locks().getOrDefault(id(result),0)==PROTECTED) continue;
			int need=0;
			for (int i=0;i<41;i++) if (!locked.contains(i) && inventory.get(i).isEmpty()
				&& CabinLoadouts.matches(wanted.get(i),result)) need++;
			if (need>0 && CabinAutomation.available(storage,result,true)==0) {
				if (template.mode()==STOCK && storage.count(result)<template.min())
					jobs.add(template.order(template.max()-storage.count(result),true));
				else jobs.add(template.order(need,false));
			}
		}
		if (jobs.size()==state.jobs().size()) return storage;
		if (state.jobs().isEmpty()) state=state.policy(state.policy().checked(level.getServer().overworld().getGameTime()));
		return storage.withAutomation(state.jobs(jobs));
	}

	private static Plan missing(ItemStack stack) { return new Plan(Status.INPUT,null,null,null,stack); }

	static Plan plan(ServerLevel level,CabinRecord cabin,CabinStorageState storage,Template template) {
		var policy=storage.automation().policy();
		if (template==null || template.mode()==OFF) return new Plan(Status.RECIPE);
		var result=template.result(cabin.upgrades().enchanting(),level.registryAccess());
		if (result.isEmpty()) return new Plan(Status.RECIPE);
		var table=CabinEnchantmentLibrary.table(cabin);
		if (!level.isLoaded(table) || !level.getBlockState(table).is(Blocks.ENCHANTING_TABLE)) return new Plan(Status.STATION);
		if (level.players().stream().anyMatch(p -> p.containerMenu instanceof CabinEnchantingMenu menu && menu.uses(cabin.uuid())))
			return new Plan(Status.BUSY);
		var base=template.plain();
		if (policy.locks().containsKey(template.base())) return missing(base);
		var paid=storage;
		for (var material : List.of(Items.AMETHYST_SHARD,Items.LAPIS_LAZULI)) {
			int required = template.shards()*(material==Items.LAPIS_LAZULI ? 2 : 1);
			var sample = new ItemStack(material);
			if (CabinAutomation.available(storage,sample)<required) return missing(sample);
			while (required>0) {
				var transfer=paid.withdraw(sample,required);
				if (transfer.moved().isEmpty()) return missing(sample);
				required-=transfer.moved().getCount();
				paid=transfer.state();
			}
		}
		if (CabinAutomation.available(storage,base)==0) {
			// The production planner honors the crafting room book, learned recipes and input preferences.
			Plan blocked=null;
			for (var entry : policy.recipes().entrySet()) {
				if (entry.getValue().mode()==OFF || !entry.getValue().product().equals(template.base())) continue;
				var recipe=ProductionRecipe.lookup(level.getServer(),entry.getKey());
				if (recipe==null || !recipe.room().equals("craft") || !recipe.enabled(policy)
					|| !ItemStack.isSameItemSameComponents(base,recipe.result())) continue;
				var plan=ProductionQueue.plan(level,cabin,storage,recipe.job(1));
				if (plan.ready()) return plan;
				if (blocked==null) blocked=plan;
			}
			return blocked==null ? missing(base) : blocked;
		}
		var deposited=RoomJobs.put(paid.withdraw(base,1).state(),result);
		return deposited==null ? new Plan(Status.FULL) : new Plan(Status.READY,null,table,deposited,ItemStack.EMPTY);
	}

	static Template active(ServerLevel level,CabinRecord cabin) {
		var storage=cabin.upgrades().storage();
		for (var job : storage.automation().jobs()) {
			if (!job.room().equals(ROOM) || job.elapsed()<=0 || !job.recipe().equals(job.step())) continue;
			var template=storage.automation().policy().gear().find(job.recipe());
			var plan=plan(level,cabin,storage,template);
			if (plan.ready() && plan.recipe()==null) return template;
		}
		return null;
	}

	// A temporary, non-pickable view only. Work, payment and completion live in the registry.
	static void show(ServerLevel level,CabinRecord cabin) {
		if (level.players().isEmpty() || !cabin.upgrades().storage().automation().unlocked().contains(ROOM)) return;
		var table=CabinEnchantmentLibrary.table(cabin);
		if (level.players().stream().noneMatch(p -> p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(table))<1024)) return;
		var active=active(level,cabin);
		if (active==null) return;
		var view=level.getEntitiesOfClass(Preview.class,new net.minecraft.world.phys.AABB(table.above())).stream().findFirst().orElse(null);
		if (view==null) {
			view=new Preview(level,table);
			level.addFreshEntity(view);
		}
		view.getSlot(0).set(active.result(cabin.upgrades().enchanting(),level.registryAccess()));
		view.life=21;
		level.sendParticles(ParticleTypes.ENCHANT,table.getX()+.5,table.getY()+1.1,table.getZ()+.5,12,.6,.35,.6,.4);
	}

	private static final class Preview extends Display.ItemDisplay {
		private int life;
		Preview(ServerLevel level,BlockPos table) {
			super(EntityTypes.ITEM_DISPLAY,level);
			setPos(table.getX()+.5,table.getY()+1.55,table.getZ()+.5);
		}
		@Override public boolean shouldBeSaved() { return false; }
		@Override public void tick() {
			if (--life<=0) { discard(); return; }
			super.tick();
			setYRot(getYRot()+4);
		}
	}
}
