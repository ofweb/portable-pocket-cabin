package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.*;
import java.util.*;
import static dev.portablepocketcabin.AlchemicalGarden.*;

public final class AlchemyGameTest {
	private static void check(boolean ok,String message) {
		if (!ok) throw new IllegalStateException(message);
	}
	private static CabinStorageState store(List<ItemStack> items) {
		return new CabinStorageState(true,1,items).withAutomation(CabinAutomationState.EMPTY.install(BOOK).install(AUTO));
	}
	private static AlchemicalGarden garden(int tier) {
		return new AlchemicalGarden(tier,Collections.nCopies(capacity(tier),Plot.EMPTY),Map.of());
	}

	@GameTest public void setupAndTiers(GameTestHelper h) {
		var money=List.of(new ItemStack(Items.BLACKSTONE,40),new ItemStack(Items.AMETHYST_SHARD,20));
		check(EMPTY.upgrade(new CabinStorageState(true,1,money))==null,"Garden book required");
		var g=EMPTY;
		for(int n : List.of(2,4,6,9,12)) {
			g=g.upgrade(store(money)).garden();
			check(g.plots().size()==n,"Tier capacity");
		}
		check(g.upgrade(store(money))==null,"No sixth tier");
		var c=Culture.BLAZE;
		var s=store(c.setup.stream().map(Cost::stack).toList());
		var lock=ProductionPolicy.EMPTY.lock(ProductionPolicy.id(new ItemStack(Items.BLACKSTONE)),1);
		check(g.plant(s.withAutomation(s.automation().policy(lock)),0,c)==null,"Protected setup refused");
		check(garden(1).plant(s,0,c)==null,"Tier locked");
		var paid=g.plant(s,0,c);
		check(paid.storage().stacks().isEmpty(),"Exact setup");
		var other=paid.garden().plant(store(Culture.LUMINOUS.setup.stream().map(Cost::stack).toList()),0,Culture.LUMINOUS);
		check(other.garden().plant(other.storage(),0,c)!=null && other.garden().plant(other.storage(),1,c)==null,"Knowledge per pedestal");
		h.succeed();
	}

	@GameTest public void timedCultures(GameTestHelper h) {
		var random=h.getLevel().getRandom();
		for(var c : Culture.values()) {
			var g=garden(5).plant(store(c.setup.stream().map(Cost::stack).toList()),0,c).garden();
			var started=g.start(store(c.feed.stream().map(Cost::stack).toList()),0,0,random);
			var paid=started.storage();
			check(paid.count(new ItemStack(Items.BUCKET))==(c==Culture.LUMINOUS?0:1),"Return physical bucket");
			int end=c.duration();
			var growing=started.garden();
			var p=growing.plots().getFirst();
			check(p.stage(0)+1==p.stage(end/2) && p.stage(end/2)+1==p.stage(end),"Growth stages");
			check(growing.harvest(paid,0,end-1)==null && growing.start(paid,0,end,random)==null,"No early harvest or overwrite");
			check(growing.advance(paid,10L*end,random).garden().equals(growing),"Manual waits indefinitely");
			var taken=growing.harvest(paid,0,end);
			int amount=taken.storage().count(new ItemStack(c.output));
			check(amount>=c.min && amount<=c.max && taken.garden().harvest(taken.storage(),0,end)==null,"One vanilla harvest");
		}
		h.succeed();
	}

	@GameTest public void blockedHarvest(GameTestHelper h) {
		var random=h.getLevel().getRandom();
		var full=store(Collections.nCopies(54,new ItemStack(Items.STONE,64)));
		var g=garden(1).plot(0,new Plot(1,0,true,1,6));
		var blocked=g.advance(full,100000,random);
		check(blocked.storage()==full && blocked.garden().plots().getFirst().amount()==6,"Full storage retains paid harvest");
		var empty=store(List.of(new ItemStack(Items.NETHER_WART,32),new ItemStack(Items.BONE_MEAL,32)));
		var resumed=blocked.garden().advance(empty,200000,random);
		check(resumed.storage().count(new ItemStack(Items.GLOWSTONE_DUST))==6
			&& resumed.garden().plots().getFirst().end()==200000+Culture.LUMINOUS.duration(),"No repeat credit for blocked time");
		h.succeed();
	}

	@GameTest public void stockAndLava(GameTestHelper h) {
		var random=h.getLevel().getRandom();
		var c=Culture.BLAZE;
		var g=garden(2).target(c,new Target(2,6,false));
		for(int i=0;i<2;i++) g=g.plot(i,new Plot(2,1,true,0,0));
		var s=store(List.of(new ItemStack(Items.NETHER_WART,16)));
		var lava=LiquidStorage.find(new ItemStack(Items.LAVA_BUCKET));
		s=LiquidStorage.change(s.withAutomation(s.automation().install(LiquidStorage.BOOK)),lava,6,false);
		var locked=s.withLiquids(s.liquids().with(lava,new LiquidStorage.Tank(s.liquids().used(),true,true,0,0)));
		check(g.start(locked,0,0,random)==null,"Locked tank");
		var first=g.advance(s,0,random);
		var done=first.garden().advance(first.storage(),10L*c.duration(),random);
		check(done.storage().count(new ItemStack(c.output))==6 && done.storage().liquids().used()==3*lava.units()
			&& done.storage().count(new ItemStack(Items.NETHER_WART))==10,"Catch up to shared target, exact charges");
		var left=done.storage().withdraw(new ItemStack(c.output),4).state();
		check(done.garden().advance(left,12L*c.duration(),random).storage()==left,"Wait until below minimum");
		h.succeed();
	}
}
