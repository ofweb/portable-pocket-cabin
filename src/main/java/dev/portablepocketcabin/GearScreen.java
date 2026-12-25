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

import static dev.portablepocketcabin.GearMenu.*;

final class GearScreen extends AbstractContainerScreen<GearMenu> {
	private static final int WIDTH=264, HEIGHT=214, INK=0xff404040, WARNING=0xff932d12;
	private final Map<Integer,Button> controls=new HashMap<>();
	GearScreen(GearMenu menu,Inventory inventory,Component title) { super(menu,inventory,title,WIDTH,HEIGHT); }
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
		add(PANEL,9,19,70,"Automation","Return to the main panel");
		add(TEMPLATES,81,19,89,"Templates","Return to saved templates. Unsaved changes are discarded.");
		add(UPGRADES,172,19,83,"Upgrades","Buy more templates or unlock anvil repairs");
		add(BUY,9,83,246,"","Use available amethyst shards from storage");
		add(ANVIL,9,149,246,"","Use eight available iron ingots from storage");
		add(REPAIRS,9,149,246,"Set repairs in Loadout","Click the anvil in your loadout to set thresholds");
		add(PREV,9,42,19,"<","Previous template");
		add(NEXT,98,42,19,">","Next template");
		add(EDIT,120,42,135,"","Use equipment from inventory, storage or learned recipes");
		add(MODE,9,86,115,"","Change automatic production");
		add(ACTIVE,127,86,128,"Show job","View the first queued template");
		add(MIN_DOWN,9,108,18,"-","Lower the minimum");
		add(MIN_UP,106,108,18,"+","Raise the minimum");
		add(MAX_DOWN,129,108,18,"-","Lower the target");
		add(MAX_UP,237,108,18,"+","Raise the target");
		add(LESS,9,149,18,"-","Fewer items");
		add(MORE,63,149,18,"+","More items");
		add(ORDER,85,149,170,"Order equipment","Queue this many complete items");
		add(CANCEL,9,149,246,"Cancel order","Cancel this template's job. Stock orders revert to on demand.");
		add(BASE_BACK,9,45,19,"<","Previous base item. Clears draft enchantments.");
		add(BASE_NEXT,236,45,19,">","Next base item. Clears draft enchantments.");
		add(CHOICE_BACK,9,84,19,"<","Previous known enchantment or level");
		add(CHOICE_NEXT,162,84,19,">","Next known enchantment or level");
		add(ADD,184,84,71,"","Toggle this level. Choosing a different level replaces the previous one.");
		add(SAVE,9,187,154,"Save template","Save with on-demand production. No equipment is consumed.");
		add(DELETE,166,187,89,"Delete","Remove the saved template");
		update();
	}
	private void label(int id,String value) { controls.get(id).setMessage(Component.literal(value)); }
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
		boolean edit=on(Field.OWNER) && on(Field.READY) && on(Field.ROOM_LEVEL);
		show(true,PANEL);
		show(page!=TEMPLATES && on(Field.SLOTS),TEMPLATES);
		show(page!=UPGRADES,UPGRADES);
		if (page==UPGRADES) {
			if (get(Field.TIER)<5) {
				show(edit && on(Field.BOOK) && get(Field.SHARDS)>=get(Field.COST),BUY);
				label(BUY,(get(Field.CONFIRM)==BUY ? "Confirm " : "Upgrade to ")+get(Field.COST)+" slots for "+get(Field.COST)+" shards");
			}
			if (on(Field.REPAIR)) show(on(Field.LOADOUT) && on(Field.READY),REPAIRS);
			else {
				show(edit && on(Field.REPAIR_BOOK) && get(Field.IRON)>=8,ANVIL);
				label(ANVIL,(get(Field.CONFIRM)==ANVIL ? "Confirm repairs" : "Unlock repairs")+" for 8 iron ingots");
			}
		} else if (page==EDIT) {
			show(get(Field.BASES)>1,BASE_BACK,BASE_NEXT);
			show(get(Field.CHOICES)>1,CHOICE_BACK,CHOICE_NEXT);
			show(edit && on(Field.CHOICES),ADD);
			label(ADD,on(Field.SELECTED) ? "Remove" : "Select");
			show(edit && on(Field.VALID),SAVE);
			show(edit && on(Field.SAVED),DELETE);
			label(DELETE,get(Field.CONFIRM)==DELETE ? "Confirm" : "Delete");
		} else if (page==TEMPLATES) {
			show(get(Field.SLOTS)>1,PREV,NEXT);
			show(edit && !on(Field.JOB),EDIT);
			label(EDIT,on(Field.SAVED) ? "Edit template" : "New template");
			if (on(Field.ACTIVE)) show(true,ACTIVE);
			if (!on(Field.SAVED)) return;
			show(edit && !on(Field.JOB),MODE);
			label(MODE,List.of("Disabled","On demand","Keep stock").get(get(Field.MODE)));
			if (get(Field.MODE)==ProductionPolicy.STOCK) show(edit,MIN_DOWN,MIN_UP,MAX_DOWN,MAX_UP);
			if (on(Field.JOB)) show(edit,CANCEL);
			else show(edit && on(Field.MODE) && on(Field.VALID),LESS,MORE,ORDER);
		}
	}
	@Override protected void containerTick() { super.containerTick(); update(); }
	@Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float tick) {
		CookingScreen.panel(g,leftPos,topPos,WIDTH,HEIGHT);
		if (get(Field.PAGE)==TEMPLATES && on(Field.JOB)) {
			g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_background"),leftPos+9,topPos+173,246,5);
			int filled=get(Field.PROGRESS)*246/100;
			if (filled>0) g.blitSprite(RenderPipelines.GUI_TEXTURED,Identifier.withDefaultNamespace("hud/experience_bar_progress"),
				246,5,0,0,leftPos+9,topPos+173,filled,5);
		}
	}
	private void text(GuiGraphicsExtractor g,String value,int x,int y,int width,boolean warning) {
		g.text(font,font.plainSubstrByWidth(value,width),x,y,warning ? WARNING : INK,false);
	}
	private void center(GuiGraphicsExtractor g,String value,int x,int y) { text(g,value,x-font.width(value)/2,y,100,false); }
	private void costs(GuiGraphicsExtractor g,int y,int n) {
		g.fakeItem(new ItemStack(Items.AMETHYST_SHARD),9,y);
		text(g,""+get(Field.PRICE)*n,29,y+4,42,false);
		g.fakeItem(new ItemStack(Items.LAPIS_LAZULI),75,y);
		text(g,""+get(Field.PRICE)*2*n,95,y+4,44,false);
		g.fakeItem(new ItemStack(Items.CLOCK),148,y);
		text(g,get(Field.TIME)*n+"s",168,y+4,86,false);
	}
	@Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my) {
		text(g,title.getString(),9,7,160,false);
		text(g,!on(Field.OWNER) ? "View only" : !on(Field.READY) ? "Storage busy" : "Room tier "+get(Field.ROOM_LEVEL),180,7,75,false);
		if (get(Field.PAGE)==UPGRADES) {
			g.fakeItem(new ItemStack(Items.ENCHANTING_TABLE),9,44);
			text(g,"Template slots: "+get(Field.SLOTS),31,48,222,false);
			text(g,on(Field.BOOK) ? "Available shards: "+get(Field.SHARDS) : "Needs Enchanting Automation Book",9,68,246,!on(Field.BOOK));
			if (get(Field.TIER)==5) text(g,"All slots unlocked",9,89,246,false);
			g.fakeItem(new ItemStack(Items.ANVIL),9,110);
			text(g,on(Field.REPAIR) ? "Entry repairs unlocked" : "Entry repairs",31,114,222,false);
			text(g,!on(Field.REPAIR_BOOK) ? "Needs Repair Automation Book" : !on(Field.REPAIR) ? "Available iron: "+get(Field.IRON) :
				!on(Field.LOADOUT) ? "Needs Loadout Book" : on(Field.ANVIL_READY) ? "Anvil ready" : "Needs an available room anvil",9,134,246,!on(Field.REPAIR_BOOK));
			text(g,on(Field.ROOM_LEVEL) ? "Install books in Cabin Upgrades > Books." : "Install the enchanting room first.",9,178,246,!on(Field.ROOM_LEVEL));
			text(g,"Purchases use unreserved storage materials.",9,194,246,false);
			return;
		}
		var icon=menu.preview();
		String name=icon.isEmpty() ? "No equipment" : icon.getHoverName().getString();
		if (get(Field.PAGE)==EDIT) {
			text(g,name,55,50,175,false);
			text(g,"Known enchantments",9,70,246,false);
			text(g,on(Field.CHOICES) ? menu.label(1) : "None available",33,89,126,!on(Field.CHOICES));
			text(g,"Selected: "+get(Field.LEVELS)+"    Hover gear to inspect",9,114,246,false);
			costs(g,130,1);
			text(g,!on(Field.BASES) ? "Bring gear or learn a crafting recipe." : menu.label(2),9,161,246,!on(Field.VALID));
			return;
		}
		center(g,(get(Field.INDEX)+1)+" / "+get(Field.SLOTS),63,47);
		if (!on(Field.SAVED)) {
			text(g,"Empty template",9,69,246,false);
			text(g,"Choose gear and known enchantments.",9,122,246,false);
			text(g,"Saving a template costs no items.",9,137,246,false);
			return;
		}
		text(g,name,30,70,159,false);
		text(g,"Stock "+get(Field.COUNT),193,70,62,false);
		if (get(Field.MODE)==ProductionPolicy.STOCK) {
			center(g,"Min "+get(Field.MIN),66,113);
			center(g,"Max "+get(Field.MAX),191,113);
		} else text(g,on(Field.MODE) ? "Supports orders and loadout requests." : "Production disabled.",9,113,246,false);
		costs(g,130,on(Field.JOB) ? get(Field.LEFT) : get(Field.AMOUNT));
		if (on(Field.JOB)) {
			text(g,(on(Field.STOCK) ? "Stock" : "Order")+" x"+get(Field.LEFT)+"    "+get(Field.PROGRESS)+"%    "+get(Field.SECONDS)+"s left on item",9,182,246,false);
		} else center(g,""+get(Field.AMOUNT),45,154);
		text(g,menu.label(2),9,196,246,false);
	}
	@Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float tick) {
		super.extractRenderState(g,mx,my,tick);
		if (get(Field.PAGE)==UPGRADES || menu.preview().isEmpty()) return;
		int x=get(Field.PAGE)==EDIT ? 33 : 9, y=get(Field.PAGE)==EDIT ? 46 : 66;
		g.fakeItem(menu.preview(),leftPos+x,topPos+y);
		if (isHovering(x,y,16,16,mx,my)) g.setTooltipForNextFrame(font,menu.preview(),mx,my);
	}
}
