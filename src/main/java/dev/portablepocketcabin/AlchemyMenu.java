package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import java.util.*;
import static dev.portablepocketcabin.AlchemicalGarden.*;

final class AlchemyMenu extends AbstractContainerMenu {
	static final MenuType<AlchemyMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("alchemy"),
		new ExtendedMenuType<>(AlchemyMenu::new,UUIDUtil.STREAM_CODEC));
	static final int BACK=0,BUY=1,PREV=2,NEXT=3,LEFT=4,RIGHT=5,PLANT=6,RUN=7,TOGGLE=8,
		MIN_DOWN=9,MIN_UP=10,MAX_DOWN=11,MAX_UP=12;
	enum Field { TIER,INDEX,CHOICE,OWNER,READY,ROOM,ACCESS,AUTOMATION,BUYABLE,KNOWN,SELECTED,PLANTABLE,
		AUTO,STOCK,MIN,MAX,BUSY,SECONDS,AMOUNT,RUNNABLE,CONFIRM }
	private final SimpleContainerData data=new SimpleContainerData(Field.values().length);
	private final UUID id;
	private final ServerPlayer player;
	private int index,choice,confirm=-1,ticks;
	static void register() {}
	static boolean open(ServerPlayer player,UUID id,int index) {
		var cabin=CabinRegistry.get(player.level().getServer()).find(id).orElse(null);
		if (!AutomationMenu.valid(player,cabin) || !player.containerMenu.getCarried().isEmpty()) return false;
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer user) { return id; }
			public Component getDisplayName() { return Component.literal("Alchemical garden"); }
			public AlchemyMenu createMenu(int sync,Inventory inventory,Player user) {
				var menu=new AlchemyMenu(sync,inventory,id);
				menu.select(cabin.upgrades().greenhouse().garden(),index);
				menu.sync();
				return menu;
			}
		}).isPresent();
	}
	AlchemyMenu(int sync,Inventory inventory,UUID id) {
		super(TYPE,sync);
		this.id=id;
		player=inventory.player instanceof ServerPlayer p ? p : null;
		addDataSlots(data);
	}
	private CabinRecord cabin() { return CabinRegistry.get(player.level().getServer()).find(id).orElse(null); }
	@Override public boolean stillValid(Player actor) { return player==null || actor==player && AutomationMenu.valid(player,cabin()); }
	@Override public ItemStack quickMoveStack(Player user,int slot) { return ItemStack.EMPTY; }
	@Override public void clicked(int slot,int button,ContainerInput input,Player user) {}
	int get(Field f) { return data.get(f.ordinal()); }
	boolean on(Field f) { return get(f)>0; }
	private void set(Field f,int n) { data.set(f.ordinal(),Math.min(n,32767)); }
	private void set(Field f,boolean b) { set(f,b?1:0); }
	private void select(AlchemicalGarden garden,int pos) {
		index=garden.plots().isEmpty()?0:Math.floorMod(pos,garden.plots().size());
		choice=garden.plots().isEmpty()?0:Math.max(0,garden.plots().get(index).selected());
	}
	private boolean ready(CabinRecord c) {
		var server=player.level().getServer();
		return CabinAutomation.ready(server,c) && !CabinGreenhouseGrowth.hasPending(server,id);
	}
	private void sync() {
		var c=cabin();
		if (!AutomationMenu.valid(player,c)) return;
		var garden=c.upgrades().greenhouse().garden();
		var s=c.upgrades().storage();
		var books=s.automation().unlocked();
		var crop=Culture.values()[choice];
		var target=garden.target(crop);
		var plot=garden.tier()==0 ? Plot.EMPTY : garden.plots().get(index);
		long now=player.level().getServer().overworld().getGameTime();
		set(Field.TIER,garden.tier());
		set(Field.INDEX,index);
		set(Field.CHOICE,choice);
		set(Field.OWNER,player.getUUID().equals(c.owner()));
		set(Field.READY,ready(c));
		set(Field.ROOM,c.upgrades().greenhouse().level()>0);
		set(Field.ACCESS,books.contains(BOOK));
		set(Field.AUTOMATION,books.contains(AUTO));
		set(Field.BUYABLE,garden.upgrade(s)!=null);
		set(Field.KNOWN,plot.knows(crop));
		set(Field.SELECTED,plot.culture()==crop);
		set(Field.PLANTABLE,garden.tier()>0 && garden.plant(s,index,crop)!=null);
		set(Field.AUTO,plot.auto());
		set(Field.STOCK,s.count(new ItemStack(crop.output)));
		set(Field.MIN,target.min());
		set(Field.MAX,target.max());
		set(Field.BUSY,plot.amount()>0);
		set(Field.SECONDS,(int)Math.clamp(Math.ceilDiv(plot.end()-now,20),0,32767));
		set(Field.AMOUNT,plot.ready(now)?plot.amount():0);
		set(Field.RUNNABLE,plot.amount()==0 ? pay(s,crop.feed)!=null : plot.ready(now) && garden.harvest(s,index,now)!=null);
		set(Field.CONFIRM,confirm);
	}
	@Override public void broadcastChanges() {
		if (player!=null && ++ticks%10==0) sync();
		super.broadcastChanges();
	}
	@Override public boolean clickMenuButton(Player actor,int button) {
		if (player==null || !stillValid(actor)) return false;
		if (button==BACK) return AutomationMenu.open(player,id,AutomationMenu.GARDEN,null);
		var c=cabin();
		var garden=c.upgrades().greenhouse().garden();
		var s=c.upgrades().storage();
		var books=s.automation().unlocked();
		boolean confirmed=button==confirm;
		confirm=-1;
		if (button==NEXT || button==PREV) select(garden,index+(button==NEXT?1:-1));
		else if (button==LEFT || button==RIGHT) choice=Math.floorMod(choice+(button==RIGHT?1:-1),Culture.values().length);
		else {
			if (!ready(c) || c.upgrades().greenhouse().level()==0 || !books.contains(BOOK)) return false;
			if (button!=RUN && !player.getUUID().equals(c.owner())) return false;
			var level=player.level();
			long now=level.getServer().overworld().getGameTime();
			Change change;
			if (button==BUY) change=garden.upgrade(s);
			else {
				if (index>=garden.plots().size()) return false;
				var p=garden.plots().get(index);
				var crop=Culture.values()[choice];
				if (button==PLANT) change=garden.plant(s,index,crop);
				else {
					if (p.culture()!=crop) return false;
					if (button==RUN) {
						if (p.auto()) return false;
						change=p.amount()==0 ? garden.start(s,index,now,level.getRandom()) : garden.harvest(s,index,now);
					} else {
						if (!books.contains(AUTO)) return false;
						if (button==TOGGLE) {
							// Enabling automation on a mature manual plot must not backdate repeat cycles.
							if (!p.auto() && p.ready(now)) p=new Plot(p.learned(),p.selected(),false,0,p.amount());
							change=new Change(garden.plot(index,p.automatic(!p.auto())),s);
						} else {
							var target=garden.target(crop);
							int min=target.min(),max=target.max();
							switch (button) {
								case MIN_DOWN,MIN_UP -> min=Math.clamp(min+(button==MIN_UP?1:-1),1,max);
								case MAX_DOWN,MAX_UP -> max=Math.clamp(max+(button==MAX_UP?1:-1),min,32000);
								default -> { return false; }
							}
							change=new Change(garden.target(crop,new Target(min,max,target.filling())),s);
						}
					}
				}
			}
			if (change==null) { sync(); return false; }
			if (!confirmed && (button==BUY || button==PLANT)) { confirm=button; sync(); return true; }
			var updated=CabinRegistry.get(level.getServer()).updateUpgradeState(id,change.apply(c.upgrades()));
			AlchemicalGarden.display(level,updated,now);
		}
		sync();
		return true;
	}
}
