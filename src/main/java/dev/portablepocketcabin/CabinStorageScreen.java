package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class CabinStorageScreen extends AbstractContainerScreen<CabinStorageMenu> {
	private Tab liquidTab;
	private final List<Button> liquidButtons = new ArrayList<>();
	private final List<Integer> vessels = new ArrayList<>();
	private int liquid;
	private boolean liquids() { return selected == categories.size()+5; }
	void showLiquids() { select(categories.size()+5); }
	private void liquidWidgets() {
		int id = categories.size()+5;
		liquidTab = addRenderableWidget(new Tab(id, tabName(id), new ItemStack(Items.WATER_BUCKET)));
		liquidTab.visible = menu.liquidLevel() > 0;
		liquidButtons.clear();
		button("Fill", 8, 63, 42, "Fill one empty bucket or bottle into your inventory");
		button("Drain", 51, 63, 42, "Drain one container and store the empty");
		button("Auto", 96, 63, 49, "Automatically drain player deposits of this liquid");
		button("Lock", 146, 63, 41, "Protect this liquid from automation");
		button("-", 8, 99, 18, "Reduce reserve (Shift for 64)");
		button("+", 74, 99, 18, "Increase reserve (Shift for 64)");
		button("-", 101, 99, 18, "Reduce automatic collection limit (zero disables limit)");
		button("+", 169, 99, 18, "Increase automatic collection limit (Shift for 64)");
		button("<", 148, 3, 19, "Previous liquid");
		button(">", 168, 3, 19, "Next liquid");
	}
	private void button(String label, int x, int y, int width, String hint) {
		int action = liquidButtons.size();
		var widget = addRenderableWidget(Button.builder(Component.literal(label), button -> {
			if (action >= 8) cycle(action == 8 ? -1 : 1);
			else if (!vessels.isEmpty()) minecraft.gameMode.handleInventoryButtonClick(menu.containerId,
				CabinStorageMenu.LIQUID_BASE + liquid * 16 + action + (action >= 4 && minecraft.hasShiftDown() ? 4 : 0));
		}).bounds(leftPos+x, topPos+y, width, 16).tooltip(Tooltip.create(Component.literal(hint))).build());
		widget.visible = false;
		liquidButtons.add(widget);
	}
	private void filterLiquids() {
		vessels.clear();
		String query = search.getValue().toLowerCase(Locale.ROOT);
		for (int i=0; i<LiquidStorage.vessels().size(); i++) {
			var name = LiquidStorage.vessels().get(i).filled().getHoverName().getString();
			if (name.toLowerCase(Locale.ROOT).contains(query)) vessels.add(i);
		}
		vessels.sort(Comparator.comparing(i -> menu.tank(i).amount() == 0));
		if (!vessels.isEmpty()) liquid = vessels.getFirst();
		updateLiquids();
	}
	private void cycle(int step) {
		if (!vessels.isEmpty()) liquid = vessels.get(Math.floorMod(vessels.indexOf(liquid) + step, vessels.size()));
		updateLiquids();
	}
	private void updateLiquids() {
		liquidTab.visible = menu.liquidLevel() > 0;
		for (int i=0; i<liquidButtons.size(); i++) {
			var button = liquidButtons.get(i);
			button.visible = liquids() && !vessels.isEmpty();
			button.active = i >= 8 || menu.getCarried().isEmpty() && (i < 2 || menu.liquidOwner());
		}
		if (!liquids() || vessels.isEmpty()) return;
		var tank = menu.tank(liquid);
		liquidButtons.get(2).setMessage(Component.literal(tank.autoEmpty() ? "Auto on" : "Auto off"));
		liquidButtons.get(3).setMessage(Component.literal(tank.locked() ? "Unlock" : "Lock"));
	}
	private void drawLiquids(GuiGraphicsExtractor graphics) {
		if (vessels.isEmpty()) {
			graphics.text(font, "No matching liquids", leftPos+9, topPos+32, 0xff404040, false);
			return;
		}
		var vessel = LiquidStorage.vessels().get(liquid);
		var tank = menu.tank(liquid);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/slot"), leftPos+8, topPos+31, 18, 18);
		graphics.fakeItem(vessel.filled(), leftPos+9, topPos+32);
		String name = vessel.filled().getHoverName().getString();
		graphics.text(font, font.plainSubstrByWidth(name,155), leftPos+31, topPos+31, 0xff404040, false);
		graphics.text(font, tank.amount()/3+" buckets + "+tank.amount()%3+" bottles", leftPos+31, topPos+43, 0xff404040, false);
		graphics.text(font, "Reserve", leftPos+29, topPos+86, 0xff404040, false);
		graphics.text(font, "Collect to", leftPos+121, topPos+86, 0xff404040, false);
		String reserve = volume(tank.reserve(),vessel.units());
		String cap = tank.cap() == 0 ? "All" : volume(tank.cap(),vessel.units());
		graphics.text(font, reserve, leftPos+50-font.width(reserve)/2, topPos+103, 0xff404040, false);
		graphics.text(font, cap, leftPos+144-font.width(cap)/2, topPos+103, 0xff404040, false);
	}
	private static String volume(int amount, int units) {
		int count = amount/units;
		String value = count >= 1000000 ? count/1000000 + "M" : count >= 10000 ? count/1000 + "k" : Integer.toString(count);
		return value + (units == 1 ? " bt" : " bkt") + (amount%units == 0 ? "" : "+");
	}

	private EditBox search;
	private net.minecraft.client.gui.components.Button inbox, loadout, automation, protectedItems;
	private List<CreativeModeTab> categories = List.of();
	private final Map<Item, Integer> order = new HashMap<>();
	private final List<Map<Item, Integer>> categoryOrders = new ArrayList<>();
	private final Set<Item> categorised = new HashSet<>();
	private final List<Integer> filtered = new ArrayList<>();
	private int selected;
	private int row;
	private boolean scrolling;

	CabinStorageScreen(CabinStorageMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, CabinStorageLayout.WIDTH, CabinStorageLayout.HEIGHT);
	}
	@Override protected void init() {
		super.init();
		CreativeModeTabs.tryRebuildTabContents(minecraft.level.enabledFeatures(), false, minecraft.level.registryAccess());
		categories = CreativeModeTabs.tabs().stream().filter(tab -> tab.getType() == CreativeModeTab.Type.CATEGORY).toList();
		order.clear();
		categorised.clear();
		categoryOrders.clear();
		for (var tab : categories) {
			var categoryOrder = new HashMap<Item, Integer>();
			for (var stack : tab.getDisplayItems()) {
				categoryOrder.putIfAbsent(stack.getItem(), categoryOrder.size());
				order.putIfAbsent(stack.getItem(), order.size());
				categorised.add(stack.getItem());
			}
			categoryOrders.add(categoryOrder);
		}
		search = addRenderableWidget(new EditBox(font, leftPos + 9, topPos + 5, 112, 14, Component.literal("Search")));
		protectedItems = addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal("Protected"),
			button -> select(selected==0 ? categories.size()+4 : 0))
			.bounds(leftPos+124,topPos+2,63,17).build());
		search.setMaxLength(80);
		search.setHint(Component.literal("Search"));
		search.setResponder(value -> { row = 0; if (liquids()) filterLiquids(); else rebuild(); });
		for (int i = 0; i < categories.size() + 4; i++) {
			final int index = i;
			addRenderableWidget(new Tab(index, tabName(index), tabIcon(index)));
		}
		inbox = addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal("Inbox"),
			button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 2))
			.bounds(leftPos + 139, topPos + 38, 48, 20).build());
		inbox.visible = false;
		loadout = addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal("Loadout"),
			button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 3))
			.bounds(leftPos + 123, topPos + 1, 64, 18).build());
		loadout.visible = false;
		automation = addRenderableWidget(net.minecraft.client.gui.components.Button.builder(Component.literal("Automation"),
			button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId,4))
			.bounds(leftPos+8,topPos+1,110,18).build());
		automation.visible=false;
		liquidWidgets();
		selected = 0;
		menu.inventoryTab = false;
		rebuild();
	}
	private Component tabName(int index) {
		if (index == categories.size()+5) return Component.literal("Liquids");
		if (index == categories.size() + 4) return Component.literal("Protected");
		if (index == categories.size() + 3) return Component.literal("Just removed");
		if (index == 0) return Component.literal("Search");
		if (index <= categories.size()) return categories.get(index - 1).getDisplayName();
		return Component.literal(index == categories.size() + 1 ? "Miscellaneous" : "Inventory");
	}
	private ItemStack tabIcon(int index) {
		if (index == categories.size() + 3) return new ItemStack(Items.HOPPER);
		if (index == 0) return new ItemStack(Items.COMPASS);
		if (index <= categories.size()) return categories.get(index - 1).getIconItem();
		return new ItemStack(index == categories.size() + 1 ? Items.CHEST : Items.PLAYER_HEAD);
	}
	void select(int index) {
		selected = index;
		row = 0;
		menu.inventoryTab = index == categories.size() + 2;
		minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.inventoryTab ? 1 : 0);
		search.visible = index == 0 || liquids();
		search.setHint(Component.literal(liquids() ? "Search liquids" : "Search"));
		if (liquids()) {
			search.setValue("");
			filterLiquids();
		}
		updateLiquids();
		protectedItems.visible=index==0 || index==categories.size()+4;
		protectedItems.setMessage(Component.literal(index==0 ? "Protected" : "All"));
		rebuild();
	}
	void searchFor(String value) { select(0); search.setValue(value); }

	private void rebuild() {
		filtered.clear();
		if (liquids()) return;
		for (int i = 0; i < menu.entryCount(); i++) {
			ItemStack stack = menu.slots.get(i).getItem();
			if (stack.isEmpty()) continue;
			String query = search.getValue().toLowerCase(Locale.ROOT);
			boolean matches = selected == categories.size()+4 ? menu.protection(i)>0 : selected == categories.size() + 3 ? menu.recent(i) : selected == 0 ? query.isEmpty()
				|| net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).toString().contains(query)
				|| getTooltipFromContainerItem(stack).stream().anyMatch(line -> line.getString().toLowerCase(Locale.ROOT).contains(query))
				: selected <= categories.size() ? categories.get(selected - 1).getDisplayItems().stream()
					.anyMatch(value -> value.getItem() == stack.getItem())
				: !categorised.contains(stack.getItem());
			if (matches) filtered.add(i);
		}
		var selectedOrder = selected > 0 && selected <= categories.size() ? categoryOrders.get(selected - 1) : order;
		filtered.sort(Comparator.<Integer>comparingInt(index -> selectedOrder.getOrDefault(menu.slots.get(index).getItem().getItem(), Integer.MAX_VALUE))
			.thenComparing(index -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(menu.slots.get(index).getItem().getItem()).toString()));
		row = Math.min(row, maxRow());
	}
	List<ItemStack> visibleEntries() { return filtered.stream().map(index -> menu.slots.get(index).getItem().copy()).toList(); }
	private int maxRow() { return Math.max(0, (filtered.size() + 8) / 9 - 5); }
	@Override protected void containerTick() {
		super.containerTick();
		updateLiquids();
		automation.visible = menu.inventoryTab;
		automation.active = menu.getCarried().isEmpty();
		loadout.visible = menu.inventoryTab;
		loadout.active = menu.getCarried().isEmpty();
		inbox.visible = menu.inventoryTab && menu.inbox();
		inbox.active = menu.getCarried().isEmpty();
		rebuild();
	}
	@Override public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		background(graphics);
		graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("hud/experience_bar_background"), leftPos + 9, topPos + 21, 162, 5);
		int filled = liquids() && menu.liquidLevel()>0 ? (int)(162L * menu.liquidUsed() / LiquidStorage.capacity(menu.liquidLevel())) : menu.capacity() == 0 ? 0 : 162 * menu.used() / menu.capacity();
		if (filled > 0) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("hud/experience_bar_progress"),
			162, 5, 0, 0, leftPos + 9, topPos + 21, filled, 5);
		if (liquids()) drawLiquids(graphics);
		else if (!menu.inventoryTab) {
			for (int i = 0; i < 45; i++) {
				int x = leftPos + 9 + i % 9 * 18;
				int y = topPos + 28 + i / 9 * 18;
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/slot"), x - 1, y - 1, 18, 18);
				int entry = row * 9 + i;
				if (entry < filtered.size()) {
					ItemStack stack = menu.slots.get(filtered.get(entry)).getItem();
					graphics.fakeItem(stack, x, y);
					if (menu.protection(filtered.get(entry))>0)
						graphics.blitSprite(RenderPipelines.GUI_TEXTURED,sprite("widget/locked_button"),x-1,y-1,8,8);
					int quantity = menu.quantity(filtered.get(entry));
					graphics.itemDecorations(font, stack, x, y, quantity == 1 ? null
						: quantity >= 1000 ? quantity / 1000 + "k" : Integer.toString(quantity));
				}
			}
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/creative_inventory/scroller"),
				leftPos + 176, topPos + 28 + (maxRow() == 0 ? 0 : 73 * row / maxRow()), 12, 15);
		} else {
			for (int i = 0; i < 5; i++) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/slot"),
				leftPos + (i == 4 ? 116 : 8 + i * 18), topPos + 39, 18, 18);
			for (int i = 0; i < 27; i++) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/slot"),
				leftPos + 8 + i % 9 * 18, topPos + 67 + i / 9 * 18, 18, 18);
		}
		for (int i = 0; i < 9; i++) graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/slot"),
			leftPos + 8 + i * 18, topPos + 125, 18, 18);
	}
	@Override protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		if (selected != 0 && !menu.inventoryTab && !liquids()) graphics.text(font, tabName(selected), 9, 7, 0xff404040, false);
	}
	@Override protected void extractTooltip(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
		super.extractTooltip(graphics, mouseX, mouseY);
		if (liquids()) {
			if (isHovering(9,21,162,5,mouseX,mouseY)) graphics.setTooltipForNextFrame(Component.literal(
				menu.liquidUsed()+" / "+LiquidStorage.capacity(menu.liquidLevel())+" bottles shared (3 per bucket)"),mouseX,mouseY);
			if (!vessels.isEmpty() && isHovering(8,84,180,13,mouseX,mouseY)) {
				var tank = menu.tank(liquid);
				graphics.setTooltipForNextFrame(Component.literal(mouseX-leftPos < 96 ? "Reserve "+tank.reserve()+" bottles"
					: tank.cap()==0 ? "No collection limit" : "Collect up to "+tank.cap()+" bottles"), mouseX, mouseY);
			}
			if (!vessels.isEmpty() && isHovering(8,31,18,18,mouseX,mouseY))
				graphics.setTooltipForNextFrame(LiquidStorage.vessels().get(liquid).filled().getHoverName(),mouseX,mouseY);
			return;
		}
		if (isHovering(9, 21, 162, 5, mouseX, mouseY))
			graphics.setTooltipForNextFrame(Component.literal(menu.used() + " / " + menu.capacity() + " stack slots"), mouseX, mouseY);
		int index = gridIndex(mouseX, mouseY);
		if (index >= 0 && index < filtered.size()) {
			var tooltip = new ArrayList<>(getTooltipFromContainerItem(menu.slots.get(filtered.get(index)).getItem()));
			tooltip.add(Component.literal("Stored: " + menu.quantity(filtered.get(index))));
			int lock=menu.protection(filtered.get(index));
			if (lock>0) tooltip.add(Component.literal(List.of("","Protected","For loadout","Protected from production").get(lock)));
			var item = menu.slots.get(filtered.get(index)).getItem();
			if (!ProductionPolicy.supportsTemplate(item))
				tooltip.add(Component.literal(ProductionPolicy.special(item)
					? "Custom or special item. No template saved." : "No template profile for this mod."));
			tooltip.add(Component.literal("Ctrl-click for automation"));
			graphics.setComponentTooltipForNextFrame(font, tooltip, mouseX, mouseY);
		}
	}
	private int gridIndex(double x, double y) {
		if (liquids() || menu.inventoryTab || !isHovering(9, 28, 162, 90, x, y)) return -1;
		return row * 9 + (int)(x - leftPos - 9) / 18 + (int)(y - topPos - 28) / 18 * 9;
	}
	@Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		int index = gridIndex(event.x(), event.y());
		if (index >= 0 && (event.button() == 0 || event.button() == 1)) {
			if (index >= filtered.size() && menu.getCarried().isEmpty()) return true;
			int slot = index < filtered.size() ? filtered.get(index) : 0;
			if (event.hasControlDown() && menu.getCarried().isEmpty()) {
				minecraft.gameMode.handleInventoryButtonClick(menu.containerId,16+slot);
				return true;
			}
			minecraft.gameMode.handleContainerInput(menu.containerId, slot, event.button(),
				event.hasShiftDown() ? ContainerInput.QUICK_MOVE : ContainerInput.PICKUP, minecraft.player);
			return true;
		}
		if (!liquids() && !menu.inventoryTab && isHovering(176, 28, 12, 90, event.x(), event.y())) {
			scrolling = true;
			scrollTo(event.y());
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}
	private void scrollTo(double y) {
		row = Math.clamp((int)Math.round((y - topPos - 35) / 73 * maxRow()), 0, maxRow());
	}
	@Override public boolean mouseDragged(MouseButtonEvent event, double x, double y) {
		if (scrolling) { scrollTo(event.y()); return true; }
		return super.mouseDragged(event, x, y);
	}
	@Override public boolean mouseReleased(MouseButtonEvent event) {
		scrolling = false;
		return super.mouseReleased(event);
	}

	@Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
		if (liquids()) { cycle(-(int)vertical); return true; }
		if (!menu.inventoryTab) { row = Math.clamp(row - (int)vertical, 0, maxRow()); return true; }
		return super.mouseScrolled(x, y, horizontal, vertical);
	}
	@Override public boolean keyPressed(KeyEvent event) {
		if (search.visible && search.isFocused() && event.key() != 256) return search.keyPressed(event);
		return super.keyPressed(event);
	}
	private void background(GuiGraphicsExtractor graphics) {
		int[] dx = {0, 4, imageWidth - 4}, dy = {0, 4, imageHeight - 4};
		int[] sx = {0, 4, 172}, sy = {0, 4, 162};
		int[] widths = {4, imageWidth - 8, 4}, heights = {4, imageHeight - 8, 4};
		for (int y = 0; y < 3; y++) for (int x = 0; x < 3; x++)
			graphics.blit(RenderPipelines.GUI_TEXTURED, sprite("textures/gui/container/inventory.png"),
				leftPos + dx[x], topPos + dy[y], sx[x], sy[y], widths[x], heights[y],
				x == 1 ? 1 : 4, y == 1 ? 1 : 4, 256, 256);
	}

	private static Identifier sprite(String name) { return Identifier.withDefaultNamespace(name); }
	private final class Tab extends AbstractButton {
		private final int index;
		private final ItemStack icon;
		Tab(int index, Component name, ItemStack icon) {
			super(leftPos + (index == categories.size()+5 ? imageWidth-2 : index % 7 * 28),
				topPos + (index == categories.size()+5 ? 2 : index < 7 ? -28 : imageHeight), 28, 28, name);
			this.index = index;
			this.icon = icon;
			setTooltip(Tooltip.create(name));
		}
		@Override public void onPress(net.minecraft.client.input.InputWithModifiers input) { select(index); }
		@Override protected void extractContents(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
			if (index == categories.size()+5) {
				graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("advancements/tab_right_top" +
					(selected == index ? "_selected" : "")), getX(), getY(), 28, 28);
				graphics.fakeItem(icon, getX()+6, getY()+6);
				return;
			}
			String side = index < 7 ? "top" : "bottom";
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED, sprite("container/creative_inventory/tab_" + side + "_"
				+ (selected == index ? "selected" : "unselected") + "_" + (index % 7 + 1)), getX(), getY(), 28, 28);
			graphics.fakeItem(icon, getX() + 6, getY() + 6);
		}
		@Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
	}
}
