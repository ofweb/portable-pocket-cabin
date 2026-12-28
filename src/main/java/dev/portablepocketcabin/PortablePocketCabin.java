package dev.portablepocketcabin;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class PortablePocketCabin implements ModInitializer {
	public static final String MOD_ID = "portable_pocket_cabin";
	public static final String VERSION = "0.1.0";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		CabinItems.register();
		BookVendors.register();
		BookVillageSites.register();
		CabinRecipes.register();
		Seasoning.register();
		CookingItems.register();
		Butchery.register();
		CookingStation.register();
		FoodEffects.register();
		FoodDiet.register();
		CookingBlocks.register();
		FireplaceBlock.register();
		CabinFurniture.register();
		CookingWorld.register();
		PlantNeeds.register();
		CookingPlants.register();
		RichSoil.register();
		CookbookAvailability.register();
		CookingFill.register();
		CabinMaterialProfiles.register();
		CabinUpgradeDefinitions.register();
		CabinUpgradeMenu.register();
		CabinStorageMenu.register();
		CabinStorage.register();
		LoadoutMenu.register();
		AutomationMenu.register();
		GearMenu.register();
		KitchenMenu.register();
		BrewingMenu.register();
		AlchemyMenu.register();
		CabinCrafting.register();
		CabinSmelting.register();
		CabinSmeltingStation.register();
		CabinEnchanting.register();
		CabinEnchantingMenu.register();
		ArboretumBlocks.register();
		WoodlandGenerator.register();
		CabinWoodland.register();
		CabinArboretumMenu.register();
		CabinArboretumPlanting.register();
		CabinStation.register();
		CabinStationPayload.register();
		WindowNetwork.register();
		CommandRegistrationCallback.EVENT.register(CabinCommands::register);
		CabinMailbox.register();
		HouseCats.register();
		Livestock.register();
		Stable.register();
		Aquaculture.register();
		AquacultureRoom.register();
		CabinAutomation.register();
		CabinEvents.register();
		CabinPacking.register();
		CabinGreenhouseGrowth.register();
		CabinSimulation.register();
		CabinWindows.register();
		CabinRespawning.register();
		ServerLifecycleEvents.SERVER_STARTING.register(CabinRegistry::validateWorldSchema);
		ServerLifecycleEvents.SERVER_STARTED.register(server -> {
			CabinRegistry registry = CabinRegistry.get(server);
			CabinCorridors.reconcileAll(server);
			CabinReconciliation.reconcileAll(server);
			CabinUpgradeService.reconcileAll(server);
			CabinWindowReversalService.reconcileAll(server);
			CabinSimulation.sync(server);
			LOGGER.info("Portable Pocket Cabin {} ready; pocket dimension loaded={}", VERSION,
				server.getLevel(PocketDimension.LEVEL_KEY) != null);
			LOGGER.info("Cabin registry loaded; cabins={}, next cell={}", registry.size(), registry.nextCellIndex());
			CabinKitchenStorage.recoverAll(server);
			DedicatedServerStartupCheck.onServerStarted(server);
			CabinCorridorStartupCheck.onServerStarted(server);
			CabinLoungeStartupCheck.onServerStarted(server);
			CatVisitStartupCheck.onServerStarted(server);
			CabinGreenhouseStartupCheck.onServerStarted(server);
			CabinEnchantingStartupCheck.onServerStarted(server);
			CabinKitchenStartupCheck.onServerStarted(server);
			CabinBrewingStartupCheck.onServerStarted(server);
			CabinSmeltingStartupCheck.onServerStarted(server);
			CabinArboretumStartupCheck.onServerStarted(server);
		});
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
