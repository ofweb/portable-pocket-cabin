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

import static dev.portablepocketcabin.BrewingMenu.*;

final class BrewingScreen extends AbstractContainerScreen<BrewingMenu> {
	private static final int WIDTH=264,HEIGHT=226,INK=0xff404040,WARNING=0xff932d12;
	private final Map<Integer,Button> controls=new HashMap<>();
	BrewingScreen(BrewingMenu menu,Inventory inventory,Component title) { super(menu,inventory,title,WIDTH,HEIGHT); }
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
		add(PANEL,9,19,43,"Panel","Central automation");
		add(MANUAL,54,19,52,"Manual","Prepare one brewing step at a time");
		add(AUTO,108,19,64,"Automate","Set up automatic brewing");
		add(HELD,174,19,39,"Slots","Next pledged potion");
		add(ACTIVE,215,19,40,"Jobs","Next queued potion");
		add(BACK,9,42,19,"<<","Back ten");
		add(PREV,30,42,18,"<","Previous variant");
		add(NEXT,216,42,18,">","Next variant");
		add(FORWARD,236,42,19,">>","Forward ten");
		add(BUY,9,137,246,"","Use amethyst shards from storage. Upgrade the room to purchase more slots.");
		add(DEPOSIT,9,161,246,"","Hold three matching potions from storage until you reclaim them");
		add(RETURN,183,117,72,"","Reclaim three potions from this slot");
		add(MODE,9,117,84,"","Switch between on demand and maintaining stock");
		add(EXACT,95,117,86,"","Efficient batches round up to three. Exact batches spend the same ingredients on fewer bottles.");
		add(MIN_DOWN,9,140,18,"-","Lower minimum");
		add(MIN_UP,115,140,18,"+","Raise minimum");
		add(MAX_DOWN,135,140,18,"-","Lower target");
		add(MAX_UP,237,140,18,"+","Raise target");
		add(LESS,9,165,18,"-","Fewer bottles");
		add(MORE,72,165,18,"+","More bottles");
		add(ORDER,92,165,163,"Order bottles","Queue one order from storage");
		add(CANCEL,9,165,246,"Cancel order","Leave any loaded items in the stand");
		add(STAND,9,117,75,"","Switch brewing stands");
		add(STEP,86,117,84,"","Choose the next recipe step");
		add(VANILLA,172,117,83,"Open stand","Inspect the stand and collect potions");
		add(FILL,92,165,163,"Start step","Use inventory first, then available storage. Fill empty glass bottles at the basin.");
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
		boolean auto=on(Field.AUTO),edit=on(Field.OWNER) && on(Field.READY) && on(Field.LEVEL) && on(Field.BOOK);
		show(on(Field.STORAGE),PANEL);
		show(auto,MANUAL);
		show(!auto,AUTO);
		show(on(Field.USED),HELD);
		show(on(Field.HAS_JOB),ACTIVE);
		show(true,PREV,NEXT,BACK,FORWARD);
		if (!auto) {
			show(on(Field.LEVEL),STEP,VANILLA,LESS,MORE);
			show(get(Field.LEVEL)>1,STAND);
			show(on(Field.VALID),FILL);
			label(STAND,"Stand "+get(Field.STAND));
			label(STEP,"Step "+get(Field.STEP)+" / "+get(Field.STEPS));
		} else if (!on(Field.HELD)) {
			int tier=get(Field.TIER);
			if (tier<5) {
				show(edit && tier<get(Field.LEVEL) && get(Field.SHARDS)>=(tier+1)*8,BUY);
				label(BUY,(get(Field.CONFIRM)==BUY ? "Confirm" : "Buy tier "+(tier+1))+" • "+CabinBrewing.count(tier+1)*2+" slots for "+(tier+1)*8+" shards");
			}
			show(edit && on(Field.VALID),DEPOSIT);
			label(DEPOSIT,get(Field.CONFIRM)==DEPOSIT ? "Confirm deposit" : "Deposit 3 potions");
		} else {
			show(edit && !on(Field.JOB),MODE,EXACT,RETURN);
			label(MODE,on(Field.MODE) ? "Keep stock" : "On demand");
			label(EXACT,on(Field.EXACT) ? "Exact" : "Batches of 3");
			label(RETURN,get(Field.CONFIRM)==RETURN ? "Confirm" : "Reclaim");
			if (on(Field.MODE)) show(edit && !on(Field.JOB),MIN_DOWN,MIN_UP,MAX_DOWN,MAX_UP);
			if (on(Field.JOB)) show(edit,CANCEL);
			else show(on(Field.READY),LESS,MORE,ORDER);
		}
	}
	@Override protected void containerTick() { super.containerTick(); update(); }
	@Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {
		CookingScreen.panel(g,leftPos,topPos,WIDTH,HEIGHT);
		if (on(Field.AUTO) && on(Field.JOB)) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_background"),leftPos+9,topPos+199,246,5);
			int filled=get(Field.PROGRESS)*246/100;
			if (filled>0) g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_progress"),
				246,5,0,0,leftPos+9,topPos+199,filled,5);
		}
	}
	private void text(GuiGraphicsExtractor g,String value,int x,int y,int width,boolean warning) {
		g.text(font,font.plainSubstrByWidth(value,width),x,y,warning ? WARNING : INK,false);
	}
	private void center(GuiGraphicsExtractor g,String value,int x,int y) { text(g,value,x-font.width(value)/2,y,100,false); }
	private int x(int i) { return 11+(i-1)*30; }
	@Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
		boolean auto=on(Field.AUTO);
		String variant=switch(get(Field.VARIANT)) { case 1 -> "Extended"; case 2 -> "Strong"; default -> "Regular"; };
		text(g,"Potion • "+variant,9,7,101,false);
		center(g,get(Field.INDEX)+" / "+get(Field.SIZE),131,7);
		text(g,auto ? "Slots "+get(Field.USED)+" / "+get(Field.SLOTS) : "Manual",182,7,72,false);
		text(g,menu.icon(0).getHoverName().getString(),70,47,145,false);
		text(g,"Water",9,91,31,false);
		for (int i=0;i<get(Field.STEPS);i++) {
			int n=get(Field.values()[Field.A.ordinal()+i]);
			String count=n>999 ? "999+" : ""+n;
			text(g,count,x(i+2)+8-font.width(count)/2,91,30,n==0);
		}
		text(g,"Stored "+get(Field.COUNT),185,103,70,false);
		text(g,get(Field.STEPS)*20+"s total • "+get(Field.STEPS)+" fuel uses",9,103,173,false);
		if (!auto) {
			text(g,"Makes",10,145,35,false);
			text(g,menu.icon(10).getHoverName().getString(),64,145,191,false);
			text(g,"Stand fuel • "+get(Field.FUEL)+" uses left",9,189,246,false);
		} else if (!on(Field.HELD)) {
			text(g,"Room tier "+get(Field.LEVEL)+"    "+get(Field.SHARDS)+" amethyst shards",9,121,246,false);
			text(g,!on(Field.OWNER) ? "Owner controls" : !on(Field.STORAGE) ? "Storage required" :
				get(Field.LEVEL)==get(Field.TIER) && get(Field.TIER)<5 ? "Upgrade the room for more slots" :
				"Deposits are refundable",9,189,246,false);
		} else {
			if (on(Field.MODE)) {
				center(g,"Min "+get(Field.MIN),71,145);
				center(g,"Max "+get(Field.MAX),195,145);
			} else text(g,"Orders and missing loadout potions",9,145,246,false);
			if (on(Field.JOB)) text(g,get(Field.LEFT)+" requested • step "+get(Field.STEP)+" • "+get(Field.PROGRESS)+"%",9,188,246,false);
			else text(g,!on(Field.EXACT) ? "Rounds up to "+3*Math.ceilDiv(get(Field.AMOUNT),3)+" bottles" : "Exact number of bottles",9,190,246,false);
		}
		if (!auto || on(Field.HELD) && !on(Field.JOB)) center(g,""+get(auto ? Field.AMOUNT : Field.BOTTLES),49,170);
		if (!menu.icon(11).isEmpty()) text(g,menu.icon(11).getHoverName().getString(),9,209,246,false);
	}
	@Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
		super.extractRenderState(g,mx,my,tick);
		for (int i=0;i<=10;i++) if (!menu.icon(i).isEmpty()) {
			int x=i==0 ? 51 : i==10 ? 44 : x(i),y=i==0 ? 43 : i==10 ? 141 : 68;
			if (i>=1 && i<=get(Field.STEPS)) g.text(font,">",leftPos+x+20,topPos+y+4,INK,false);
			if (i>=1 && i<=9) g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("container/slot"),leftPos+x-1,topPos+y-1,18,18);
			g.fakeItem(menu.icon(i),leftPos+x,topPos+y);
			if (isHovering(x,y,16,16,mx,my)) g.setTooltipForNextFrame(font,menu.icon(i),mx,my);
		}
	}
}
