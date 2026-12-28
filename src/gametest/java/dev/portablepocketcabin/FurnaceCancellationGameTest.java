package dev.portablepocketcabin;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

import java.util.List;
import java.util.UUID;

public final class FurnaceCancellationGameTest {
	private static CabinRecord with(CabinRecord cabin,CabinStorageState storage) {
		return CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage));
	}

	@GameTest
	public void cancelWhileBurningLeavesRealItemsForPlayer(GameTestHelper h) {
		fire(h,true);
	}

	@GameTest
	public void automaticCollectionRetainsVanillaExperience(GameTestHelper h) {
		fire(h,false);
	}

	private static void fire(GameTestHelper h,boolean cancel) {
		var level = h.getLevel();
		var cabin = new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),cancel ? 9531 : 9532,CabinLifecycle.PACKED);
		cabin = CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withSmelting(new CabinSmeltingState(true,1)));
		var pos = CabinSmelting.stations(cabin,1).keySet().iterator().next();
		var before = level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
			var recipe = Identifier.withDefaultNamespace("iron_ingot_from_smelting_raw_iron");
			var ingot = new ItemStack(Items.IRON_INGOT);
			var rule = new ProductionPolicy.Rule(ProductionPolicy.id(ingot)).targets(ProductionPolicy.STOCK,1,1);
			var policy = ProductionPolicy.EMPTY.recipe(recipe,rule);
			var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.RAW_IRON,2),new ItemStack(Items.COAL)))
				.withAutomation(CabinAutomationState.EMPTY.install("smelt").policy(policy));
			storage = RoomJobs.tick(level,with(cabin,storage));
			storage = RoomJobs.tick(level,with(cabin,storage));
			var active = with(cabin,storage);
			var job = storage.automation().jobs().getFirst();
			var furnace = FurnaceProduction.find(level,active,job);
			var work = (FurnaceWork) furnace;
			h.assertTrue(work.cabinHeat()>0 && work.cabinProgress()>0 && furnace.getItem(1).isEmpty(),
				"Fuel has already been consumed");
			h.assertTrue(!CabinAutomation.ready(level.getServer(),active),"Packed worker cannot start another batch");
			if (cancel) {
				var stopped = CabinAutomation.cancel(storage.automation(),job);
				storage = storage.withAutomation(stopped);
				FurnaceProduction.detachCancelled(level,active,stopped);
				h.assertTrue(work.cabinBatch()==null && furnace.getItem(0).is(Items.RAW_IRON)
					&& stopped.policy().recipes().get(recipe).mode()==ProductionPolicy.DEMAND,
					"Cancellation hands over the running furnace and stops automatic restocking");
			}
			var ops = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			var saved = CabinStorageState.CODEC.encodeStart(ops,storage).getOrThrow();
			var restored = CabinStorageState.CODEC.parse(ops,saved).getOrThrow();
			for (int i=0;i<200;i++) AbstractFurnaceBlockEntity.serverTick(level,pos,furnace.getBlockState(),furnace);
			var result = RoomJobs.tick(level,with(cabin,restored));
			result = RoomJobs.tick(level,with(cabin,result));
			h.assertTrue(result.automation().jobs().isEmpty() && result.count(new ItemStack(Items.RAW_IRON))==1
				&& result.count(new ItemStack(Items.COAL))==0,"No second order, refunded fuel or duplicated ore");
			h.assertTrue(result.count(ingot)==(cancel ? 0 : 1)
				&& (cancel ? ItemStack.matches(furnace.getItem(2),ingot) : furnace.getItem(2).isEmpty()),
				"Exactly one output in the expected inventory");
			if (cancel) furnace.removeItem(2,1);
			var experience = furnace.saveWithFullMetadata(level.registryAccess()).getCompoundOrEmpty("RecipesUsed");
			h.assertTrue(experience.getIntOr(recipe.toString(),0)==1,"Manual collection retains one smelt of XP credit");
			furnace.awardUsedRecipesAndPopExperience(FakePlayer.get(level));
			h.assertTrue(furnace.saveWithFullMetadata(level.registryAccess()).getCompoundOrEmpty("RecipesUsed").isEmpty(),
				"Vanilla manual claim spends XP credit once");
		} finally {
			level.setBlockAndUpdate(pos,before);
		}
		h.succeed();
	}
}
