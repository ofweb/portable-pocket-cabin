package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

public final class BrewingGameTest {
	static CabinRecord brewing() {
		var registry=new CabinRegistry();
		var owner=UUID.randomUUID();
		var cabin=registry.create(owner);
		var id=cabin.uuid();
		registry.beginDeployment(id,owner,new CabinExterior(Level.OVERWORLD,new BlockPos(0,100,0),Direction.NORTH));
		registry.markInteriorGenerated(id);
		registry.finishDeployment(id);
		cabin=registry.expandGeneralSpace(id,owner,3,5,21);
		cabin=registry.updateUpgradeState(id,cabin.upgrades().withBrewing(CabinBrewingState.EMPTY.reveal()));
		var requirements=CabinUpgradeCatalog.brewingRequirements(cabin,1);
		var stacks=requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(),r.count())).toList();
		var operation=new CabinUpgradeState.Installation(UUID.randomUUID(),CabinUpgradeState.Target.brewing(1),0,1);
		registry.updateUpgradeState(id,cabin.upgrades().withFund(new CabinUpgradeState.Fund(operation.target(),requirements,stacks)).withInstallation(operation));
		return registry.completeUpgradeInstallation(id,operation.operationId());
	}
	private static CabinRecord with(CabinRecord c,CabinStorageState s) { return CabinRegistry.copyUpgrades(c,c.upgrades().withStorage(s)); }
	private static CabinStorageState start(BrewingRecipes.Route route) {
		var storage = new BrewingPlans(1,Map.of()).apply(new CabinStorageState(true,1,List.of(
			route.output(),route.output(),route.output(),new ItemStack(Items.GLASS_BOTTLE,3),new ItemStack(Items.BLAZE_POWDER)))
			.withAutomation(CabinAutomationState.EMPTY.install(BrewingPlans.BOOK).install(LiquidStorage.BOOK)));
		for (var step : route.steps()) storage=RoomJobs.put(storage,step.reagent());
		return LiquidStorage.change(storage,LiquidStorage.find(BrewingRecipes.water()),3,false);
	}

	@GameTest public void brewEveryVanillaVariant(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=brewing();
		var pos=CabinBrewing.stands(cabin,1).getFirst();
		var before=level.getBlockState(pos);
		var recipes=BrewingRecipes.of(level);
		h.assertTrue(recipes.keys.size()>100 && recipes.keys.size()==recipes.routes.size(),"All variants listed");
		try {
			for (var route : recipes.routes.values()) {
				h.assertTrue(route.steps().size()<=8,"Route fits the panel");
				level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
				level.setBlockAndUpdate(pos,Blocks.BREWING_STAND.defaultBlockState());
				var storage=BrewingProduction.pledge(start(route),route);
				storage=storage.withAutomation(storage.automation().jobs(List.of(BrewingProduction.order(route.key(),1,false))));
				storage=ProductionQueue.advance(level,with(cabin,storage),20);
				h.assertTrue(storage.liquids().used()==0 && storage.count(new ItemStack(Items.GLASS_BOTTLE))==0,"Three glass bottles and tank units used");
				for (int i=0;i<route.steps().size();i++) storage=ProductionQueue.advance(level,with(cabin,storage),400);
				h.assertTrue(storage.automation().jobs().isEmpty() && storage.count(route.output())==3,"Finished "+route.key());
				h.assertTrue(storage.stacks().stream().allMatch(s -> s.is(Items.GLASS_BOTTLE) || ItemStack.isSameItemSameComponents(s,route.output())),"Every ingredient used "+route.key());
				h.assertTrue(storage.count(new ItemStack(Items.GLASS_BOTTLE))==(route.output().is(Items.LINGERING_POTION) ? 1 : 0),"Bottle balance "+route.key());
			}
			PortablePocketCabin.LOGGER.info("Brewing audit completed for {} vanilla variants",recipes.keys.size());
		} finally { level.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest public void pledgeAndIdentity(GameTestHelper h) {
		var route=BrewingRecipes.of(h.getLevel()).routes.get(PortablePocketCabin.id("brew/potion/healing"));
		var storage=start(route);
		var state=storage.automation();
		var id=ProductionPolicy.id(route.output());
		h.assertTrue(BrewingProduction.pledge(storage.withAutomation(state.reserves(Map.of(id,1))),route)==null,"Reserve protected");
		h.assertTrue(BrewingProduction.pledge(storage.withAutomation(state.policy(state.policy().lock(id,1))),route)==null,"Explicit locks protected");
		var named=route.output().copy();
		named.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Mine"));
		h.assertTrue(BrewingProduction.pledge(RoomJobs.put(storage.withdraw(route.output(),1).state(),named),route)==null,"Renamed potion excluded");
		storage=BrewingProduction.pledge(storage,route);
		var ops=h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var saved=CabinStorageState.CODEC.encodeStart(ops,storage).getOrThrow();
		storage=CabinStorageState.CODEC.parse(ops,saved).getOrThrow();
		var full=storage.withStacks(Collections.nCopies(54,new ItemStack(Items.STONE,64)));
		h.assertTrue(BrewingProduction.refund(full,route.key())==null,"No partial refund");
		storage=BrewingProduction.refund(storage,route.key());
		h.assertTrue(storage.count(route.output())==3 && BrewingProduction.refund(storage,route.key())==null,"One complete refund");
		var old=new net.minecraft.nbt.CompoundTag();
		old.put("funds",new net.minecraft.nbt.ListTag());
		h.assertTrue(CabinUpgradeState.CODEC.parse(ops,old).getOrThrow().brewing().level()==0,"No room in old worlds");
		h.succeed();
	}

	@GameTest public void stockAndTakeover(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=brewing();
		var pos=CabinBrewing.stands(cabin,1).getFirst();
		var before=level.getBlockState(pos);
		var route=BrewingRecipes.of(level).routes.get(PortablePocketCabin.id("brew/potion/awkward"));
		try {
			level.setBlockAndUpdate(pos,Blocks.BREWING_STAND.defaultBlockState());
			var storage=BrewingProduction.pledge(start(route),route);
			var plans=BrewingPlans.of(storage);
			var deposit=plans.slots().get(route.key()).deposit();
			storage=plans.change(route.key(),new BrewingPlans.Slot(deposit,true,true,1,2)).apply(storage);
			var wanted=new ArrayList<>(Collections.nCopies(41,ItemStack.EMPTY));
			wanted.set(0,route.output());
			var demand=BrewingProduction.demand(level,storage,wanted,Collections.nCopies(41,ItemStack.EMPTY),Set.of());
			h.assertTrue(demand.automation().jobs().getFirst().remaining()==1,"Loadout creates an exact order");
			var started=ProductionQueue.advance(level,with(cabin,storage),20);
			var job=started.automation().jobs().getFirst();
			var stand=BrewingProduction.find(level,cabin,job);
			h.assertTrue(job.level()==2 && job.stock() && stand.getItem(2).isEmpty(),"Exact stock requests two bottles");
			var finished=ProductionQueue.advance(level,with(cabin,started),400);
			h.assertTrue(finished.count(route.output())==2 && finished.automation().jobs().isEmpty(),"Stopped at target");
			started=ProductionQueue.advance(level,with(cabin,demand),20);
			stand.setItem(0,new ItemStack(Items.DIAMOND));
			var interrupted=ProductionQueue.advance(level,with(cabin,started),400);
			h.assertTrue(interrupted.automation().jobs().isEmpty() && interrupted.count(route.output())==0
				&& stand.getItem(0).is(Items.DIAMOND) && ((BrewingWork)stand).cabinBatch()==null,"Changed contents are never claimed");
			stand.clearContent();
		} finally { level.setBlockAndUpdate(pos,before); }
		h.succeed();
	}
}
