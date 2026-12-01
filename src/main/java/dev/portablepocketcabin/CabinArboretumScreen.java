package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.List;

/**
 * The planting board's screen (B-0023), on two pages chosen by tabs above it, like central storage's.
 * Plant shows the taught trees as a grid of saplings: clicking one plants it or stops planting it.
 * Teach has the slot for teaching saplings and its Teach button. The player's inventory is below both.
 */
final class CabinArboretumScreen extends AbstractContainerScreen<CabinArboretumMenu> {
	private static final int WIDTH = 176, HEIGHT = 222, GRID_X = 8, GRID_Y = 34, COLUMNS = 9, GRID_ROWS = 4, STATUS_Y = 114;
	private static final int PER_PAGE = COLUMNS * GRID_ROWS;
	private final List<Tab> tabs = new ArrayList<>();
	private Button teach, previous, next;
	private int page;

	CabinArboretumScreen(CabinArboretumMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		inventoryLabelX = CabinArboretumMenu.INVENTORY_X;
		inventoryLabelY = CabinArboretumMenu.INVENTORY_Y - 11;
	}

	@Override protected void init() {
		super.init();
		tabs.clear();
		tabs.add(addRenderableWidget(new Tab(0, Component.literal("Plant"), new ItemStack(Items.OAK_SAPLING), CabinArboretumMenu.PLANT_PAGE)));
		tabs.add(addRenderableWidget(new Tab(1, Component.literal("Teach"), new ItemStack(Items.WRITABLE_BOOK), CabinArboretumMenu.TEACH_PAGE)));
		teach = button("Teach", CabinArboretumMenu.SAPLING_X + 22, CabinArboretumMenu.SAPLING_Y - 1, 60, () -> action(CabinArboretumMenu.TEACH));
		previous = button("<", WIDTH - 52, 17, 20, () -> { page--; update(); });
		next = button(">", WIDTH - 28, 17, 20, () -> { page++; update(); });
		update();
	}

