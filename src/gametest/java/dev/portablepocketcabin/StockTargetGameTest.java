package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.UUID;

import static dev.portablepocketcabin.ProductionPolicy.*;

public final class StockTargetGameTest {
	private static CabinRecord with(CabinRecord cabin,CabinStorageState storage) {
		return CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage));
	}

	@GameTest
	public void ambiguousStockWaitsForOwnerAndKeepsCommittedBatch(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),699,CabinLifecycle.PACKED);
		cabin=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withCrafting(new CabinCraftingState(true,1)));
		var table=CabinCrafting.stations(cabin,1).keySet().iterator().next();
		var before=level.getBlockState(table);
		try {
			level.setBlockAndUpdate(table,Blocks.CRAFTING_TABLE.defaultBlockState());
			var stick=Identifier.withDefaultNamespace("stick");
			var oak=Identifier.withDefaultNamespace("oak_planks");
			var birch=Identifier.withDefaultNamespace("birch_planks");
			var target=new Rule(stick).targets(STOCK,4,16);
			var log=new ItemStack(Items.OAK_LOG);
			var other=new ItemStack(Items.BIRCH_LOG);
			for (var first : List.of(oak,birch)) {
				var second=first.equals(oak)?birch:oak;
				var policy=ProductionPolicy.EMPTY.recipe(stick,target)
					.recipe(first,new Rule(first)).recipe(second,new Rule(second));
				var stock=new CabinStorageState(true,1,first.equals(oak)?List.of(log,other):List.of(other,log))
					.withAutomation(CabinAutomationState.EMPTY.install("craft").policy(policy));
				var waiting=ProductionQueue.advance(level,with(cabin,stock),20);
				var order=waiting.automation().jobs().getFirst();
				h.assertTrue(ProductionQueue.preview(level,cabin,waiting,order).status()==ProductionQueue.Status.AMBIGUOUS
					&& waiting.count(log)==1 && waiting.count(other)==1 && waiting.automation().craft().isEmpty(),
					"Equally viable plank recipes keep both logs untouched regardless of order");
				var chosen=target.preferences(PREFER,List.of(oak));
				policy=policy.recipe(stick,chosen);
				waiting=waiting.withAutomation(waiting.automation().policy(policy));
				var working=ProductionQueue.advance(level,with(cabin,waiting),20);
				h.assertTrue(working.count(log)==0 && working.count(other)==1 && working.automation().craft().isPresent(),
					"Owner preference resolves tie and reserves only oak");
				// Stop future restocks during this batch. The current commitment survives the edit and restart.
				policy=policy.recipe(stick,chosen.targets(DEMAND,1,1));
				working=working.withAutomation(working.automation().policy(policy));
				var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
				var saved=CabinStorageState.CODEC.encodeStart(ops,working).getOrThrow();
				var done=CabinStorageState.CODEC.parse(ops,saved).getOrThrow();
				for (int i=0;i<4;i++) done=ProductionQueue.advance(level,with(cabin,done),100);
				h.assertTrue(done.count(new ItemStack(Items.STICK))==4 && done.count(new ItemStack(Items.OAK_PLANKS))==2
					&& done.automation().policy().recipes().get(stick).completed()==1
					&& done.count(other)==1 && done.automation().jobs().isEmpty() && done.automation().craft().isEmpty(),
					"Changing the target preserves the reserved batch without funding another");
			}
		} finally { level.setBlockAndUpdate(table,before); }
		h.succeed();
	}
}
