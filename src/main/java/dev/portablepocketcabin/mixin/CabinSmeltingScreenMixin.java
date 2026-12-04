package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CabinStationPanel;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Recipe-book screens, such as the furnace's, render without the container screen's own render method, so the
 * smelting room's recipe panel is drawn here (B-0040). While it shows, the vanilla recipe book's button is hidden.
 */
@Mixin(AbstractRecipeBookScreen.class)
abstract class CabinSmeltingScreenMixin {
	@Inject(method = "extractRenderState", at = @At("HEAD"))
	private void cabin$hideBook(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (!(this instanceof CabinStationPanel panel) || !panel.cabin$panelActive()) return;
		for (var child : ((net.minecraft.client.gui.screens.Screen) (Object) this).children())
			if (child instanceof ImageButton button) { button.visible = false; button.active = false; }
	}

	@Inject(method = "extractRenderState", at = @At("RETURN"))
	private void cabin$panel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		if (this instanceof CabinStationPanel panel && panel.cabin$panelActive()) panel.cabin$drawPanel(graphics, mouseX, mouseY, partialTick);
	}
}
