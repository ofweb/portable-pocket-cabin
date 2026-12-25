package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class LoadoutScreen extends AbstractContainerScreen<LoadoutMenu> {
	private Button ignore,repair;
	private final ItemStack marker = new ItemStack(Items.BARRIER);
	LoadoutScreen(LoadoutMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, LoadoutMenu.WIDTH, LoadoutMenu.HEIGHT);
	}
	@Override protected void init() {
		super.init();
		repair=addRenderableWidget(Button.builder(Component.empty(), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId,LoadoutMenu.REPAIR))
			.bounds(leftPos+195,topPos+17,20,20).tooltip(Tooltip.create(Component.literal(
				"Repairs: click a gear deposit to cycle the durability threshold. Right-click goes back. Click the anvil again to finish."))).build());
		repair.visible=menu.repairs();
		ignore = button(7,46,"Ignore",LoadoutMenu.IGNORE,"Toggle empty slots above. Ignored positions stay untouched on entry.");
		button(55,41,"Reset",LoadoutMenu.RESET,"Discard changes and restore the saved deposits.");
		button(98,43,"Pause",LoadoutMenu.OFF,"Save deposits and withdrawals with automatic entry refresh off.");
		button(143,74,"Save & use",LoadoutMenu.SAVE,"Leave these items here. On entry, fill from separate stock and store extras.");
	}
	private Button button(int x,int width,String label,int id,String hint) {
		return addRenderableWidget(Button.builder(Component.literal(label), b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
			.bounds(leftPos+x,topPos+195,width,20).tooltip(Tooltip.create(Component.literal(hint))).build());
	}
	@Override protected void containerTick() {
		super.containerTick();
		repair.visible=menu.repairs();
		ignore.setMessage(Component.literal(menu.marking() ? "Done" : "Ignore"));
	}
	@Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float tick) {
		CookingScreen.panel(graphics,leftPos,topPos,imageWidth,imageHeight);
		for (var slot : menu.slots) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("container/slot"),
				leftPos+slot.x-1,topPos+slot.y-1,18,18);
			if (slot.index < LoadoutMenu.SIZE && menu.ignored(slot.index)) {
				graphics.fakeItem(marker,leftPos+slot.x,topPos+slot.y);
				if (isHovering(slot.x,slot.y,16,16,mouseX,mouseY))
					graphics.setTooltipForNextFrame(Component.literal("Ignored on entry. Right-click to restore."),mouseX,mouseY);
			}
		}
		if (menu.selection() >= 0) {
			var slot = menu.getSlot(LoadoutMenu.SIZE + menu.selection());
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("container/slot_highlight_front"),
				leftPos+slot.x-4,topPos+slot.y-4,24,24);
		}
	}
	@Override public void extractRenderState(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float tick) {
		super.extractRenderState(graphics,mouseX,mouseY,tick);
		if (!menu.repairing()) return;
		for (int i=0;i<LoadoutMenu.SIZE;i++) {
			var slot=menu.getSlot(i);
			if (!slot.getItem().isDamageableItem() || menu.ignored(i)) continue;
			int n=menu.threshold(i);
			if (!slot.getItem().has(net.minecraft.core.component.DataComponents.REPAIRABLE)) continue;
			String text=n==0 ? "-" : Integer.toString(n);
			graphics.text(font,text,leftPos+slot.x+16-font.width(text),topPos+slot.y+8,0xffffffff,true);
		}
	}
	@Override protected void extractLabels(GuiGraphicsExtractor graphics,int mouseX,int mouseY) {
		graphics.text(font,menu.enabled() ? "Loadout deposits (on)" : "Loadout deposits (off)",8,6,0xff404040,false);
		if (menu.repairs()) graphics.fakeItem(new ItemStack(Items.ANVIL),197,19);
		graphics.text(font,menu.repairing() ? "Click gear to set repair threshold (%)" : menu.marking() ? "Click empty slots above to ignore" :
			menu.selection() < 0 ? "Your inventory after saving" : "Place above • right-click for one",8,100,0xff404040,false);
	}
}
