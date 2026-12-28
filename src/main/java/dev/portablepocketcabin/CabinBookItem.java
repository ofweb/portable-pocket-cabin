package dev.portablepocketcabin;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;

/** A cabin book describes the upgrades it reveals through the shared installer. */
final class CabinBookItem extends Item {

	enum Type { STORAGE, CRAFTING, GREENHOUSE, ENCHANTING, KITCHEN, ARBORETUM, SMELTING, CRAFT_AUTOMATION, SMELT_AUTOMATION, HARVEST_AUTOMATION, REPLANT_AUTOMATION, GROVE_AUTOMATION, LOADOUT, ENCHANT_AUTOMATION, REPAIR_AUTOMATION, KITCHEN_AUTOMATION, BUTCHERY_AUTOMATION, LIQUID_STORAGE, BREWING, BREW_AUTOMATION, ALCHEMY, ALCHEMY_AUTOMATION, FARM_COW, FARM_SHEEP, FARM_PIG, FARM_CHICKEN, FARM_DUCK, FARM_RABBIT, FARM_GOAT, FARM_FEEDING, FARM_BREEDING, FARM_COLLECTION, FARM_SURPLUS, FARM_BEEKEEPING, AQUACULTURE, STABLE }

	private final Type type;
	CabinBookItem(Properties properties, Type type) {
		super(properties.stacksTo(64)
			.component(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true)
			.component(DataComponents.LORE, new ItemLore(tooltip(type))));
		this.type = type;
	}

	static CabinBookItem from(ItemStack stack) {
		return !stack.isEmpty() && stack.getItem() instanceof CabinBookItem book ? book : null;
	}

	List<Component> upgrades() {
		return upgrades(type);
	}

	// Older saves granted the action directly. Keep those unlocks and reject duplicate books.
	static boolean automationRevealed(CabinAutomationState state, String room) {
		return state.unlocked().contains(room) || state.unlocked().contains(room+"_book");
	}

	static CabinAutomationState activate(CabinRecord cabin, java.util.UUID actor, String room) {
		var storage = cabin.upgrades().storage();
		var state = storage.automation();
		if (!cabin.owner().equals(actor) || storage.level()==0 || !RoomJobs.installed(cabin,room)
			|| !List.of("craft","smelt","harvest","replant","grove").contains(room)
			|| !state.unlocked().contains(room+"_book") || state.unlocked().contains(room)) return null;
		return state.install(room);
	}

	boolean revealed(CabinUpgradeState state) {
		return switch (type) {
			case ENCHANTING -> state.enchanting().revealed();
			case CRAFT_AUTOMATION -> automationRevealed(state.storage().automation(),"craft");
			case SMELT_AUTOMATION -> automationRevealed(state.storage().automation(),"smelt");
			case HARVEST_AUTOMATION -> automationRevealed(state.storage().automation(),"harvest");
			case REPLANT_AUTOMATION -> automationRevealed(state.storage().automation(),"replant");
			case ENCHANT_AUTOMATION -> state.storage().automation().unlocked().contains("equipment");
			case KITCHEN_AUTOMATION -> state.storage().automation().unlocked().contains("kitchen_book");
			case FARM_COW, FARM_SHEEP, FARM_PIG, FARM_CHICKEN, FARM_DUCK, FARM_RABBIT, FARM_GOAT, FARM_FEEDING, FARM_BREEDING, FARM_COLLECTION, FARM_SURPLUS, FARM_BEEKEEPING, AQUACULTURE, STABLE -> state.storage().automation().unlocked().contains(type.name());
			case ALCHEMY -> state.storage().automation().unlocked().contains(AlchemicalGarden.BOOK);
			case ALCHEMY_AUTOMATION -> state.storage().automation().unlocked().contains(AlchemicalGarden.AUTO);
			case BREW_AUTOMATION -> state.storage().automation().unlocked().contains("brew_book");
			case BUTCHERY_AUTOMATION -> state.storage().automation().unlocked().contains("butchery_book");
			case REPAIR_AUTOMATION -> state.storage().automation().unlocked().contains("repair_book");
			case GROVE_AUTOMATION -> automationRevealed(state.storage().automation(),"grove");
			case LIQUID_STORAGE -> state.storage().automation().unlocked().contains(LiquidStorage.BOOK);
			case LOADOUT -> state.storage().automation().loadoutBookInstalled();
			case STORAGE -> state.storage().revealed();
			case CRAFTING -> state.crafting().revealed();
			case GREENHOUSE -> state.greenhouse().revealed();
			case KITCHEN -> state.kitchen().revealed();
			case BREWING -> state.brewing().revealed();
			case ARBORETUM -> state.arboretum().revealed();
			case SMELTING -> state.smelting().revealed();
		};
	}

