package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import java.util.List;

/**
 * The planting board's screen (B-0023): a slot for teaching saplings with its Teach button at the top, the taught
 * trees below it, each with its sapling, and the player's inventory at the bottom.
 */
final class CabinArboretumScreen extends AbstractContainerScreen<CabinArboretumMenu> {
	private static final int WIDTH = 176, HEIGHT = 266, ROWS = 4, ROW_HEIGHT = 20, LIST_X = 28, LIST_Y = 92, LIST_WIDTH = 140;
	private static final int STATUS_Y = 63, HEADER_Y = 80;
	private final Button[] rows = new Button[ROWS];
	private Button teach, previous, next;
	private int page;

	CabinArboretumScreen(CabinArboretumMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, WIDTH, HEIGHT);
		inventoryLabelX = CabinArboretumMenu.INVENTORY_X;
		inventoryLabelY = CabinArboretumMenu.INVENTORY_Y - 11;
	}

	@Override protected void init() {
		super.init();
		teach = button("Teach", CabinArboretumMenu.SAPLING_X + 22, CabinArboretumMenu.SAPLING_Y - 1, 60, () -> action(CabinArboretumMenu.TEACH));
		previous = button("<", WIDTH - 58, HEADER_Y - 5, 24, () -> { page--; update(); });
		next = button(">", WIDTH - 32, HEADER_Y - 5, 24, () -> { page++; update(); });
		for (int i = 0; i < ROWS; i++) {
			final int index = i;
			rows[i] = button("", LIST_X, LIST_Y + i * ROW_HEIGHT, LIST_WIDTH,
				() -> action(CabinArboretumMenu.CHOICE_BASE + page * ROWS + index));
		}
		update();
	}

	private Button button(String label, int x, int y, int width, Runnable action) {
		return addRenderableWidget(Button.builder(Component.literal(label), b -> action.run()).bounds(leftPos + x, topPos + y, width, 18).build());
	}

	private void action(int button) { minecraft.gameMode.handleInventoryButtonClick(menu.containerId, button); }

	private List<CabinStationPayload.Entry> entries() {
		var entries = CabinStationClient.entries(menu.containerId);
		return entries == null ? List.of() : entries;
	}

	private void update() {
		var entries = entries();
		int pages = Math.max(1, (entries.size() + ROWS - 1) / ROWS);
		page = Math.clamp(page, 0, pages - 1);
		previous.visible = next.visible = pages > 1;
		previous.active = page > 0;
		next.active = page < pages - 1;
		teach.active = menu.household() && menu.teachable();
		for (int i = 0; i < ROWS; i++) {
			int index = page * ROWS + i;
			rows[i].visible = index < entries.size();
			if (index >= entries.size()) continue;
			var entry = entries.get(index);
			rows[i].setMessage(Component.literal(font.plainSubstrByWidth(entry.title(), LIST_WIDTH - 12)));
			rows[i].active = menu.household();
			rows[i].setTooltip(Tooltip.create(Component.literal(entry.selected() ? "Stop planting " + entry.title().replace(": planting", "")
				: "Plant " + entry.title())));
		}
	}

	@Override protected void containerTick() { super.containerTick(); update(); }

	@Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		int[] dx = {0, 4, imageWidth - 4}, dy = {0, 4, imageHeight - 4};
		int[] sx = {0, 4, 172}, sy = {0, 4, 162};
		int[] widths = {4, imageWidth - 8, 4}, heights = {4, imageHeight - 8, 4};
		for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++)
			graphics.blit(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("textures/gui/container/inventory.png"),
				leftPos + dx[x], topPos + dy[y], sx[x], sy[y], widths[x], heights[y], x == 1 ? 1 : 4, y == 1 ? 1 : 4, 256, 256);
		slot(graphics, CabinArboretumMenu.SAPLING_X, CabinArboretumMenu.SAPLING_Y);
		for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++)
			slot(graphics, CabinArboretumMenu.INVENTORY_X + col * 18, CabinArboretumMenu.INVENTORY_Y + row * 18);
		for (int col = 0; col < 9; col++) slot(graphics, CabinArboretumMenu.INVENTORY_X + col * 18, CabinArboretumMenu.INVENTORY_Y + 58);
		// A line between teaching and the taught trees.
		graphics.fill(leftPos + 8, topPos + HEADER_Y - 8, leftPos + WIDTH - 8, topPos + HEADER_Y - 7, 0xff8b8b8b);
		var entries = entries();
		for (int i = 0; i < ROWS; i++) {
			int index = page * ROWS + i;
			if (index >= entries.size()) break;
			var entry = entries.get(index);
			int x = leftPos + 8, y = topPos + LIST_Y + i * ROW_HEIGHT;
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("container/slot"), x - 1, y, 18, 18);
			if (entry.selected()) graphics.fill(x, y + 1, x + 16, y + 17, 0x8040a040);
			graphics.fakeItem(entry.icon(), x, y + 1);
		}
	}

	private void slot(GuiGraphicsExtractor graphics, int x, int y) {
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("container/slot"), leftPos + x - 1, topPos + y - 1, 18, 18);
	}

	@Override protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		graphics.text(font, title, 8, 6, 0xff404040, false);
		graphics.text(font, "Place " + CabinArboretumPlanting.TEACH_COST + " saplings of one tree", 8, 18, 0xff404040, false);
		graphics.text(font, "to teach it to the grove:", 8, 27, 0xff404040, false);
		graphics.text(font, font.plainSubstrByWidth(menu.status(), WIDTH - 16), 8, STATUS_Y, 0xff404040, false);
		String header = entries().isEmpty() ? "Taught trees: none yet" : "Planting " + menu.selectedCount() + " of " + menu.limit();
		graphics.text(font, header, 8, HEADER_Y, 0xff404040, false);
		graphics.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xff404040, false);
	}

	@Override protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);
		if (isHovering(8, STATUS_Y, WIDTH - 16, 9, mouseX, mouseY))
			graphics.setTooltipForNextFrame(Component.literal(menu.status()), mouseX, mouseY);
	}
}
