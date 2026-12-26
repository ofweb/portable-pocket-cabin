package dev.portablepocketcabin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import java.util.*;

import static dev.portablepocketcabin.KitchenProduction.*;

/** Stages are individually recoverable. The hook and block hold the real carcass until it is processed. */
final class ButcherProduction {
	private static final Identifier CUT=PortablePocketCabin.id("butcher/cut"), DRESS=PortablePocketCabin.id("butcher/dress"),
		BLEED=PortablePocketCabin.id("butcher/bleed");
	record Action(Identifier step,ItemStack input) {}

	static boolean plain(ItemStack stack) {
		var sample=stack.copy();
		sample.remove(Butchery.CARCASS);
		sample.remove(Butchery.BUTCHERED);
		return CabinStation.ordinary(sample);
	}
	private static CabinStorageState collectBlood(CabinStorageState storage) {
		return LiquidStorage.change(storage, LiquidStorage.find(new ItemStack(Butchery.BLOOD)), 1, true);
	}
	static Action choose(CabinStorageState storage,CarcassData data,KitchenPlans.Animal rule,int tier) {
		var state=storage.automation();
		var dressed=data.dressed().orElse(data.carcass());
		var key=BuiltInRegistries.ITEM.getKey(dressed);
		int keep=Math.max(rule.keep(),state.reserves().getOrDefault(key,0));
		if (!state.policy().locks().containsKey(key)) {
			for (var stack : storage.stacks()) if (stack.is(dressed) && plain(stack) && (keep-=stack.getCount())<0)
				return new Action(CUT,stack.copyWithCount(1));
		}
		if (tier<2 || data.dressing()==CarcassData.Dressing.NONE) return null;
		key=BuiltInRegistries.ITEM.getKey(data.carcass());
		if (state.policy().locks().containsKey(key)) return null;
		keep=state.reserves().getOrDefault(key,0);
		Action fallback=null;
		for (var stack : storage.stacks()) {
			if (!stack.is(data.carcass()) || !plain(stack) || keep-- > 0) continue;
			var fresh=Butchery.state(stack);
			if (data.scald() && !fresh.scalded() && tier<3) continue;
			if (tier==4 && fresh.fresh() && rule.blood() && (collectBlood(storage) != null
				|| CabinAutomation.available(storage,new ItemStack(Items.GLASS_BOTTLE))>0))
				return new Action(BLEED,stack);
			if (data.scald() && !fresh.scalded()) {
				fallback=new Action(PortablePocketCabin.id("cooking/pot/scalded_"+key.getPath()),stack);
				continue;
			}
			return new Action(DRESS,stack);
		}
		return fallback;
	}

	static Update advance(KitchenProduction ctx,CabinAutomationState.Job job,boolean commit) {
		var data=CarcassData.all().get(job.recipe());
		var rule=ctx.plans.animal(job.recipe());
		if (data==null || !rule.enabled() || ctx.plans.butcher()==0) return ctx.waitFor(null,"Disabled");
		boolean running=job.batch().isPresent();
		var action=running ? null : choose(ctx.storage,data,rule,ctx.plans.butcher());
		if (!running && action==null) return ctx.waitFor(null,"Waiting for carcasses");
		var step=running ? job.step() : action.step();
		var paid=ctx.storage;
		if (!running) paid=paid.withdraw(action.input(),1).state();
		if (!step.equals(CUT) && !step.equals(BLEED) && !step.equals(DRESS)) {
			var raw=RoomJobs.recipe(ctx.level.getServer(),order(step,1,false));
			if (!(raw instanceof CookingRecipe recipe) || !recipe.technique().equals("scalding_carcass") || ctx.plans.butcher()<3)
				return ctx.waitFor(job,"No scalding recipe");
			if (running) return KitchenStation.resume(ctx,job,recipe,commit);
			return KitchenStation.start(ctx,job,new Step(step,recipe,new RoomJobs.Inputs(paid,List.of(action.input())),null),commit);
		}
		boolean cut=step.equals(CUT), blood=step.equals(BLEED);
		var station=KitchenStation.find(ctx,cut ? Butchery.BUTCHER_BLOCK : Butchery.HANGING_HOOK,job);
		if (station==null) return ctx.waitFor(job,cut ? "Needs free butcher block" : "Needs free hanging hook");
		var input=running ? station.getItem(0) : action.input();
		if (!input.is(cut ? data.dressed().orElse(data.carcass()) : data.carcass()) || input.getCount()!=1 || !plain(input))
			return ctx.waitFor(null,"Station changed");
		var outputs=new ArrayList<ItemStack>();
		Item tool=null;
		int uses=1;
		if (cut) {
			var steps=ButcherBlockBlockEntity.steps(data);
			int done=input.getOrDefault(Butchery.BUTCHERED,0);
			if (done>=steps.size()) return ctx.waitFor(null,"Already processed");
			uses=steps.size()-done;
			for (var parts : steps.subList(done,steps.size())) for (var part : parts) outputs.add(part.create());
			tool=data.dressing()==CarcassData.Dressing.NONE ? CookingItems.KITCHEN_KNIFE : Butchery.CLEAVER;
		} else if (blood) {
			if (ctx.plans.butcher()<4 || !Butchery.state(input).fresh()) return ctx.waitFor(null,"Already bled");
			var collected = collectBlood(paid);
			if (collected != null) paid = collected;
			else {
				var bottle=new ItemStack(Items.GLASS_BOTTLE);
				if (CabinAutomation.available(paid,bottle)<1) return ctx.waitFor(job,"Needs a bottle");
				paid=paid.withdraw(bottle,1).state();
			}
			var bled=input.copy();
			bled.set(Butchery.CARCASS,Butchery.state(input).withBled());
			outputs.add(bled);
			if (collected == null) outputs.add(new ItemStack(Butchery.BLOOD));
		} else {
			if (ctx.plans.butcher()<2 || data.scald() && !Butchery.state(input).scalded()) return ctx.waitFor(null,"Needs scalding");
			if (data.dressing()!=CarcassData.Dressing.PLUCK) tool=CookingItems.KITCHEN_KNIFE;
			data.dressed().ifPresent(it -> outputs.add(new ItemStack(it)));
			for (var yield : data.dressingGives()) outputs.add(yield.create());
			Butchery.state(input).fleece().ifPresent(color -> outputs.add(new ItemStack(BuiltInRegistries.ITEM.getValue(
				Identifier.withDefaultNamespace(color.getSerializedName()+"_wool")))));
		}
		var after=KitchenTools.use(paid,tool,uses);
		if (after==null) return ctx.waitFor(job,"Needs "+uses+" uses of "+new ItemStack(tool).getHoverName().getString());
		for (var stack : outputs) after=RoomJobs.put(after,stack);
		if (after==null) return ctx.waitFor(job,"No room for all parts");
		String status=cut ? "Cutting" : blood ? "Collecting blood" : "Dressing";
		if (!commit) return ctx.waitFor(job,status);
		if (!running) {
			var token=UUID.randomUUID();
			var slots=new ArrayList<>(station.contents());
			slots.set(0,input);
			station.applyTransfer(token,slots);
			KitchenStation.notify(station);
			return new Update(ctx.storage.withdraw(input,1).state(),job.firing(step,0,token),status);
		}
		if (job.elapsed()+20<uses*20) return ctx.waitFor(job.firing(step,job.elapsed()+20,job.batch().orElseThrow()),status);
		station.setItem(0,ItemStack.EMPTY);
		KitchenStation.notify(station);
		return ctx.done(job,after);
	}
}
