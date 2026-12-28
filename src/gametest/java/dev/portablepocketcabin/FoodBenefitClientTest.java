package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Exercise the real synchronized recipe collection and the tooltip callback with and without Shift. */
final class FoodBenefitClientTest {
	static void run(ClientGameTestContext context) {
		context.runOnClient(client -> CookbookScreen.open());
		context.waitForScreen(CookbookScreen.class);
		context.runOnClient(client -> {
			var screen = (CookbookScreen) client.gui.screen();
			var recipes = CookbookAvailability.recipes(client.level.recipeAccess().getSynchronizedRecipes().recipes());
			var id = PortablePocketCabin.id("cooking/counter/salmon_nigiri");
			var salmon = recipes.stream().filter(r -> r.id().identifier().equals(id)).findFirst().orElseThrow().value();
			if (!screen.matches(salmon, "+aquatic") || !screen.matches(salmon, "underwater") || screen.matches(salmon, "+strength"))
				throw new AssertionError("Salmon nigiri should match Aquatic but not Strength");
			screen.select(id);
		});
		checkTooltip(context, false);
		context.getInput().holdShift();
		context.waitTick();
		checkTooltip(context, true);
		context.getInput().releaseShift();
		context.runOnClient(client -> client.gui.setScreen(null));
	}

	private static void checkTooltip(ClientGameTestContext context, boolean detailed) {
		context.runOnClient(client -> {
			var stack = Seasoning.apply(new ItemStack(CookingPlants.item("salmon_nigiri")), Seasoning.WELL_BALANCED);
			var lines = stack.getTooltipLines(Item.TooltipContext.of(client.level), client.player, TooltipFlag.NORMAL)
				.stream().map(Component::getString).toList();
			if (!lines.contains("Well balanced") || lines.stream().noneMatch(s -> s.contains("Aquatic"))
				|| lines.stream().noneMatch(s -> s.contains(detailed ? "ingredients" : "[Shift]"))
				|| lines.stream().anyMatch(s -> s.contains("portable_pocket_cabin.") || s.contains("%s")))
				throw new AssertionError("Unexpected food benefits " + lines);
		});
	}
}
