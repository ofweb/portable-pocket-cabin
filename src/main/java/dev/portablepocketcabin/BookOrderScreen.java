package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** A price preview and an independent collection desk. No display item is a real container slot. */
final class BookOrderScreen extends AbstractContainerScreen<BookOrderMenu> {
	private static final int WIDTH = 224, HEIGHT = 170, TEXT = 0xff404040;
	private int selected;
	private Button pay, collect;

	BookOrderScreen(BookOrderMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
	}

	@Override protected void init() {
		super.init();
		button(Component.literal("<"), 9, 29, 20, () -> change(-1));
		button(Component.literal(">"), WIDTH - 29, 29, 20, () -> change(1));
		pay = button(Component.empty(), 9, 75, WIDTH - 18, () -> action(BookOrderMenu.BUY + selected));
		collect = button(label("collect"), 9, 142, WIDTH - 18, () -> action(BookOrderMenu.COLLECT));
		update();
	}

	private Button button(Component text, int x, int y, int width, Runnable onPress) {
		return addRenderableWidget(Button.builder(text, b -> onPress.run()).bounds(leftPos + x, topPos + y, width, 20).build());
	}

	private void action(int id) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id); }
	private void change(int step) {
		selected = Math.floorMod(selected + step, BookVendors.CATALOGUE.size());
		update();
	}
	private BookVendors.Book choice() { return BookVendors.CATALOGUE.get(selected); }
	private static Component label(String key, Object... args) {
		return Component.translatable("bookstall.portable_pocket_cabin." + key, args);
	}

	private void update() {
		int cost = choice().orderCost(menu.master());
		pay.active = menu.tier() >= 4 && !menu.busy() && menu.emeralds() >= cost;
		pay.setMessage(label(menu.tier() == 0 ? "absent" : menu.tier() < 4 ? "expert" : menu.busy() ? "busy" :
			menu.emeralds() < cost ? "short" : "buy", cost));
		collect.active = menu.pending() > 0 && menu.seconds() == 0;
		collect.setMessage(menu.seconds() > 0 ? label("wait", menu.seconds() / 60, menu.seconds() % 60) : label("collect"));
	}

	@Override protected void containerTick() { super.containerTick(); update(); }
	@Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
		CookingScreen.panel(graphics, leftPos, topPos, WIDTH, HEIGHT);
	}
	@Override protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		graphics.text(font, title, 9, 10, TEXT, false);
		graphics.fakeItem(new ItemStack(Items.EMERALD), WIDTH - 50, 6);
		graphics.text(font, Integer.toString(menu.emeralds()), WIDTH - 32, 10, TEXT, false);
		graphics.text(font, label("cost", choice().orderCost(menu.master()), menu.master() ? 2 : 3), 34, 57, TEXT, false);
		graphics.text(font, label("orders", menu.pending()), 9, 105, TEXT, false);
		if (menu.pending() == 0) graphics.text(font, label("pickup"), 9, 124, TEXT, false);
	}
	@Override public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float tick) {
		super.extractRenderState(graphics, mouseX, mouseY, tick);
		book(graphics, choice(), 34, 31, mouseX, mouseY);
		if (menu.pending() > 0) book(graphics, menu.next(), 9, 120, mouseX, mouseY);
	}

	private void book(GuiGraphicsExtractor graphics, BookVendors.Book book, int x, int y, int mouseX, int mouseY) {
		var stack = new ItemStack(book.item);
		graphics.fakeItem(stack, leftPos + x, topPos + y);
		graphics.text(font, stack.getHoverName(), leftPos + x + 20, topPos + y + 4, TEXT, false);
		if (isHovering(x, y, 16, 16, mouseX, mouseY)) graphics.setTooltipForNextFrame(font, stack, mouseX, mouseY);
	}
}
