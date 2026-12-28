package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.recipe.v1.sync.ClientRecipeSynchronizedEvent;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Client and server evaluate the same recipe graph. Keep a stable snapshot until the next sync. */
final class FoodBenefitClient {
	private static final String TOOLTIP = "tooltip.portable_pocket_cabin.food.";
	private static List<CookingRecipe> recipes = List.of();

	private FoodBenefitClient() {}

	static void register() {
		ClientRecipeSynchronizedEvent.EVENT.register((client, synced) ->
			recipes = CookbookAvailability.recipes(synced.recipes()).stream().map(RecipeHolder::value).toList());
		ClientPlayConnectionEvents.DISCONNECT.register((connection, client) -> recipes = List.of());
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			if (!recipes.isEmpty()) append(stack, Minecraft.getInstance().hasShiftDown(), lines);
		});
	}

	private static String key(FoodFamily family) {
		return "benefit.portable_pocket_cabin." + family.name().toLowerCase(Locale.ROOT);
	}

	static boolean matches(ItemStack stack, String query) {
		for (FoodFamily family : FoodBenefits.describe(stack, recipes).values().keySet()) {
			String name = key(family);
			if (Component.translatable(name).getString().toLowerCase(Locale.ROOT).contains(query)
				|| Component.translatable(name + ".effect").getString().toLowerCase(Locale.ROOT).contains(query)) return true;
		}
		return false;
	}

	private static String number(double value) {
		return String.format(Locale.ROOT, "%.1f", value).replaceFirst("\\.0$", "");
	}

	private static void append(ItemStack stack, boolean expanded, List<Component> lines) {
		var profile = FoodBenefits.describe(stack, recipes);
		if (profile.values().isEmpty()) return;
		var slot = Component.translatable("food_slot.portable_pocket_cabin." + profile.slot().name().toLowerCase(Locale.ROOT));
		int seconds = profile.ticks() / 20;
		var duration = String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
		lines.add(Component.translatable(TOOLTIP + "summary", slot, duration, stack.get(DataComponents.FOOD).nutrition())
			.withStyle(ChatFormatting.AQUA));
		var ordered = profile.values().entrySet().stream().sorted(Map.Entry.<FoodFamily, Double>comparingByValue()
			.reversed().thenComparing(Map.Entry::getKey)).toList();
		int visible = expanded ? ordered.size() : Math.min(3, ordered.size());
		for (var entry : ordered.subList(0, visible)) {
			FoodFamily family = entry.getKey();
			String name = key(family);
			var label = Component.translatable(name).withStyle(ChatFormatting.GREEN);
			double value = entry.getValue();
			if (family == FoodFamily.DAIRY || family == FoodFamily.CHOCOLATE) {
				label.append(Component.translatable(TOOLTIP + "health", number(value / 5)));
			} else {
				label.append(" +" + number(value) + "%");
			}
			if (family == FoodFamily.SUGAR && seconds > 30) label.append(" (0:30)");
			if (expanded) label.append(Component.literal(" · ").append(Component.translatable(name + ".effect"))
				.withStyle(ChatFormatting.GRAY));
			lines.add(label);
		}
		if (expanded) {
			lines.add(Component.translatable(TOOLTIP + "preparation", profile.ingredients(), profile.processes(),
				profile.processingPercent()).withStyle(ChatFormatting.GOLD));
		} else {
			int more = ordered.size() - visible;
			lines.add(Component.translatable(TOOLTIP + (more == 0 ? "details" : "more"), more).withStyle(ChatFormatting.GRAY));
		}
	}
}
