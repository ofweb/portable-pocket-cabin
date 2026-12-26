package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ShelfBlockEntity;

import java.util.List;
import java.util.UUID;

/** Resumes an occupied brewing stand in a second server process. */
final class CabinBrewingStartupCheck {
	private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000b43");

	private CabinBrewingStartupCheck() {
	}

	static void onServerStarted(MinecraftServer server) {
		String mode = System.getProperty("portable-pocket-cabin.brewing-test", "");
		if (mode.isEmpty()) return;
		server.schedule(new TickTask(server.getTickCount() + 10, () -> {
			try {
				if (mode.equals("seed")) seed(server);
				else verify(server);
			} catch (Exception exception) {
				PortablePocketCabin.LOGGER.error("Brewing integration check failed", exception);
			} finally {
				server.halt(false);
			}
		}));
	}

	private static void seed(MinecraftServer server) {
		var registry = CabinRegistry.get(server);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		var cabin = registry.create(OWNER);
		var exterior = new CabinExterior(Level.OVERWORLD, new BlockPos(0, 200, 0), Direction.NORTH);
		registry.beginDeployment(cabin.uuid(), OWNER, exterior);
		ExteriorCabin.place(server.overworld(), exterior);
		PocketDimension.ensureCabinInterior(pocket, cabin.cellIndex(), cabin.palette(), 3);
		registry.markInteriorGenerated(cabin.uuid());
		registry.finishDeployment(cabin.uuid());
		cabin = registry.find(cabin.uuid()).orElseThrow();
		PocketDimension.applyGeneralSpaceExpansion(pocket, cabin, 5);
		cabin = registry.expandGeneralSpace(cabin.uuid(), OWNER, 3, 5, 21);
		cabin = registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withBrewing(CabinBrewingState.EMPTY.reveal()));
		for (int level = 1; level <= 5; level++) {
			require(CabinBrewing.validate(pocket, cabin, level).success(), "Brewing level " + level + " fits");
			var target = CabinUpgradeState.Target.brewing(level);
			var requirements = CabinUpgradeCatalog.brewingRequirements(cabin, level);
			var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
			var operation = new CabinUpgradeState.Installation(UUID.randomUUID(), target, level - 1, level);
			registry.updateUpgradeState(cabin.uuid(), cabin.upgrades()
				.withFund(new CabinUpgradeState.Fund(target, requirements, stacks)).withInstallation(operation));
			CabinRegistry.flush(server);
			CabinBrewing.install(pocket, cabin, operation);
			cabin = registry.completeUpgradeInstallation(cabin.uuid(), operation.operationId());
		}
		var route = BrewingRecipes.of(pocket).routes.get(PortablePocketCabin.id("brew/lingering_potion/strong_healing"));
		var resident = UUID.randomUUID();
		require(!CabinCorridors.mayChange(pocket,resident,CabinBrewing.desk(cabin)) && !CabinStorage.mayUse(cabin,resident),
			"Visitors cannot use the room");
		cabin = registry.addResident(cabin.uuid(),OWNER,resident);
		require(CabinCorridors.mayChange(pocket,resident,CabinBrewing.desk(cabin)) && CabinStorage.mayUse(cabin,resident),
			"Residents can use the room");
		var shelf = (ShelfBlockEntity)pocket.getBlockEntity(CabinBrewing.display(cabin));
		shelf.setItem(0,route.output().copy());
		shelf.setChanged();
		var storage = new BrewingPlans(1,java.util.Map.of()).apply(new CabinStorageState(true,1,List.of(
			route.output(),route.output(),route.output(),new ItemStack(Items.GLASS_BOTTLE,3),new ItemStack(Items.BLAZE_POWDER)))
			.withAutomation(CabinAutomationState.EMPTY.install(BrewingPlans.BOOK)));
		for (var step : route.steps()) storage = RoomJobs.put(storage,step.reagent());
		storage = BrewingProduction.pledge(storage,route);
		storage = storage.withAutomation(storage.automation().policy(storage.automation().policy().checked(server.overworld().getGameTime())).jobs(List.of(BrewingProduction.order(route.key(),1,false))));
		cabin = registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(storage));
		storage = ProductionQueue.advance(pocket,cabin,20);
		require(storage.automation().jobs().getFirst().batch().isPresent(),"Batch loaded");
		registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(storage));
		server.saveEverything(false,true,false);
		PortablePocketCabin.LOGGER.info("BREWING_INSTALLATION_TEST_PASSED");
	}

	private static void verify(MinecraftServer server) {
		var registry = CabinRegistry.get(server);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		var cabin = registry.cabins().stream().filter(c -> c.owner().equals(OWNER)).findFirst().orElseThrow();
		for (var pos : CabinBrewing.stands(cabin,5)) {
			pocket.getChunkAt(pos);
			require(pocket.getBlockState(pos).is(Blocks.BREWING_STAND),"Six stands survive restart");
		}
		var storage = cabin.upgrades().storage();
		var job = storage.automation().jobs().getFirst();
		var stand = BrewingProduction.find(pocket,cabin,job);
		require(stand!=null && ((BrewingWork)stand).cabinTime()>0 && ((BrewingWork)stand).cabinFuel()==19,"Occupied stand restored");
		var old = stand.getBlockPos();
		var target = CabinUpgradeState.Target.generalSpace(7);
		var fund = new CabinUpgradeState.Fund(target,List.of(new CabinUpgradeState.Requirement(
			BuiltInRegistries.ITEM.getKey(Items.DIAMOND),1)),List.of(new ItemStack(Items.DIAMOND)));
		var expansion = CabinUpgradeState.Installation.generalSpace(UUID.randomUUID(),target,5);
		registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withFund(fund).withInstallation(expansion));
		CabinRegistry.flush(server);
		CabinUpgradeService.reconcileAll(server);
		cabin = registry.findByOwner(OWNER).orElseThrow();
		stand = BrewingProduction.find(pocket,cabin,job);
		require(stand!=null && old.east().equals(stand.getBlockPos()),"An occupied stand follows the corridor");
		var route = BrewingRecipes.of(pocket).routes.get(job.recipe());
		require(pocket.getBlockEntity(CabinBrewing.display(cabin)) instanceof ShelfBlockEntity shelf
			&& ItemStack.matches(shelf.getItem(0),route.output()),"The display keeps its potion through restart and expansion");
		long now = server.overworld().getGameTime()+3000;
		for (int i=0;i<6;i++) {
			storage = ProductionQueue.catchUp(pocket,CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage)),now);
		}
		require(storage.automation().jobs().isEmpty() && stand.isEmpty(),"Catch-up completes all steps");
		require(storage.count(route.output())==3 && storage.count(new ItemStack(Items.GLASS_BOTTLE))==1,"Three outputs and dragon breath bottle");
		require(((BrewingWork)stand).cabinFuel()==20-route.steps().size(),"One fuel charge per vanilla step");
		storage = BrewingProduction.refund(storage,route.key());
		require(storage.count(route.output())==6,"Deposit returned once");
		registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(storage));
		PortablePocketCabin.LOGGER.info("BREWING_RECOVERY_TEST_PASSED");
	}

	private static void require(boolean condition,String message) {
		if (!condition) throw new IllegalStateException(message);
	}
}
