package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import java.util.*;

import static dev.portablepocketcabin.KitchenMenu.*;

final class KitchenScreen extends AbstractContainerScreen<KitchenMenu> {
	private static final int WIDTH=264,HEIGHT=214,INK=0xff404040,WARNING=0xff932d12;
	private final Map<Integer,Button> controls=new HashMap<>();
	KitchenScreen(KitchenMenu menu,Inventory inventory,Component title) { super(menu,inventory,title,WIDTH,HEIGHT); }
	private int get(Field f) { return menu.get(f); }
	private boolean on(Field f) { return menu.on(f); }
	private void add(int id,int x,int y,int width,String label,String hint) {
		var button=Button.builder(Component.literal(label),b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
			.bounds(leftPos+x,topPos+y,width,18).build();
		if (!hint.isEmpty()) button.setTooltip(Tooltip.create(Component.literal(hint)));
		controls.put(id,addRenderableWidget(button));
	}
	@Override protected void init() {
		super.init();
		controls.clear();
		add(PANEL,9,19,44,"Back","Return to the main panel");
		add(FOOD,55,19,60,"Recipes","Deposits first, then products in storage");
		add(MEAT,117,19,68,"Butchery","Configure individual species");
		add(UPGRADES,187,19,68,"Upgrades","Buy kitchen or butchery tiers");
		add(BUY,9,83,246,"","Use available amethyst shards from storage");
		add(BUY_MEAT,9,158,246,"","Use available iron ingots from storage");
		add(BACK,9,42,19,"<<","Back ten");
		add(PREV,30,42,18,"<","Previous");
		add(NEXT,216,42,18,">","Next");
		add(FORWARD,236,42,19,">>","Forward ten");
		add(DEPOSIT,9,100,246,"","Hold ten finished items from storage. They cannot be spent while held.");
		add(RETURN,135,80,120,"","Deactivate and return all ten to storage. Loaded ingredients stay at the station.");
		add(SEASON,93,80,82,"","Use up to two available seasonings that improve the dish. Counter finishes wait if none fit. Other dishes cook plain. Applies to the next batch.");
		add(MODE,9,80,124,"","Switch between on demand and maintaining stock");
		add(TOGGLE,9,82,120,"","Only stored carcasses are processed. Disabling leaves loaded items at the station.");
		add(BLOOD,131,82,124,"","Tier 4. Collect blood when fresh and bottles are available.");
		add(MIN_DOWN,9,102,18,"-","Lower minimum");
		add(MIN_UP,115,102,18,"+","Raise minimum");
		add(MAX_DOWN,135,102,18,"-","Lower target");
		add(MAX_UP,237,102,18,"+","Raise target");
		add(PREF,9,123,84,"","Use any, prefer marked or allow only marked alternatives");
		add(INPUT,117,123,68,"Next item","Cycle ingredient alternatives");
		add(SELECT,187,123,68,"","Toggle this ingredient");
		add(LESS,9,145,18,"-","Fewer batches");
		add(MORE,62,145,18,"+","More batches");
		add(ORDER,82,145,100,"Order","Queue this number of batches");
		add(CANCEL,9,145,173,"Cancel order","Loaded items stay in their stations");
		add(ACTIVE,184,145,71,"Show job","Jump to the first queued job");
		update();
	}
	private void label(int id,String text) { controls.get(id).setMessage(Component.literal(text)); }
	private void show(boolean enabled,int... ids) {
		for (int id : ids) {
			var b=controls.get(id);
			b.visible=true;
			b.active=enabled;
		}
	}
	private void update() {
		controls.values().forEach(b -> b.visible=false);
		int page=get(Field.PAGE);
		boolean edit=on(Field.OWNER) && on(Field.READY) && on(Field.INSTALLED);
		show(true,PANEL);
		for (int i=FOOD;i<=UPGRADES;i++) show(page!=i,i);
		if (page==UPGRADES) {
			if (get(Field.TIER)<5) {
				show(edit && on(Field.BOOK) && get(Field.SHARDS)>=get(Field.COST),BUY);
				label(BUY,(get(Field.CONFIRM)==BUY ? "Confirm" : "Buy kitchen")+" tier "+(get(Field.TIER)+1)+" for "+get(Field.COST)+" shards");
			}
			if (get(Field.BUTCHER)<4) {
				show(edit && on(Field.MEAT_BOOK) && get(Field.IRON)>=get(Field.IRON_COST),BUY_MEAT);
				label(BUY_MEAT,(get(Field.CONFIRM)==BUY_MEAT ? "Confirm" : "Buy butchery")+" tier "+(get(Field.BUTCHER)+1)+" for "+get(Field.IRON_COST)+" iron");
			}
			return;
		}
		show(get(Field.SIZE)>1,PREV,NEXT);
		show(get(Field.SIZE)>10,BACK,FORWARD);
		show(on(Field.HAS_JOB),ACTIVE);
		if (page==MEAT) {
			boolean ok=edit && on(Field.MEAT_BOOK) && on(Field.BUTCHER);
			show(ok,TOGGLE,MIN_DOWN,MIN_UP);
			label(TOGGLE,on(Field.ENABLED) ? "Processing on" : "Processing off");
			if (on(Field.VALID)) {
				show(ok && get(Field.BUTCHER)==4,BLOOD);
				label(BLOOD,get(Field.BUTCHER)<4 ? "Blood at tier 4" : on(Field.BLOOD) ? "Blood on" : "Blood off");
			}
			return;
		}
		if (!on(Field.HELD)) {
			show(edit && on(Field.VALID),DEPOSIT);
			label(DEPOSIT,get(Field.CONFIRM)==DEPOSIT ? "Confirm deposit of 10" : "Deposit 10 from storage");
			return;
		}
		boolean tastes=on(Field.TASTES);
		controls.get(MODE).setWidth(tastes ? 82 : 124);
		controls.get(RETURN).setX(leftPos+(tastes ? 177 : 135));
		controls.get(RETURN).setWidth(tastes ? 78 : 120);
		if (tastes) {
			show(edit,SEASON);
			label(SEASON,on(Field.SEASONED) ? "Season on" : "Season off");
		}
		show(edit,RETURN);
		label(RETURN,get(Field.CONFIRM)==RETURN ? "Confirm" : "Retrieve 10");
		show(edit && !on(Field.JOB),MODE);
		label(MODE,get(Field.MODE)==ProductionPolicy.STOCK ? "Keep stock" : "On demand");
		if (get(Field.MODE)==ProductionPolicy.STOCK) show(edit,MIN_DOWN,MIN_UP,MAX_DOWN,MAX_UP);
		if (on(Field.ALTERNATIVES)) {
			show(edit,PREF,INPUT,SELECT);
			label(PREF,List.of("Automatic","Preferred","Restricted").get(get(Field.PREFERENCE)));
			label(SELECT,on(Field.MARKED) ? "Unmark" : "Mark");
		}
		if (on(Field.JOB)) show(edit,CANCEL);
		else show(edit && on(Field.MODE),LESS,MORE,ORDER);
	}
	@Override protected void containerTick() { super.containerTick(); update(); }
	@Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {
		CookingScreen.panel(g,leftPos,topPos,WIDTH,HEIGHT);
		if (get(Field.PAGE)==FOOD && on(Field.JOB)) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_background"),leftPos+9,topPos+169,246,5);
			int filled=get(Field.PROGRESS)*246/100;
			if (filled>0) g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_progress"),
				246,5,0,0,leftPos+9,topPos+169,filled,5);
		}
	}
	private void text(GuiGraphicsExtractor g,String value,int x,int y,int width,boolean warning) {
		g.text(font,font.plainSubstrByWidth(value,width),x,y,warning ? WARNING : INK,false);
	}
	private void line(GuiGraphicsExtractor g,String s,int y) { text(g,s,9,y,246,false); }
	private void center(GuiGraphicsExtractor g,String value,int x,int y) { text(g,value,x-font.width(value)/2,y,100,false); }
	@Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
		int tier=get(Field.TIER),butcher=get(Field.BUTCHER);
		text(g,title.getString(),9,7,150,false);
		text(g,!on(Field.OWNER) ? "View only" : !on(Field.READY) ? "Storage busy" : !on(Field.INSTALLED) ? "Needs kitchen" :
			"Slots "+get(Field.USED)+" / "+get(Field.SLOTS),171,7,84,false);
		if (get(Field.PAGE)==UPGRADES) {
			g.fakeItem(new ItemStack(CabinItems.KITCHEN_AUTOMATION_BOOK),9,43);
			text(g,"Kitchen tier "+tier+"    "+get(Field.SHARDS)+" shards",30,47,225,false);
			int next=tier+1;
			text(g,!on(Field.BOOK) ? "Needs Kitchen Automation Book" : tier==5 ? "All recipes unlocked" :
				KitchenPlans.capacity(next)+" slots, "+(next==5 ? "unlimited ingredients and steps" :
					KitchenPlans.ingredients(next)+" ingredients, "+KitchenPlans.steps(next)+" steps"),9,66,246,!on(Field.BOOK));
			g.fakeItem(new ItemStack(CabinItems.BUTCHERY_AUTOMATION_BOOK),9,110);
			text(g,"Butchery tier "+butcher+"    "+get(Field.IRON)+" iron",30,114,225,false);
			text(g,!on(Field.MEAT_BOOK) ? "Needs Butchery Automation Book" :
				List.of("Cut dressed carcasses and fish","Skin, scrape and pluck","Scald fresh carcasses","Collect blood with bottles","All stages unlocked").get(butcher),9,138,246,!on(Field.MEAT_BOOK));
			line(g,"Install books in Cabin Upgrades > Books.",190);
			return;
		}
		if (menu.icon(0).isEmpty()) return;
		text(g,(on(Field.FINISH) ? "Season " : "")+menu.icon(0).getHoverName().getString(),71,47,142,false);
		text(g,(get(Field.INDEX)+1)+" / "+get(Field.SIZE),9,65,66,false);
		if (get(Field.PAGE)==MEAT) {
			text(g,"Butchery tier "+butcher,80,65,170,false);
			center(g,"Keep "+get(Field.KEEP),71,107);
			text(g,on(Field.VALID) ? "whole dressed" : "whole fish",139,107,115,false);
			line(g,"Uses the hook, pot and butcher block.",127);
			text(g,"Tools wear with use.",9,150,166,false);
			line(g,"Only supplied animals. No slaughter.",178);
		} else {
			text(g,(on(Field.HELD) ? "Stored " : "Free ")+get(Field.COUNT)+"    Batch x"+get(Field.BATCH)+"    Tier "+get(Field.NEEDED),76,65,179,false);
			if (!on(Field.HELD)) {
				line(g,get(Field.INGREDIENTS)+" ingredients, "+get(Field.STEPS)+" steps",83);
				line(g,"Retrieve the deposit to free this slot.",127);
				line(g,"Supply intermediate products by hand",171);
				line(g,"or give each compound its own slot.",182);
			} else {
				if (get(Field.MODE)==ProductionPolicy.STOCK) {
					center(g,"Min "+get(Field.MIN),71,107);
					center(g,"Max "+get(Field.MAX),195,107);
				} else line(g,"For orders and other active recipes",107);
				if (!on(Field.ALTERNATIVES)) line(g,"No alternative ingredients",128);
				if (!on(Field.JOB)) center(g,""+get(Field.AMOUNT),45,150);
				else line(g,get(Field.LEFT)+" batches left    Current step "+get(Field.PROGRESS)+"%",179);
			}
		}
		if (!menu.icon(2).isEmpty()) line(g,menu.icon(2).getHoverName().getString(),196);
	}
	@Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
		super.extractRenderState(g,mx,my,tick);
		if (get(Field.PAGE)==UPGRADES) return;
		for (int i=0;i<2;i++) if (!menu.icon(i).isEmpty()) {
			int x=i==0 ? 51 : 98,y=i==0 ? 43 : 124;
			g.fakeItem(menu.icon(i),leftPos+x,topPos+y);
			if (isHovering(x,y,16,16,mx,my)) g.setTooltipForNextFrame(font,menu.icon(i),mx,my);
		}
	}
}
