package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/** The smelting room (B-0040): purchases, geometry, stations, and how a furnace fills from storage. */
public final class CabinSmeltingGameTest {
	@GameTest
	public void threeLevelsCommitOneRoomOnTheNorthCorridor(GameTestHelper helper) {
		var registry = new CabinRegistry();
		UUID owner = UUID.randomUUID();
		var cabin = registry.create(owner);
		registry.beginDeployment(cabin.uuid(), owner, new CabinExterior(Level.OVERWORLD, new BlockPos(0, 100, 0), Direction.NORTH));
		registry.markInteriorGenerated(cabin.uuid());
		registry.finishDeployment(cabin.uuid());
		var attunement = new WorldAttunement(1, CabinPalette.DEFAULT.walls().profileId());
		cabin = registry.find(cabin.uuid()).orElseThrow();
		helper.assertTrue(CabinUpgradeCatalog.groups(cabin, attunement, CabinUpgradeDefinitions.current()).stream()
			.noneMatch(g -> g.title().equals("Smelting")), "The smelting room stays hidden until its book is installed");
		cabin = registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withSmelting(CabinSmeltingState.EMPTY.reveal()));
		helper.assertTrue(!offer(cabin, attunement).prerequisite().isEmpty(), "The smelting room needs a 5x5 main room");
		cabin = registry.expandGeneralSpace(cabin.uuid(), owner, 3, 5, 21);
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		int[] stations = {0, 3, 5, 7};
		for (int level = 1; level <= 3; level++) {
			var offer = offer(cabin, attunement);
			helper.assertTrue(offer.prerequisite().isEmpty() && offer.target().equals(CabinUpgradeState.Target.smelting(level)), "Only the next level is offered");
			var requirements = CabinUpgradeCatalog.smeltingRequirements(cabin, level);
			helper.assertTrue(requirements.stream().anyMatch(r -> r.itemId().equals(BuiltInRegistries.ITEM.getKey(Items.AMETHYST_BLOCK)) && r.count() == 4),
				"Every level costs four amethyst blocks");
			var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
			var install = new CabinUpgradeState.Installation(UUID.randomUUID(), offer.target(), level - 1, level);
			registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withFund(new CabinUpgradeState.Fund(offer.target(), requirements, stacks)).withInstallation(install));
			registry = CabinRegistry.CODEC.parse(ops, CabinRegistry.CODEC.encodeStart(ops, registry).getOrThrow()).getOrThrow();
			cabin = registry.completeUpgradeInstallation(cabin.uuid(), install.operationId());
			helper.assertTrue(cabin.upgrades().smelting().level() == level && cabin.progression().corridors().contains(CabinCorridor.NORTH)
				&& cabin.progression().rooms().stream().filter(room -> room.type().equals(CabinSmelting.TYPE)).count() == 1,
				"Each level commits once, with one room on the north corridor");
			var placed = CabinSmelting.stations(cabin, level);
			helper.assertTrue(placed.size() == stations[level], "Level " + level + " has " + stations[level] + " stations");
			long blast = placed.values().stream().filter(state -> state.is(Blocks.BLAST_FURNACE)).count();
			helper.assertTrue(blast == (level == 3 ? 3 : 1), "Blast furnaces: one, then three at the last level");
			for (var pos : placed.keySet()) helper.assertTrue(CabinSmelting.contains(cabin, pos), "Stations stand inside the room");
		}
		helper.assertTrue(offer(cabin, attunement).complete(), "The third level is fully upgraded");
		helper.succeed();
	}

	@GameTest
	public void theRoomSitsEastOfTheNorthCorridorClearOfTheOtherRooms(GameTestHelper helper) {
		var registry = new CabinRegistry();
		UUID owner = UUID.randomUUID();
		var cabin = registry.create(owner);
		registry.beginDeployment(cabin.uuid(), owner, new CabinExterior(Level.OVERWORLD, new BlockPos(0, 100, 0), Direction.NORTH));
		registry.markInteriorGenerated(cabin.uuid());
		registry.finishDeployment(cabin.uuid());
		cabin = registry.expandGeneralSpace(cabin.uuid(), owner, 3, 5, 21);
		var space = CabinSmelting.space(cabin);
		helper.assertTrue(space.maximum().getX() - space.minimum().getX() - 1 == 7 && space.maximum().getZ() - space.minimum().getZ() - 1 == 7
			&& space.maximum().getY() - space.minimum().getY() - 1 == 3, "A 7x7 floor with three blocks of clearance");
		helper.assertTrue(space.minimum().getX() == 2 && space.entrance().getX() == 2, "It shares the corridor's east wall, with its entrance there");
		var volume = space.volume(cabin.cellIndex());
		helper.assertTrue(Collections.disjoint(volume, CabinCrafting.space(cabin).volume(cabin.cellIndex()))
			&& Collections.disjoint(volume, CabinEnchanting.space(cabin).volume(cabin.cellIndex()))
			&& Collections.disjoint(volume, CabinKitchen.space(cabin).volume(cabin.cellIndex())), "It overlaps no other room");
		var corridor = CabinCorridorLayout.floor(cabin.cellIndex(), cabin.progression().generalSize(), CabinCorridor.NORTH);
		var entrance = PocketDimension.cellCenter(cabin.cellIndex()).offset(space.entrance()).west().below();
		helper.assertTrue(corridor.contains(entrance), "Its entrance opens onto the corridor floor");
		helper.succeed();
	}

	@GameTest
	public void aFurnaceFillsFromStorageFirstWithTheLongestBurningFuel(GameTestHelper helper) {
		var fuels = helper.getLevel().fuelValues();
		var input = Ingredient.of(Items.RAW_IRON);
		var storage = new CabinStorageState(true, 1, List.of(new ItemStack(Items.RAW_IRON, 40), new ItemStack(Items.OAK_PLANKS, 10),
			new ItemStack(Items.COAL, 3)));
		var inventory = new ArrayList<ItemStack>(Collections.nCopies(41, ItemStack.EMPTY));
		inventory.set(0, new ItemStack(Items.RAW_IRON, 30));
		inventory.set(1, new ItemStack(Items.COAL, 10));
		var furnace = List.of(ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY);
		var plan = CabinSmeltingStation.plan(input, 200, furnace, inventory, storage, fuels, false).orElseThrow();
		helper.assertTrue(plan.furnace().get(0).is(Items.RAW_IRON) && plan.furnace().get(0).getCount() == 64, "The input fills to a stack");
		helper.assertTrue(count(plan.storage().stacks(), Items.RAW_IRON) == 0 && plan.inventory().get(0).getCount() == 6,
			"Storage gives its raw iron first, then the inventory the rest");
		helper.assertTrue(plan.furnace().get(1).is(Items.COAL) && plan.furnace().get(1).getCount() == 8,
			"Coal outburns planks: eight smelt the stack");
		helper.assertTrue(count(plan.storage().stacks(), Items.COAL) == 0 && plan.inventory().get(1).getCount() == 5,
			"Fuel comes from storage first too");
		helper.assertTrue(count(plan.withdrawn(), Items.RAW_IRON) == 40 && count(plan.withdrawn(), Items.COAL) == 3, "The plan records what storage gave");

		var liquids = new CabinStorageState(true,1,List.of(new ItemStack(Items.RAW_IRON))).withAutomation(CabinAutomationState.EMPTY.install(LiquidStorage.BOOK))
			.receive(new ItemStack(Items.LAVA_BUCKET),1,new ArrayList<>()).state();
		var lava = CabinSmeltingStation.plan(input,200,furnace,List.of(),liquids,fuels,false).orElseThrow();
		helper.assertTrue(lava.furnace().get(1).is(Items.LAVA_BUCKET) && lava.storage().liquids().used()==0
			&& lava.storage().used()==0 && count(lava.withdrawn(),Items.LAVA_BUCKET)==1, "Receipt covers one paid lava bucket");
		var blast = CabinSmeltingStation.plan(input, 100, furnace, inventory, storage, fuels, true).orElseThrow();
		helper.assertTrue(blast.furnace().get(1).getCount() == 8, "Blasting a stack takes eight coal despite its shorter recipe time");

		// Other input makes way to the inventory; named stacks never fill.
		var named = new ItemStack(Items.RAW_IRON, 5);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Keepsake"));
		var keep = new ArrayList<ItemStack>(Collections.nCopies(41, ItemStack.EMPTY));
		keep.set(0, named);
		keep.set(1, new ItemStack(Items.RAW_GOLD, 4));
		var busy = List.of(new ItemStack(Items.SAND, 7), new ItemStack(Items.CHARCOAL, 2), ItemStack.EMPTY);
		plan = CabinSmeltingStation.plan(Ingredient.of(Items.RAW_GOLD), 200, busy, keep, null, fuels, false).orElseThrow();
		helper.assertTrue(plan.furnace().get(0).is(Items.RAW_GOLD) && plan.furnace().get(0).getCount() == 4, "Without storage, the inventory fills it");
		helper.assertTrue(count(plan.inventory(), Items.SAND) == 7, "The sand moves to the inventory");
		helper.assertTrue(plan.furnace().get(1).is(Items.CHARCOAL) && plan.furnace().get(1).getCount() == 2, "Fuel already there stays");
		helper.assertTrue(CabinSmeltingStation.plan(input, 200, furnace, keep, null, fuels, false).isEmpty(), "A named stack never fills automatically");
		var namedInput = List.of(named.copyWithCount(1), ItemStack.EMPTY, ItemStack.EMPTY);
		helper.assertTrue(CabinSmeltingStation.plan(input, 200, namedInput, keep, null, fuels, false).isEmpty(),
			"A named input never draws more keepsakes from the inventory");
		helper.succeed();
	}

	@GameTest
	public void everyUpgradeChangeKeepsTheOtherRooms(GameTestHelper helper) {
		var state = CabinUpgradeState.EMPTY
			.withStorage(CabinStorageState.EMPTY.reveal().upgrade(1))
			.withCrafting(CabinCraftingState.EMPTY.reveal().upgrade(1))
			.withGreenhouse(CabinGreenhouseState.EMPTY.reveal().upgrade(1))
			.withEnchanting(CabinEnchantingState.EMPTY.reveal())
			.withKitchen(CabinKitchenState.EMPTY.reveal().install())
			.withArboretum(CabinArboretumState.EMPTY.reveal().upgrade(1))
			.withSmelting(CabinSmeltingState.EMPTY.reveal().upgrade(1));
		var changed = List.of(state.withStorage(state.storage()), state.withCrafting(state.crafting()), state.withGreenhouse(state.greenhouse()),
			state.withEnchanting(state.enchanting()), state.withKitchen(state.kitchen()), state.withArboretum(state.arboretum()),
			state.withSmelting(state.smelting()), state.withWindows(state.windows()));
		for (var each : changed)
			helper.assertTrue(each.storage().equals(state.storage()) && each.crafting().equals(state.crafting()) && each.greenhouse().equals(state.greenhouse())
				&& each.enchanting().equals(state.enchanting()) && each.kitchen().equals(state.kitchen()) && each.arboretum().equals(state.arboretum())
				&& each.smelting().equals(state.smelting()), "Changing one part of the upgrades keeps every other part");
		helper.succeed();
	}

	private static int count(List<ItemStack> stacks, net.minecraft.world.item.Item item) {
		return stacks.stream().filter(stack -> stack.is(item)).mapToInt(ItemStack::getCount).sum();
	}

	private static CabinUpgradeCatalog.Offer offer(CabinRecord cabin, WorldAttunement attunement) {
		return CabinUpgradeCatalog.groups(cabin, attunement, CabinUpgradeDefinitions.current()).stream()
			.filter(g -> g.title().equals("Smelting")).findFirst().orElseThrow().panels().getFirst();
	}
}
