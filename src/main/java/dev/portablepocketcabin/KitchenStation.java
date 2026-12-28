package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Block;
import java.util.*;

import static dev.portablepocketcabin.CabinAutomationState.Job;
import static dev.portablepocketcabin.KitchenProduction.*;

/** Match the real station by its saved transfer id, even when an expansion moves the kitchen. */
final class KitchenStation {
	static boolean open(ServerLevel level,BlockPos pos) {
		return level.players().stream().anyMatch(p -> p.containerMenu instanceof CookingMenu m && m.pos().equals(pos));
	}
	static CookingStationBlockEntity find(KitchenProduction ctx,Block block,Job job) {
		return find(ctx,block,job,null);
	}
	private static CookingStationBlockEntity find(KitchenProduction ctx,Block block,Job job,CookingRecipe recipe) {
		CookingStationBlockEntity first=null;
		for (var pos : CabinKitchen.space(ctx.cabin).volume(ctx.cabin.cellIndex())) {
			if (!ctx.level.isLoaded(pos) || !CabinKitchen.contains(ctx.cabin,pos)
				|| !(ctx.level.getBlockEntity(pos) instanceof CookingStationBlockEntity station)) continue;
			if (job.batch().isPresent()) {
				if (job.batch().equals(station.lastTransfer())) return station;
			} else if (station.getBlockState().is(block) && station.isEmpty() && !open(ctx.level,pos)
				&& !(station instanceof ProcessStationBlockEntity p && p.covered())) {
				if (recipe==null) return station;
				if (recipe.requiresSushiMat() && !ctx.level.getBlockState(pos.above()).is(CookingBlocks.SUSHI_MAT)) continue;
				if (first==null) first=station;
				if (station instanceof CookingPotBlockEntity pot && (recipe.water()>0 && pot.oil()>0 || recipe.oil()>0 && pot.water()>0)) continue;
				if (recipe.sun().isPresent() && recipe.sun().get()!=SpotStationBlockEntity.openSky(ctx.level,pos)) continue;
				if (recipe.station().heated()) {
					var fire=heater(ctx.level,station);
					if (fire==null || !fire.isEmpty() || open(ctx.level,fire.getBlockPos())
						|| fire.heat().isPresent() && !fire.heat().equals(recipe.heat())) continue;
				}
				return station;
			}
		}
		return first;
	}
	static void notify(CookingStationBlockEntity station) {
		station.setChanged();
		if (station instanceof DisplayStationBlockEntity d) d.changedForClients();
	}
	private static FiredStationBlockEntity heater(ServerLevel level,CookingStationBlockEntity station) {
		if (station instanceof FiredStationBlockEntity fire) return fire;
		return level.getBlockEntity(station.getBlockPos().below()) instanceof StoveBlockEntity stove ? stove : null;
	}
	static int duration(CookingRecipe recipe) {
		return Math.max(20,recipe.station().worked() ? recipe.time()*20 : recipe.time());
	}
	private static int output(CookingStationBlockEntity station) {
		if (station instanceof CookingPotBlockEntity) return CookingPotBlockEntity.OUTPUT_SLOT;
		if (station instanceof OvenBlockEntity) return OvenBlockEntity.OUTPUT_SLOT;
		if (station instanceof ProcessStationBlockEntity p) return p.kind().outputSlot;
		return 0;
	}
	private static int progress(CookingStationBlockEntity station) {
		return switch(station) {
			case CookingPotBlockEntity p -> p.progress();
			case OvenBlockEntity o -> o.progress();
			case ProcessStationBlockEntity p -> p.progress();
			case SkilletBlockEntity s -> s.progress(0);
			case GrillBlockEntity g -> g.progress(0);
			case SpotStationBlockEntity s -> s.progress(0);
			case AebleskivePanBlockEntity a -> a.progress(0);
			default -> 0;
		};
	}
	static Update start(KitchenProduction ctx,Job job,Step step,boolean commit) {
		var recipe=step.recipe();
		var kind=recipe.station();
		var station=find(ctx,RoomJobs.station(kind),job,recipe);
		if (station==null && recipe.requiresSushiMat()) return ctx.waitFor(job,"Needs free prep counter with sushi mat");
		if (station==null) return ctx.waitFor(job,"Needs free "+kind.path().replace('_',' '));
		var level=ctx.level;
		var pos=station.getBlockPos();
		var paid=step.inputs().storage();
		var inputs=new ArrayList<>(step.inputs().choices());
		var container=recipe.container().isPresent() ? inputs.removeLast() : ItemStack.EMPTY;
		boolean sky=kind!=CookingStation.DRYING || SpotStationBlockEntity.openSky(level,pos);
		var sample=new CookingInput(inputs,container,recipe.water(),recipe.oil(),sky);
		if (inputs.size()>kind.ingredientSlots() || kind.find(level,sample).filter(h -> h.id().identifier().equals(step.key())).isEmpty())
			return ctx.waitFor(job,"Check recipe, stacks or sunlight");
		Item tool=switch(kind) {
			case CUTTING -> CookingItems.KITCHEN_KNIFE;
			case MIXING_BOWL -> CookingItems.SPOON;
			case MORTAR -> CookingItems.PESTLE;
			case AEBLESKIVE_PAN -> CookingItems.SKEWER;
			default -> null;
		};
		paid=KitchenTools.use(paid,tool,1);
		if (paid==null) return ctx.waitFor(job,"Needs "+new ItemStack(tool).getHoverName().getString());
		var pot=station instanceof CookingPotBlockEntity p ? p : null;
		var process=station instanceof ProcessStationBlockEntity p ? p : null;
		int oil=pot!=null ? pot.oil() : process!=null ? process.oil() : 0;
		boolean water=pot!=null && recipe.water()>pot.water();
		if (water) {
			if (oil>0) return ctx.waitFor(job,"Empty oil from pot");
			var bucket=new ItemStack(Items.WATER_BUCKET);
			var drawn = LiquidStorage.change(paid, LiquidStorage.find(bucket), -1, true);
			if (drawn != null) paid = drawn;
			else {
				if (CabinAutomation.available(paid,bucket)==0) return ctx.waitFor(job,"Needs water bucket");
				paid=RoomJobs.put(paid.withdraw(bucket,1).state(),new ItemStack(Items.BUCKET));
				if (paid==null) return ctx.waitFor(job,"No room for bucket");
			}
		}
		if (recipe.oil()>0 && pot!=null && pot.water()>0) return ctx.waitFor(job,"Empty water from pot");
		for (int i=oil;i<recipe.oil();i++) {
			var bottle=new ItemStack(CookingItems.SUNFLOWER_OIL);
			CabinStorageState drawn = null;
			if (paid.hasLiquids()) for (var vessel : LiquidStorage.vessels()) {
				if (paid.liquids().get(vessel).available() == 0) continue;
				var oilSample = vessel.filled();
				if (!oilSample.is(CookingItems.COOKING_OILS) && !oilSample.is(CookingItems.PUMPKIN_SEED_OIL)) continue;
				drawn = LiquidStorage.change(paid, vessel, -1, true);
				if (drawn != null) break;
			}
			if (drawn != null) {
				paid = drawn;
				continue;
			}
			if (CabinAutomation.available(paid,bottle)==0) bottle=new ItemStack(CookingItems.PUMPKIN_SEED_OIL);
			if (CabinAutomation.available(paid,bottle)==0) return ctx.waitFor(job,"Needs bottled cooking oil");
			paid=RoomJobs.put(paid.withdraw(bottle,1).state(),new ItemStack(Items.GLASS_BOTTLE));
			if (paid==null) return ctx.waitFor(job,"No room for bottle");
		}
		var fire=heater(level,station);
		int fuelSlot=station instanceof OvenBlockEntity ? OvenBlockEntity.FUEL_SLOT :
			station instanceof GrillBlockEntity ? GrillBlockEntity.FUEL_SLOT : StoveBlockEntity.FUEL_SLOT;
		var fuel=ItemStack.EMPTY;
		if (kind.heated()) {
			if (fire==null || !fire.isEmpty() || open(level,fire.getBlockPos()) || !CabinKitchen.contains(ctx.cabin,fire.getBlockPos()))
				return ctx.waitFor(job,"Needs a free stove");
			if (fire.heat().isPresent() && !fire.heat().equals(recipe.heat())) return ctx.waitFor(job,"Waiting for heat to clear");
			int need=recipe.time()-Math.max(0,fire.burner().litTime()-1);
			if (need>0) {
				for (var item : List.of(Items.COAL,Items.CHARCOAL,Items.STICK,Items.BLAZE_ROD,Items.COAL_BLOCK,Items.DRIED_KELP_BLOCK,Items.BAMBOO)) {
					var stack=new ItemStack(item);
					if (!CookingHeat.ofFuel(stack,level.fuelValues()).equals(recipe.heat())) continue;
					int n=Math.ceilDiv(need,level.fuelValues().burnDuration(stack));
					if (n>stack.getMaxStackSize() || CabinAutomation.available(paid,stack)<n) continue;
					var transfer=paid.withdraw(stack,n);
					paid=transfer.state();
					fuel=transfer.moved();
					break;
				}
				if (fuel.isEmpty()) return ctx.waitFor(job,"Needs "+recipe.heat().orElseThrow().getSerializedName()+" heat fuel");
			}
		}
		var rule=ctx.plans.slots().get(job.recipe());
		var seasoning=KitchenSeasoning.choose(paid,recipe,job.recipe().equals(step.key()) && rule!=null && rule.season());
		if (seasoning==null) return ctx.waitFor(job,"Storage full");
		if (KitchenSeasoning.finishing(recipe) && seasoning.spices().isEmpty())
			return ctx.waitFor(job,"Needs matching seasoning");
		paid=seasoning.storage();
		String status="Making "+recipe.result().create().getHoverName().getString();
		if (!commit) return ctx.waitFor(job,status);
		var slots=new ArrayList<>(station.contents());
		for (int i=0;i<inputs.size();i++) slots.set(i,inputs.get(i));
		if (!container.isEmpty()) slots.set(pot!=null ? CookingPotBlockEntity.CONTAINER_SLOT : process.kind().containerSlot,container);
		for (int i=0;i<seasoning.spices().size();i++)
			slots.set(CookingMenu.Kind.of(kind).seasoningSlots[i],seasoning.spices().get(i));
		var token=UUID.randomUUID();
		station.applyTransfer(token,slots);
		if (water) pot.fillWater();
		for (int i=oil;i<recipe.oil();i++) {
			if (pot!=null) pot.fillOil(); else process.fillOil();
		}
		if (!fuel.isEmpty()) fire.setItem(fuelSlot,fuel);
		notify(station);
		return new Update(paid,job.firing(step.key(),0,token),status);
	}

