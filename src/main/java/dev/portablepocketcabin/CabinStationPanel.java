package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;

public interface CabinStationPanel {
	boolean cabin$panelOnly();

	/** Whether this screen shows a cabin station's recipe panel. */
	boolean cabin$panelActive();

	/** Draws the recipe panel, for screens that do not render through the container screen's own render method. */
	void cabin$drawPanel(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick);
}