	private Button button(String label, int x, int y, int width, Runnable action) {
		return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(leftPos + x, topPos + y, width, 14).build());
	}

	private void action(int button) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button); }

	private List<CabinStationPayload.Entry> entries() {
		var entries = CabinStationClient.entries(menu.containerId);
		return entries == null ? List.of() : entries;
	}

	private int pages() { return Math.max(1, (entries().size() + PER_PAGE - 1) / PER_PAGE); }

	private void update() {
		page = Math.clamp(page, 0, pages() - 1);
		boolean planting = !menu.teaching();
		teach.visible = !planting;
		teach.active = menu.household() && menu.teachable();
		previous.visible = next.visible = planting && pages() > 1;
		previous.active = page > 0;
		next.active = page < pages() - 1;
	}

	@Override protected void containerTick() { super.containerTick(); update(); }

	/** The taught tree under the mouse on the Plant page, or -1. */
	private int treeAt(double x, double y) {
		if (menu.teaching() || !isHovering(GRID_X, GRID_Y, COLUMNS * 18, GRID_ROWS * 18, x, y)) return -1;
		int index = page * PER_PAGE + (int) (y - topPos - GRID_Y) / 18 * COLUMNS + (int) (x - leftPos - GRID_X) / 18;
		return index < entries().size() ? index : -1;
	}

	@Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int index = treeAt(event.x(), event.y());
		if (index >= 0 && event.button() == 0) {
			if (menu.household()) action(CabinArboretumMenu.CHOICE_BASE + index);
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int[] dx = {0, 4, imageWidth - 4}, dy = {0, 4, imageHeight - 4};
		int[] sx = {0, 4, 172}, sy = {0, 4, 162};
		int[] widths = {4, imageWidth - 8, 4}, heights = {4, imageHeight - 8, 4};
		for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++)
			graphics.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/gui/container/inventory.png"),
				leftPos + dx[x], topPos + dy[y], sx[x], sy[y], widths[x], heights[y], x == 1 ? 1 : 4, y == 1 ? 1 : 4, 256, 256);
		for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
			slot(graphics, CabinArboretumMenu.INVENTORY_X + col * 18, CabinArboretumMenu.INVENTORY_Y + row * 18);
		for (int col = 0; col < 9; col++) slot(graphics, CabinArboretumMenu.INVENTORY_X + col * 18, CabinArboretumMenu.INVENTORY_Y + 58);
		if (menu.teaching()) {
			slot(graphics, CabinArboretumMenu.SAPLING_X, CabinArboretumMenu.SAPLING_Y);
			return;
		}
		var entries = entries();
		int hovered = treeAt(mouseX, mouseY);
		for (int cell = 0; cell < PER_PAGE; cell++) {
			int x = GRID_X + cell % COLUMNS * 18, y = GRID_Y + cell / COLUMNS * 18;
			slot(graphics, x, y);
			int index = page * PER_PAGE + cell;
			if (index >= entries.size()) continue;
			var entry = entries.get(index);
			// A planted tree sits on green; the one under the mouse is lit like a hovered slot.
			if (entry.selected()) graphics.fill(leftPos + x, topPos + y, leftPos + x + 16, topPos + y + 16, 0xff5b9c3c);
			graphics.fakeItem(entry.icon(), leftPos + x, topPos + y);
			if (index == hovered) graphics.fill(leftPos + x, topPos + y, leftPos + x + 16, topPos + y + 16, 0x80ffffff);
		}
	}

	private void slot(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("container/slot"), leftPos + x - 1, topPos + y - 1, 18, 18);
	}

	@Override protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		graphics.text(font, title, 8, 6, 0xff404040, false);
		if (menu.teaching()) {
			graphics.text(font, "Place " + CabinArboretumPlanting.TEACH_COST + " saplings of one tree", 8, 22, 0xff404040, false);
			graphics.text(font, "to teach it to the grove:", 8, 32, 0xff404040, false);
			graphics.text(font, font.plainSubstrByWidth(menu.status(), WIDTH - 16), 8, 74, 0xff404040, false);
		} else {
			String header = entries().isEmpty() ? "No trees taught yet" : "Planting " + menu.selectedCount() + " of " + menu.limit();
			graphics.text(font, header, 8, 21, 0xff404040, false);
			if (pages() > 1) graphics.text(font, (page + 1) + "/" + pages(), WIDTH - 76, 21, 0xff404040, false);
			graphics.text(font, font.plainSubstrByWidth(menu.status(), WIDTH - 16), 8, STATUS_Y, 0xff404040, false);
		}
		graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xff404040, false);
	}

	@Override protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);
		int index = treeAt(mouseX, mouseY);
		if (index >= 0) {
			var entry = entries().get(index);
			String name = entry.title().replace(": planting", "");
			graphics.setTooltipForNextFrame(Component.literal(entry.selected() ? name + ": planting. Click to stop." : name + ": click to plant."), mouseX, mouseY);
		} else if (isHovering(8, menu.teaching() ? 74 : STATUS_Y, WIDTH - 16, 9, mouseX, mouseY)) {
			graphics.setTooltipForNextFrame(Component.literal(menu.status()), mouseX, mouseY);
		}
	}

	/** A page tab above the window, drawn like central storage's tabs. */
	private final class Tab extends AbstractButton {
		private final int index;
		private final ItemStack icon;
		private final int button;

		Tab(int index, Component name, ItemStack icon, int button) {
			super(leftPos + index * 28, topPos - 28, 28, 28, name);
			this.index = index;
			this.icon = icon;
			this.button = button;
			setTooltip(Tooltip.create(name));
		}

		private boolean selected() { return menu.teaching() == (button == CabinArboretumMenu.TEACH_PAGE); }

		@Override public void onPress(net.minecraft.client.input.InputWithModifiers input) {
			if (!selected()) { page = 0; action(button); }
		}

		@Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("container/creative_inventory/tab_top_"
				+ (selected() ? "selected" : "unselected") + "_" + (index + 1)), getX(), getY(), 28, 28);
			graphics.fakeItem(icon, getX() + 6, getY() + 6);
		}

		@Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
	}
}
