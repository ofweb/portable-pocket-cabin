package dev.portablepocketcabin;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import java.util.*;

import static dev.portablepocketcabin.AlchemyMenu.*;
import static dev.portablepocketcabin.AlchemicalGarden.*;

final class AlchemyScreen extends AbstractContainerScreen<AlchemyMenu> {
	private static final int WIDTH=264,HEIGHT=222,INK=0xff404040;
	private final Map<Integer,Button> controls=new HashMap<>();
	AlchemyScreen(AlchemyMenu menu,Inventory inv,Component title) { super(menu,inv,title,WIDTH,HEIGHT); }
	private int get(Field f) { return menu.get(f); }
	private boolean on(Field f) { return menu.on(f); }
	private void add(int id,int x,int y,int w,String text,String tip) {
		var b=Button.builder(Component.literal(text),button -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId,id))
			.bounds(leftPos+x,topPos+y,w,18).build();
		if (!tip.isEmpty()) b.setTooltip(Tooltip.create(Component.literal(tip)));
		controls.put(id,addRenderableWidget(b));
	}
	@Override protected void init() {
		super.init();
		controls.clear();
		add(BACK,9,20,45,"Back","Farm controls");
		add(PREV,58,20,18,"<","Previous pedestal");
		add(NEXT,237,20,18,">","Next pedestal");
		add(LEFT,9,43,18,"<","Previous culture");
		add(RIGHT,237,43,18,">","Next culture");
		add(PLANT,9,116,119,"","Learn once per pedestal. Switch freely when idle.");
		add(RUN,9,116,119,"","Start one paid cycle or collect into storage");
		add(TOGGLE,131,116,124,"","Repeat and harvest using the shared stock targets for this resource");
		add(MIN_DOWN,9,139,18,"-","Lower minimum");
		add(MIN_UP,110,139,18,"+","Raise minimum");
		add(MAX_DOWN,133,139,18,"-","Lower target");
		add(MAX_UP,237,139,18,"+","Raise target");
		add(BUY,9,193,246,"","Expand the garden using blackstone and amethyst shards from storage");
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
		controls.values().forEach(b->b.visible=false);
		int tier=get(Field.TIER);
		boolean ready=on(Field.READY) && on(Field.ACCESS) && on(Field.ROOM);
		boolean edit=ready && on(Field.OWNER);
		show(true,BACK,LEFT,RIGHT);
		show(tier>0,PREV,NEXT);
		if (tier<5) {
			show(edit && on(Field.BUYABLE),BUY);
			label(BUY,(get(Field.CONFIRM)==BUY?"Confirm":"Buy")+" tier "+(tier+1)+"  /  "+capacity(tier+1)+" pedestals");
		}
		if (on(Field.SELECTED)) {
			show(ready && !on(Field.AUTO) && on(Field.RUNNABLE),RUN);
			label(RUN,on(Field.AMOUNT)?"Harvest "+get(Field.AMOUNT):on(Field.BUSY)?"Growing":"Start cycle");
			if (on(Field.AUTO)) show(edit,MIN_DOWN,MIN_UP,MAX_DOWN,MAX_UP);
		} else {
			show(edit && on(Field.PLANTABLE),PLANT);
			label(PLANT,get(Field.CONFIRM)==PLANT?"Confirm":on(Field.KNOWN)?"Select culture":"Establish culture");
		}
		show(edit && on(Field.SELECTED) && on(Field.AUTOMATION),TOGGLE);
		label(TOGGLE,!on(Field.AUTOMATION)?"Needs auto book":on(Field.AUTO)?"Automation on":"Automation off");
	}
	@Override protected void containerTick() { super.containerTick(); update(); }
	@Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {
		CookingScreen.panel(g,leftPos,topPos,WIDTH,HEIGHT);
	}
	private void text(GuiGraphicsExtractor g,String s,int x,int y) { g.text(font,s,x,y,INK,false); }
	private void center(GuiGraphicsExtractor g,String s,int x,int y) { text(g,s,x-font.width(s)/2,y); }
	private void icon(GuiGraphicsExtractor g,ItemStack stack,int x,int y,int mx,int my) {
		g.fakeItem(stack,x,y);
		g.itemDecorations(font,stack,x,y);
		if (isHovering(x,y,16,16,mx,my)) g.setTooltipForNextFrame(font,stack,mx,my);
	}
	@Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
		int tier=get(Field.TIER);
		var c=Culture.values()[get(Field.CHOICE)];
		text(g,title.getString(),9,7);
		text(g,"Tier "+tier+" / 5",196,7);
		center(g,tier==0?"No pedestals":"Pedestal "+(get(Field.INDEX)+1)+" / "+capacity(tier),156,25);
		center(g,c.title+"   Tier "+c.tier,132,48);
		text(g,on(Field.KNOWN)?"Learned":"Setup",9,72);
		text(g,"Cycle",9,94);
		for (int i=0;i<c.setup.size();i++) icon(g,c.setup.get(i).stack(),59+i*22,67,mx,my);
		for (int i=0;i<c.feed.size();i++) icon(g,c.feed.get(i).stack(),59+i*22,89,mx,my);
		g.fakeItem(new ItemStack(c.output),163,67);
		if (isHovering(163,67,16,16,mx,my)) {
			String lore=switch(c) {
				case LUMINOUS -> "Hanging fungi draw light from wart and shed luminous spores.";
				case BLAZE -> "Lava rekindles the blaze rod core. Its crystals flake into powder.";
				case MAGMA -> "Slime feeds on scraps in a hot cauldron and buds into magma cream.";
				case QUARTZ -> "Quartz grows on amethyst as molten netherrack cools.";
			};
			g.setTooltipForNextFrame(font.split(Component.literal(new ItemStack(c.output).getHoverName().getString()+"\n"+lore),160),mx,my);
		}
		text(g,c.min+(c.min==c.max?"":"-"+c.max)+" / "+c.minutes+" min",184,72);
		text(g,"Stored "+get(Field.STOCK)+(get(Field.STOCK)==32767?"+":""),163,94);
		if (on(Field.AUTO) && on(Field.SELECTED)) {
			center(g,"Min "+get(Field.MIN),69,144);
			center(g,"Max "+get(Field.MAX),194,144);
		} else text(g,on(Field.OWNER)?"Costs are paid from central storage.":"Only the owner can change settings.",9,144);
		int sec=get(Field.SECONDS);
		String status=!on(Field.ROOM)?"Build a greenhouse first":!on(Field.ACCESS)?"Install the Alchemical Garden Book":
			!on(Field.READY)?"Storage or greenhouse busy":tier<c.tier?"Needs garden tier "+c.tier:
			!on(Field.SELECTED)?on(Field.BUSY)?"Harvest the active culture first":on(Field.AUTO)?"Turn off automation before switching":
				on(Field.PLANTABLE)?"Ready to plant":"Check setup materials and reserves":
			sec>0?"Growing   "+sec/60+" min "+sec%60+" s left":on(Field.AMOUNT)?on(Field.RUNNABLE)?"Mature":"Storage full":
			!on(Field.RUNNABLE)?"Check cycle supplies and reserves":on(Field.AUTO)?"Watching stock":"Ready to grow";
		text(g,status,9,163);
		if (tier<5) text(g,"Upgrade   "+8*(tier+1)+" blackstone, "+4*(tier+1)+" amethyst shards",9,179);
		else center(g,"All twelve pedestals unlocked",132,194);
	}
}
