package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ChestMenu;

/** Vanilla six-row container with a live title for the selected management page. */
final class LivestockScreen extends ContainerScreen {
	LivestockScreen(ChestMenu menu,Inventory inventory,Component title) { super(menu,inventory,title); }
	@Override protected void extractLabels(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
		var box=menu.getContainer();
		String heading=title.getString();
		for(int i=0;i<9;i++) {
			var icon=box.getItem(i);
			if(!icon.getOrDefault(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,false)) continue;
			heading=icon.getHoverName().getString();
			if(i<7 && !box.getItem(12).isEmpty()) heading+="   "+box.getItem(12).getHoverName().getString();
			if(i==7) heading+="   "+box.getItem(21).getHoverName().getString();
			break;
		}
		graphics.text(font,font.plainSubstrByWidth(heading,160),8,6,0xff404040,false);
		graphics.text(font,playerInventoryTitle,inventoryLabelX,inventoryLabelY,0xff404040,false);
	}
}
