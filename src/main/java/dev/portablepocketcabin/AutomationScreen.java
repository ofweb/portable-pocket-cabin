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
import java.util.*;

import static dev.portablepocketcabin.AutomationMenu.*;
import static dev.portablepocketcabin.AutomationMenu.Field;

/** A recipe selector, its policy, and a live room queue. Icons are previews only. */
final class AutomationScreen extends AbstractContainerScreen<AutomationMenu> {
	private static final int WIDTH=264, HEIGHT=214, INK=0xff404040, WARNING=0xff932d12;
	private static final String[] TABS={"Craft","Smelt","Garden","Storage"};
	private static final String[] MODES={"Disabled","On demand","Keep stock"};
	private static final String[] PREFS={"Automatic","Preferred","Restricted"};
	private static final String[] LOCKS={"Unprotected","Protected","For loadout"};
	private final Map<Integer,Button> controls = new HashMap<>();

	AutomationScreen(AutomationMenu menu,Inventory inventory,Component title) { super(menu,inventory,title,WIDTH,HEIGHT); }
	private int get(Field field) { return menu.get(field); }
	private boolean on(Field field) { return menu.on(field); }
	private void add(int id,int x,int y,int width,String label,String tip) {
		var button = Button.builder(Component.literal(label), b -> {
			boolean large = id>=MIN_DOWN && id<=MORE && minecraft.hasShiftDown();
			minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id+(large ? LARGE : 0));
		}).bounds(leftPos+x,topPos+y,width,18).build();
		if (!tip.isEmpty()) button.setTooltip(Tooltip.create(Component.literal(tip)));
		controls.put(id,addRenderableWidget(button));
	}
	@Override protected void init() {
		super.init();
		controls.clear();
		add(CRAFT,9,19,34,TABS[0],"");
		add(SMELT,44,19,35,TABS[1],"");
		add(STABLE,205,123,50,"Stable","Mounts and special stalls");
		add(FARM,69,123,60,"Livestock","Pens, silage and greenhouse bees");
		add(AQUA,131,123,72,"Aquaculture","Fish, shellfish and underwater crops");
		add(ALCHEMY,9,123,58,"Alchemy","Manage greenhouse cultures and harvests");
		add(GARDEN,80,19,32,"Farm","Garden and grove");
		add(STORAGE,113,19,37,"Store","Storage and protection");
		add(KITCHEN,151,19,34,"Cook","Kitchen and butchery automation");
		add(GEAR,186,19,33,"Gear","Equipment templates and anvil repairs");
		add(BREW,220,19,35,"Brew","Potions and brewing automation");
		add(PREV_PAGE,9,41,20,"<<","Back ten");
		add(BACK,30,41,18,"<","Previous");
		add(NEXT,216,41,18,">","Next");
		add(NEXT_PAGE,235,41,20,">>","Forward ten");
		add(ACTIVATE,9,80,246,"Activate automation","Included with this room. Only the owner can activate.");
		add(LEARN,9,80,246,"","Consumes these finished items from storage once.");
		add(MODE,9,80,120,"","Cycle on demand, maintain stock and disabled");
		add(PREFERENCE,133,80,122,"","Use marked alternatives first, exclusively or automatically");
		add(MIN_DOWN,9,102,18,"-","Shift changes by 16");
		add(MIN_UP,111,102,18,"+","Shift changes by 16");
		add(MAX_DOWN,133,102,18,"-","Shift changes by 16");
		add(MAX_UP,237,102,18,"+","Shift changes by 16");
		add(PREV_INPUT,9,124,18,"<","Previous ingredient");
		add(NEXT_INPUT,163,124,18,">","Next ingredient");
		add(SELECT,185,124,70,"","Mark an alternative for this recipe");
		add(LESS,9,147,18,"-","Fewer batches. Shift changes by 16.");
		add(MORE,62,147,18,"+","More batches. Shift changes by 16.");
		add(ORDER,84,147,88,"Order","Start this many batches");
		add(CANCEL,175,147,80,"Cancel","Stop the room job. Stock orders revert to on demand.");
		add(LOCK,9,80,120,"","Protected blocks all automatic withdrawals. For loadout allows entry refills.");
		add(UNPACK,133,80,122,"","Automatically empty deposited containers when everything fits");
		add(JOB,186,188,69,"Show job","Jump to the active order");
		update();
	}
	private void label(int id,String text) { controls.get(id).setMessage(Component.literal(text)); }
	private void show(boolean visible,boolean enabled,int... ids) {
		for (int id : ids) {
			var b = controls.get(id);
			b.visible=visible;
			b.active=enabled;
		}
	}
	private boolean unlocked() { return on(Field.INSTALLED) && on(Field.UNLOCKED); }
	private void update() {
		int tab=get(Field.TAB);
		boolean storage=tab==STORAGE, garden=tab==GARDEN, recipe=tab<=SMELT && on(Field.PRODUCT);
		boolean edit=on(Field.OWNER) && on(Field.READY);
		boolean learned=recipe && !on(Field.COST);
		boolean settings=learned && unlocked();
		boolean stock=settings && get(Field.MODE)==ProductionPolicy.STOCK;
		for (int i=0;i<4;i++) show(true,i!=tab,i);
		show(true,get(Field.TOTAL)>1,BACK,NEXT);
		show(true,get(Field.TOTAL)>10,PREV_PAGE,NEXT_PAGE);
		show(!storage && on(Field.INSTALLED) && on(Field.REVEALED) && !unlocked(),edit,ACTIVATE);
		show(recipe && !learned && unlocked(), edit && get(Field.AVAILABLE)>=get(Field.COST),LEARN);
		show(settings,edit,MODE,PREFERENCE);
		show(stock || storage && on(Field.PRODUCT),edit,MIN_DOWN,MIN_UP);
		show(stock,edit,MAX_DOWN,MAX_UP);
		show(recipe && on(Field.INGREDIENT),get(Field.INGREDIENTS)>1,PREV_INPUT,NEXT_INPUT);
		show(settings && on(Field.INGREDIENT),edit,SELECT);
		boolean order=(garden || learned && on(Field.MODE)) && unlocked();
		show(order,edit,LESS,MORE);
		show(order,edit && (!on(Field.JOB) || on(Field.STOCK_JOB)),ORDER);
		show(on(Field.JOB),edit,CANCEL);
		show(on(Field.JOB) && !garden,true,JOB);
		show(garden,true,ALCHEMY,FARM,AQUA,STABLE);
		show(storage && on(Field.PRODUCT),edit,LOCK);
		show(storage,edit,UNPACK);
		label(LOCK,LOCKS[get(Field.LOCK)]);
		label(UNPACK,"Unpack " + (on(Field.UNPACK) ? "on" : "off"));
		label(LEARN,(on(Field.CONFIRM) ? "Confirm sacrifice of " : "Learn for ") + get(Field.COST) + " from storage");
		label(MODE,MODES[get(Field.MODE)]);
		label(PREFERENCE,PREFS[get(Field.PREFERENCE)]);
		label(SELECT,on(Field.SELECTED) ? "Unmark" : "Mark");
	}
	@Override protected void containerTick() { super.containerTick(); update(); }
	@Override public void extractBackground(GuiGraphicsExtractor graphics,int mouseX,int mouseY,float tick) {
		CookingScreen.panel(graphics,leftPos,topPos,WIDTH,HEIGHT);
		if (on(Field.JOB)) {
			graphics.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_background"),leftPos+9,topPos+169,246,5);
			int filled=get(Field.PROGRESS)*246/100;
			if (filled>0) graphics.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_progress"),
				246,5,0,0,leftPos+9,topPos+169,filled,5);
		}
	}
	private void text(GuiGraphicsExtractor g,String value,int x,int y,int width,int color) {
		g.text(font,font.plainSubstrByWidth(value,width),x,y,color,false);
	}
	private void center(GuiGraphicsExtractor g,String value,int x,int y) {
		text(g,value,x-font.width(value)/2,y,100,INK);
	}
	private String name(Field field) { return menu.icon(field).getHoverName().getString(); }
	@Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
		int tab=get(Field.TAB);
		text(g,title.getString(),9,7,194,INK);
		text(g,on(Field.OWNER) ? get(Field.JOBS)+(get(Field.JOBS)==1 ? " job" : " jobs") : "View only",205,7,50,INK);
		String product = !on(Field.PRODUCT) ? "No entries" : tab==GARDEN ?
			List.of("Harvest","Harvest and replant","Fell managed trees").get(get(Field.INDEX)) : name(Field.PRODUCT);
		text(g,product,72,46,141,INK);
		String count=on(Field.TOTAL) ? (get(Field.INDEX)+1)+" / "+get(Field.TOTAL) : "";
		text(g,count,9,64,61,INK);
		String detail=tab==GARDEN ? "One action per batch" : "Stored "+get(Field.COUNT)+"   Free "+get(Field.AVAILABLE);
		if (tab<=SMELT) detail+="   "+(tab==CRAFT ? "x"+get(Field.BATCH) : on(Field.BLAST) ? "Blast" : "Furnace");
		if (on(Field.TOTAL)) text(g,detail,72,64,183,INK);
		if (tab==STORAGE) {
			if (on(Field.PRODUCT)) center(g,"Keep "+get(Field.RESERVE),69,107);
			text(g,"Reserves stay available for manual use.",9,127,246,INK);
			text(g,"For loadout lets refills use reserves.",9,141,246,INK);
			text(g,"Custom items are safe from production.",9,155,246,INK);
			text(g,"Ctrl-click stored items for these settings.",9,184,246,INK);
			return;
		}
		if (controls.get(ACTIVATE).visible) {
			text(g,"Book installed. Activation is included.",9,105,246,INK);
		} else if (!unlocked()) {
			String book = tab==GARDEN ? List.of("Harvest","Replanting","Grove").get(get(Field.INDEX)) : tab==CRAFT ? "Crafting" : "Smelting";
			text(g,!on(Field.INSTALLED) ? "Install this room first." : "Needs "+book+" Automation Book",9,85,246,WARNING);
			text(g,"Cabin Upgrades > Books",9,105,246,INK);
		} else if (tab!=GARDEN && !on(Field.TOTAL)) text(g,"Make an item yourself to list its recipes.",9,85,246,INK);
		else if (controls.get(MAX_UP).visible) {
			center(g,"Min "+get(Field.MIN),69,107);
			center(g,"Max "+get(Field.MAX),194,107);
		} else if (on(Field.COST)) text(g,"Learning permanently consumes the payment.",9,106,246,WARNING);
		else if (tab==GARDEN) text(g,"Uses mature plants and normal world drops.",9,86,246,INK);
		else text(g,on(Field.MODE) ? "Available to orders and other recipes." : "Production disabled for this recipe.",9,106,246,INK);
		if (on(Field.INGREDIENT)) text(g,name(Field.INGREDIENT),50,129,111,INK);
		if (controls.get(ORDER).visible) center(g,""+get(Field.AMOUNT),44,152);
		if (!on(Field.READY)) text(g,"Waiting for storage",9,179,246,WARNING);
		else if (!on(Field.JOB)) text(g,"No active order in this room",9,179,246,INK);
		else {
			String step=on(Field.STEP) ? name(Field.STEP) : product;
			text(g,(on(Field.STOCK_JOB) ? "Stock" : "Order")+" x"+get(Field.REMAINING)+"   "+step,9,177,246,INK);
			String reason=switch(ProductionQueue.Status.values()[get(Field.BLOCKED)]) {
				case READY -> get(Field.PROGRESS)+"%   "+get(Field.SECONDS)+"s left in step";
				case RECIPE -> "Recipe disabled or unavailable";
				case LOCKED -> "Needs room and book";
				case STATION -> "Needs an idle workstation";
				case INPUT -> "Missing "+name(Field.MISSING);
				case FUEL -> "Needs available fuel";
				case FULL -> "Needs storage space";
				case CYCLE -> "Recipe loop or depth limit";
				case AMBIGUOUS -> "Choose one ingredient or recipe";
				case PLANT -> GardenJobs.Status.values()[get(Field.GARDEN_STATUS)].message;
				case BUSY -> "Waiting for station";
			};
			text(g,reason,9,193,174,on(Field.BLOCKED) ? WARNING : INK);
		}
	}
	@Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
		super.extractRenderState(g,mx,my,tick);
		item(g,menu.icon(Field.PRODUCT),52,42,mx,my);
		item(g,menu.icon(Field.INGREDIENT),30,125,mx,my);
	}
	private void item(GuiGraphicsExtractor g,ItemStack stack,int x,int y,int mx,int my) {
		if (stack.isEmpty()) return;
		g.fakeItem(stack,leftPos+x,topPos+y);
		if (isHovering(x,y,16,16,mx,my)) g.setTooltipForNextFrame(font,stack,mx,my);
	}
}
