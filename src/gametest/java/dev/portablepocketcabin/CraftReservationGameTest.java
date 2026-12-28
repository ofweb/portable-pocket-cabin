package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

import java.util.*;

public final class CraftReservationGameTest {
	private static CabinRecord with(CabinRecord cabin,CabinStorageState storage) {
		return CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage));
	}
	@GameTest
	public void craftingEscrowSurvivesEditsReloadAndCancellation(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),698,CabinLifecycle.PACKED);
		cabin=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withCrafting(new CabinCraftingState(true,1)));
		var table=CabinCrafting.stations(cabin,1).keySet().iterator().next();
		var before=level.getBlockState(table);
		try {
			level.setBlockAndUpdate(table,Blocks.CRAFTING_TABLE.defaultBlockState());
			var sticks=Identifier.withDefaultNamespace("stick");
			var planks=Identifier.withDefaultNamespace("oak_planks");
			var logs=Identifier.withDefaultNamespace("oak_log");
			var policy=ProductionPolicy.EMPTY.recipe(sticks,new ProductionPolicy.Rule(sticks)).recipe(planks,new ProductionPolicy.Rule(planks));
			var order=ProductionRecipe.lookup(level.getServer(),sticks).job(2);
			var state=CabinAutomationState.EMPTY.install("craft").policy(policy).jobs(List.of(order));
			var log=new ItemStack(Items.OAK_LOG);
			var start=new CabinStorageState(true,1,List.of(log)).withAutomation(state);
			var protectedStock=start.withAutomation(state.reserves(Map.of(logs,1)));
			var blocked=ProductionQueue.advance(level,with(cabin,protectedStock),20);
			h.assertTrue(blocked.count(log)==1 && blocked.automation().craft().isEmpty(),"Do not reserve protected ingredients");
			var held=ProductionQueue.advance(level,with(cabin,start),20);
			h.assertTrue(held.automation().craft().orElseThrow().steps().size()==3 && held.capacity()==53
				&& held.withdraw(log,1).moved().isEmpty() && held.used()==0,"Commit an entire two-batch chain before processing");
			held=held.withAutomation(held.automation().reserves(Map.of(logs,100)));
			for (int i=0;i<53;i++) held=held.deposit(new ItemStack(Items.STONE,64),64).state();
			h.assertTrue(held.deposit(new ItemStack(Items.DIRT),1).moved().isEmpty(),"Protect refund and output capacity");
			var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			var loaded=CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,held).getOrThrow()).getOrThrow();
			var interrupted=ProductionQueue.advance(level,with(cabin,loaded),80);
			h.assertTrue(interrupted.automation().craft().orElseThrow().index()==1,"Resume a partly completed step");
			var cancelled=interrupted.withAutomation(interrupted.automation().jobs(List.of()));
			h.assertTrue(cancelled.count(log)==1 && cancelled.capacity()==54 && cancelled.automation().craft().isEmpty()
				&& cancelled.count(new ItemStack(Items.OAK_PLANKS))==0,"Cancel after an intermediate without leaking it");
			var done=ProductionQueue.advance(level,with(cabin,interrupted),100);
			h.assertTrue(done.count(new ItemStack(Items.STICK))==0,"No partial products before the order completes");
			done=ProductionQueue.advance(level,with(cabin,done),100);
			done=ProductionQueue.advance(level,with(cabin,done),100);
			h.assertTrue(done.count(new ItemStack(Items.STICK))==8 && done.count(log)==0 && done.used()==54
				&& done.automation().jobs().isEmpty() && done.automation().craft().isEmpty(),"Publish once despite a later reserve change");
		} finally { level.setBlockAndUpdate(table,before); }
		h.succeed();
	}
}