	static Update resume(KitchenProduction ctx,Job job,CookingRecipe recipe,boolean commit) {
		if (recipe==null) return ctx.waitFor(job,"Recipe unavailable");
		var station=find(ctx,null,job);
		if (station==null || !station.getBlockState().is(RoomJobs.station(recipe.station())))
			return ctx.waitFor(job,"Station moved or taken over. Cancel to reset.");
		var level=ctx.level;
		var pos=station.getBlockPos();
		if (open(level,pos)) return ctx.waitFor(job,"Station open");
		if (recipe.requiresSushiMat() && !level.getBlockState(pos.above()).is(CookingBlocks.SUSHI_MAT))
			return ctx.waitFor(job,"Replace the sushi mat on the prep counter");
		var target=recipe.result().create();
		var status="Making "+target.getHoverName().getString();
		if (station instanceof CuttingBoardBlockEntity) {
			if (!recipe.matches(CookingInput.of(List.of(station.getItem(0))),level) || station.getItem(0).getCount()!=1)
				return ctx.waitFor(null,"Cutting board changed");
			var after=RoomJobs.put(ctx.storage,target);
			for (var extra : recipe.remainders()) after=RoomJobs.put(after,extra.create());
			if (after==null) return ctx.waitFor(job,"Storage full");
			if (!commit) return ctx.waitFor(job,status);
			station.clearContent();
			notify(station);
			return ctx.done(job,after);
		}
		int slot=output(station);
		var result=station.getItem(slot);
		if (!KitchenSeasoning.matches(result,recipe)) {
			if (station.isEmpty()) return ctx.waitFor(null,"Station emptied");
			if (station instanceof ProcessStationBlockEntity p && p.covered()) return ctx.waitFor(job,"Counter covered");
			var fire=heater(level,station);
			if (recipe.station().heated() && (fire==null || open(level,fire.getBlockPos()))) return ctx.waitFor(job,"Check stove");
			if (!commit) return ctx.waitFor(job,status);
			// Live station ticks already paid for their progress. Only replay the missing part of the slice.
			int elapsed=job.elapsed()+20;
			if (station instanceof ProcessStationBlockEntity p && recipe.station().worked()) {
				if (!p.work(level)) return ctx.waitFor(job,"Check ingredients");
			} else {
				int missing=Math.clamp(elapsed-progress(station),0,20);
				if (station instanceof ProcessStationBlockEntity p && recipe.station().timeStation())
					p.process().tick(level,p,CookingInput.Liquid.NONE,Optional.empty(),missing);
				else if (station instanceof SpotStationBlockEntity s) s.automate(level,missing);
				else for (int i=0;i<missing && !KitchenSeasoning.matches(station.getItem(slot),recipe);i++) {
					if (recipe.station().heated() && fire instanceof StoveBlockEntity stove)
						StoveBlockEntity.serverTick(level,stove.getBlockPos(),stove.getBlockState(),stove);
					var state=station.getBlockState();
					switch (station) {
						case OvenBlockEntity o -> OvenBlockEntity.serverTick(level,pos,state,o);
						case SkilletBlockEntity s -> SkilletBlockEntity.serverTick(level,pos,state,s);
						case GrillBlockEntity g -> GrillBlockEntity.serverTick(level,pos,state,g);
						case CookingPotBlockEntity p -> CookingPotBlockEntity.serverTick(level,pos,state,p);
						case ProcessStationBlockEntity p -> ProcessStationBlockEntity.serverTick(level,pos,state,p);
						case AebleskivePanBlockEntity a -> { a.turn(); AebleskivePanBlockEntity.serverTick(level,pos,state,a); }
						default -> throw new IllegalStateException("Unsupported kitchen station");
					}
				}
			}
			station.setChanged();
			result=station.getItem(slot);
			if (!KitchenSeasoning.matches(result,recipe)) {
				int now=progress(station)*(recipe.station().worked() ? 20 : 1);
				if (now<=job.elapsed()) return ctx.waitFor(job,"Check station, heat and inputs");
				return ctx.waitFor(job.firing(job.step(),Math.min(elapsed,now),job.batch().orElseThrow()),status);
			}
		}
		var after=RoomJobs.put(ctx.storage,result);
		var extras=new ArrayList<Integer>();
		var menu=CookingMenu.Kind.of(recipe.station());
		if (menu!=null) for (int i : menu.byproductSlots) {
			if (i<0 || station.getItem(i).isEmpty()) continue;
			after=RoomJobs.put(after,station.getItem(i));
			extras.add(i);
		}
		if (after==null) return ctx.waitFor(job,"Storage full");
		if (!commit) return ctx.waitFor(job,"Ready to collect");
		station.setItem(slot,ItemStack.EMPTY);
		for (int i : extras) station.setItem(i,ItemStack.EMPTY);
		notify(station);
		return ctx.done(job,after);
	}
}