	CabinUpgradeState reveal(CabinUpgradeState state) {
		return switch (type) {
			case ENCHANTING -> state.withEnchanting(state.enchanting().reveal());
			case CRAFT_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("craft_book")));
			case SMELT_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("smelt_book")));
			case HARVEST_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("harvest_book")));
			case REPLANT_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("replant_book")));
			case ENCHANT_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("equipment")));
			case KITCHEN_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("kitchen_book")));
			case FARM_COW, FARM_SHEEP, FARM_PIG, FARM_CHICKEN, FARM_DUCK, FARM_RABBIT, FARM_GOAT, FARM_FEEDING, FARM_BREEDING, FARM_COLLECTION, FARM_SURPLUS, FARM_BEEKEEPING, AQUACULTURE, STABLE -> state.withStorage(state.storage().withAutomation(state.storage().automation().install(type.name())));
			case ALCHEMY -> state.withStorage(state.storage().withAutomation(state.storage().automation().install(AlchemicalGarden.BOOK)));
			case ALCHEMY_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install(AlchemicalGarden.AUTO)));
			case BREW_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("brew_book")));
			case BUTCHERY_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("butchery_book")));
			case REPAIR_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("repair_book")));
			case GROVE_AUTOMATION -> state.withStorage(state.storage().withAutomation(state.storage().automation().install("grove_book")));
			case LIQUID_STORAGE -> state.withStorage(state.storage().withAutomation(state.storage().automation().install(LiquidStorage.BOOK)));
			case LOADOUT -> state.withStorage(state.storage().withAutomation(state.storage().automation().installLoadoutBook()));
			case STORAGE -> state.withStorage(state.storage().reveal());
			case CRAFTING -> state.withCrafting(state.crafting().reveal());
			case GREENHOUSE -> state.withGreenhouse(state.greenhouse().reveal());
			case KITCHEN -> state.withKitchen(state.kitchen().reveal());
			case BREWING -> state.withBrewing(state.brewing().reveal());
			case ARBORETUM -> state.withArboretum(state.arboretum().reveal());
			case SMELTING -> state.withSmelting(state.smelting().reveal());
		};
	}

	private static List<Component> tooltip(Type type) {
		var lines = new ArrayList<Component>();
		lines.add(Component.translatable("book.portable_pocket_cabin.reveals"));
		lines.addAll(upgrades(type));
		lines.add(Component.translatable("book.portable_pocket_cabin.install_hint"));
		return List.copyOf(lines);
	}

	private static List<Component> upgrades(Type type) {
		return switch (type) {
			case ENCHANTING -> java.util.stream.IntStream.rangeClosed(1, 5)
				.<Component>mapToObj(level -> Component.translatable("book.portable_pocket_cabin.enchanting_" + level)).toList();
			case CRAFT_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.craft_automation"));
			case SMELT_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.smelt_automation"));
			case HARVEST_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.harvest_automation"));
			case REPLANT_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.replant_automation"));
			case ENCHANT_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.enchant_automation"));
			case KITCHEN_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.kitchen_automation"));
			case FARM_COW, FARM_SHEEP, FARM_PIG, FARM_CHICKEN, FARM_DUCK, FARM_RABBIT, FARM_GOAT, FARM_FEEDING, FARM_BREEDING, FARM_COLLECTION, FARM_SURPLUS, FARM_BEEKEEPING -> List.of(Component.translatable("book.portable_pocket_cabin.livestock"));
			case STABLE -> List.of(Component.translatable("book.portable_pocket_cabin.stable"));
			case AQUACULTURE -> List.of(Component.translatable("book.portable_pocket_cabin.aquaculture"));
			case ALCHEMY -> List.of(Component.translatable("book.portable_pocket_cabin.alchemy"));
			case ALCHEMY_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.alchemy_automation"));
			case BREW_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.brew_automation"));
			case BUTCHERY_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.butchery_automation"));
			case REPAIR_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.repair_automation"));
			case GROVE_AUTOMATION -> List.of(Component.translatable("book.portable_pocket_cabin.grove_automation"));
			case LIQUID_STORAGE -> List.of(Component.translatable("book.portable_pocket_cabin.liquid_storage"));
			case LOADOUT -> List.of(Component.translatable("book.portable_pocket_cabin.loadout"));
			case STORAGE -> List.of(Component.translatable("book.portable_pocket_cabin.storage"));
			case CRAFTING -> List.of(
				Component.translatable("book.portable_pocket_cabin.crafting"),
				Component.translatable("book.portable_pocket_cabin.stonecutting"),
				Component.translatable("book.portable_pocket_cabin.smithing"));
			case GREENHOUSE -> List.of(Component.translatable("book.portable_pocket_cabin.greenhouse"));
			case KITCHEN -> List.of(Component.translatable("book.portable_pocket_cabin.kitchen"));
			case BREWING -> List.of(Component.translatable("book.portable_pocket_cabin.brewing"));
			case SMELTING -> java.util.stream.IntStream.rangeClosed(1, 3)
				.<Component>mapToObj(level -> Component.translatable("book.portable_pocket_cabin.smelting_" + level)).toList();
			case ARBORETUM -> java.util.stream.IntStream.rangeClosed(1, CabinArboretumState.MAX_LEVEL)
				.<Component>mapToObj(level -> Component.translatable("book.portable_pocket_cabin.arboretum_" + level)).toList();
		};
	}
}
