package dev.portablepocketcabin;

import net.fabricmc.fabric.api.entity.FakePlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.TickTask;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** Interrupts a station upgrade and storage transfer, then verifies both in a second server process. */
final class CabinSmeltingStartupCheck {
	private static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000b40");

	private CabinSmeltingStartupCheck() {
	}

	static void onServerStarted(MinecraftServer server) {
		String mode = System.getProperty("portable-pocket-cabin.smelting-test", "");
		if (mode.isEmpty()) return;
		server.schedule(new TickTask(server.getTickCount() + 10, () -> {
			try {
				if (mode.equals("seed")) seed(server);
				else verify(server);
			} catch (Exception exception) {
				PortablePocketCabin.LOGGER.error("Smelting integration check failed", exception);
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
		cabin = registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withSmelting(CabinSmeltingState.EMPTY.reveal()));
		for (int level = 1; level <= 3; level++) {
			require(CabinSmelting.validate(pocket, cabin, level).success(), "Smelting level " + level + " fits");
			var target = CabinUpgradeState.Target.smelting(level);
			var requirements = CabinUpgradeCatalog.smeltingRequirements(cabin, level);
			var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
			var operation = new CabinUpgradeState.Installation(UUID.randomUUID(), target, level - 1, level);
			if (level == 3) {
				cabin = fillFurnace(server, cabin);
				var existing = CabinSmelting.stations(cabin, 2);
				var pos = CabinSmelting.stations(cabin, 3).keySet().stream().filter(p -> !existing.containsKey(p)).findFirst().orElseThrow();
				pocket.setBlockAndUpdate(pos, Blocks.CHEST.defaultBlockState());
				((ChestBlockEntity) pocket.getBlockEntity(pos)).setItem(0, new ItemStack(Items.DIAMOND, 7));
			}
			registry.updateUpgradeState(cabin.uuid(), cabin.upgrades()
				.withFund(new CabinUpgradeState.Fund(target, requirements, stacks)).withInstallation(operation));
			CabinRegistry.flush(server);
			CabinSmelting.install(pocket, cabin, operation);
			if (level == 3) break; // Restart before the registry commits the displaced chest.
			cabin = registry.completeUpgradeInstallation(cabin.uuid(), operation.operationId());
			CabinRegistry.flush(server);
			CabinSmelting.finish(server, cabin);
		}

		server.saveEverything(false, true, false);
		PortablePocketCabin.LOGGER.info("SMELTING_INSTALLATION_TEST_PASSED");
	}

	private static CabinRecord fillFurnace(MinecraftServer server, CabinRecord cabin) {
		var registry = CabinRegistry.get(server);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		// Storage has given three of five ores. Save the furnace before the inventory confirmation.
		var pos = CabinSmelting.stations(cabin, 1).keySet().iterator().next();
		var station = (ReceiptStation) pocket.getBlockEntity(pos);
		require(station != null, "Missing furnace at " + pos + " state " + pocket.getBlockState(pos));
		var ore = new ItemStack(Items.RAW_IRON, 3);
		var filled = List.of(ore, ItemStack.EMPTY, ItemStack.EMPTY);
		var inventory = Collections.nCopies(FakePlayer.get(pocket).getInventory().getContainerSize(), ItemStack.EMPTY);
		var receipt = new CabinKitchenTransfer(UUID.randomUUID(), OWNER,
			List.of(new CabinKitchenTransfer.Change(pos, station.receiptContents(), filled)), inventory, inventory, List.of(ore), List.of());
		// Run an independent automatic load beside the interrupted manual transfer.
		var recipe = ProductionRecipe.lookup(server,net.minecraft.resources.Identifier.parse("minecraft:gold_ingot_from_blasting_raw_gold"));
		var storage = new CabinStorageState(true,1,List.of(new ItemStack(Items.RAW_IRON,2),
			new ItemStack(Items.RAW_GOLD),new ItemStack(Items.COAL)))
			.withAutomation(CabinAutomationState.EMPTY.install("smelt").jobs(List.of(recipe.job(1))));
		var loaded = RoomJobs.tick(pocket,CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage)));
		require(loaded.automation().jobs().getFirst().batch().isPresent(),"Automatic furnace loaded before restart");
		registry.updateUpgradeState(cabin.uuid(), cabin.upgrades()
			.withStorage(loaded)
			.withKitchen(cabin.upgrades().kitchen().withPending(receipt)));
		CabinRegistry.flush(server);
		station.applyReceipt(receipt.operation(), filled);
		return registry.findByOwner(OWNER).orElseThrow();
	}

	private static void verify(MinecraftServer server) {
		var registry = CabinRegistry.get(server);
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		CabinKitchenStorage.recoverAll(server); // Repeat startup recovery to check idempotence.
		var cabin = registry.findByOwner(OWNER).orElseThrow();
		require(cabin.upgrades().smelting().level() == 3 && cabin.upgrades().installation().isEmpty(),
			"The interrupted smelting upgrade completes");
		for (var entry : CabinSmelting.stations(cabin, 3).entrySet()) {
			require(pocket.getBlockState(entry.getKey()).setValue(BlockStateProperties.LIT,false).equals(entry.getValue()) && CabinProtection.isProtected(pocket, entry.getKey()),
				"All supplied stations are installed and protected");
		}
		var receipt = cabin.upgrades().kitchen().pendingFor(OWNER).orElseThrow();
		var pos = receipt.stations().getFirst().pos();
		var drops = pocket.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(12));
		require(drops.stream().filter(item -> item.getItem().is(Items.DIAMOND)).mapToInt(item -> item.getItem().getCount()).sum() == 7
			&& drops.stream().filter(item -> item.getItem().is(Items.CHEST)).mapToInt(item -> item.getItem().getCount()).sum() == 1,
			"Restart delivers the displaced chest and its contents exactly once");
		require(receipt.applied().orElseThrow() && cabin.upgrades().storage().stacks().stream()
			.filter(stack -> stack.is(Items.RAW_IRON)).mapToInt(ItemStack::getCount).sum() == 2,
			"The saved transfer keeps its storage withdrawal exactly once");
		checkFurnace((ReceiptStation) pocket.getBlockEntity(pos), receipt.operation());

		var loaded = cabin.upgrades().storage();
		var order = loaded.automation().jobs().getFirst();
		var active = FurnaceProduction.find(pocket,cabin,order);
		require(active != null && active.getItem(0).is(Items.RAW_GOLD),"In-flight furnace retains its order after restart");
		for (int i=0;i<10;i++) loaded = RoomJobs.tick(pocket,CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(loaded)));
		require(loaded.automation().jobs().isEmpty() && loaded.count(new ItemStack(Items.GOLD_INGOT))==1,
			"Resume and collect exactly one gold ingot");
		cabin = registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(loaded));
		var target = CabinUpgradeState.Target.generalSpace(7);
		var fund = new CabinUpgradeState.Fund(target, List.of(new CabinUpgradeState.Requirement(
			BuiltInRegistries.ITEM.getKey(Items.DIAMOND), 1)), List.of(new ItemStack(Items.DIAMOND)));
		var expansion = CabinUpgradeState.Installation.generalSpace(UUID.randomUUID(), target, 5);
		registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withFund(fund).withInstallation(expansion));
		CabinRegistry.flush(server);
		CabinUpgradeService.reconcileAll(server);
		cabin = registry.findByOwner(OWNER).orElseThrow();
		require(cabin.progression().generalSize() == 7 && CabinSmelting.stations(cabin, 3).containsKey(pos.north()),
			"The smelting room moves north as the main room grows");
		checkFurnace((ReceiptStation) pocket.getBlockEntity(pos.north()), receipt.operation());
		PortablePocketCabin.LOGGER.info("SMELTING_RECOVERY_TEST_PASSED");
	}

	private static void checkFurnace(ReceiptStation furnace, UUID operation) {
		var stack = furnace.receiptContents().getFirst();
		require(furnace.receiptOperation().orElseThrow().equals(operation) && stack.is(Items.RAW_IRON) && stack.getCount() == 3,
			"The furnace retains its receipt and all three ores");
	}

	private static void require(boolean condition, String message) {
		if (!condition) throw new IllegalStateException(message);
	}
}
