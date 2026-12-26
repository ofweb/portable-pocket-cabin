package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import java.util.*;

import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

final class BrewingMenu extends AbstractContainerMenu {
	static final MenuType<BrewingMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("brewing_controls"),
		new ExtendedMenuType<>(BrewingMenu::new,UUIDUtil.STREAM_CODEC));
	static final int PANEL=0,MANUAL=1,AUTO=2,BUY=3,PREV=4,NEXT=5,BACK=6,FORWARD=7,
		DEPOSIT=8,RETURN=9,MODE=10,MIN_DOWN=11,MIN_UP=12,MAX_DOWN=13,MAX_UP=14,LESS=15,MORE=16,
		ORDER=17,CANCEL=18,EXACT=19,ACTIVE=20,STAND=21,VANILLA=22,FILL=23,STEP=24,HELD=25;
	enum Field { AUTO,OWNER,READY,LEVEL,STORAGE,BOOK,TIER,SLOTS,USED,SHARDS,INDEX,SIZE,CONFIRM,HELD,COUNT,
		STEPS,MODE,MIN,MAX,AMOUNT,JOB,LEFT,PROGRESS,EXACT,VALID,HAS_JOB,STAND,STEP,FUEL,BOTTLES,VARIANT,
		A,B,C,D,E,F,G,H }
	private final SimpleContainerData data=new SimpleContainerData(Field.values().length);
	private final SimpleContainer icons=new SimpleContainer(12);
	private final UUID cabinId;
	private final ServerPlayer player;
	private List<Identifier> keys=List.of();
	private int index,step,stand,amount=1,bottles=3,confirm=-1,ticks;
	private boolean auto;

	private static boolean valid(ServerPlayer player,CabinRecord c) {
		return !player.isSpectator() && player.isAlive() && CabinStorage.mayUse(c,player.getUUID())
			&& !c.upgrades().operationInProgress() && CabinReconciliation.isOccupant(player,c);
	}
	static void register() {}
	static boolean open(ServerPlayer player,UUID id,int stand,boolean auto) {
		var c=CabinRegistry.get(player.level().getServer()).find(id).orElse(null);
		if (!valid(player,c) || !player.containerMenu.getCarried().isEmpty()) return false;
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer user) { return id; }
			public Component getDisplayName() { return Component.literal("Potion room"); }
			public BrewingMenu createMenu(int sync,Inventory inventory,Player user) {
				var menu=new BrewingMenu(sync,inventory,id);
				menu.auto=auto;
				menu.stand=stand;
				menu.keys=BrewingRecipes.of(player.level()).keys;
				menu.index=Math.max(0,menu.keys.indexOf(PortablePocketCabin.id("brew/potion/healing")));
				menu.sync();
				return menu;
			}
		}).isPresent();
	}
	BrewingMenu(int sync,Inventory inventory,UUID id) {
		super(TYPE,sync);
		cabinId=id;
		player=inventory.player instanceof ServerPlayer p ? p : null;
		addDataSlots(data);
		for (int i=0;i<icons.getContainerSize();i++) addSlot(new net.minecraft.world.inventory.Slot(icons,i,-1000,-1000) {
			@Override public boolean mayPickup(Player p) { return false; }
			@Override public boolean mayPlace(ItemStack stack) { return false; }
			@Override public boolean isFake() { return true; }
		});
	}
	private CabinRecord cabin() { return CabinRegistry.get(player.level().getServer()).find(cabinId).orElse(null); }
	@Override public boolean stillValid(Player actor) { return player==null || actor==player && valid(player,cabin()); }
	@Override public ItemStack quickMoveStack(Player user,int slot) { return ItemStack.EMPTY; }
	@Override public void clicked(int slot,int button,ContainerInput input,Player user) {}
	int get(Field field) { return data.get(field.ordinal()); }
	boolean on(Field field) { return get(field)>0; }
	private void set(Field field,int value) { data.set(field.ordinal(),Math.min(32767,value)); }
	private void set(Field field,boolean value) { set(field,value ? 1 : 0); }
	ItemStack icon(int i) { return icons.getItem(i); }
	private void status(String message) {
		var label=new ItemStack(Items.PAPER);
		label.set(DataComponents.CUSTOM_NAME,Component.literal(message));
		icons.setItem(11,label);
	}
	private BrewingStandBlockEntity station(CabinRecord c) {
		var positions = CabinBrewing.stands(c,c.upgrades().brewing().level());
		return stand<positions.size() && player.level().getBlockEntity(positions.get(stand)) instanceof BrewingStandBlockEntity entity ? entity : null;
	}
	private BrewingRecipes.Route route() { return BrewingRecipes.of(player.level()).routes.get(keys.get(index)); }
	private CabinAutomationState.Job job(CabinAutomationState state) {
		return state.jobs().stream().filter(j -> j.room().equals(BrewingPlans.ROOM) && j.recipe().equals(keys.get(index))).findFirst().orElse(null);
	}
	private void sync() {
		var c = cabin();
		if (!valid(player,c) || keys.isEmpty()) return;
		var storage=c.upgrades().storage();
		var state=storage.automation();
		var plans=BrewingPlans.of(storage);
		var route=route();
		var slot=plans.slots().get(route.key());
		var current=job(state);
		for (var f : Field.values()) set(f,0);
		icons.clearContent();
		set(Field.AUTO,auto);
		set(Field.OWNER,player.getUUID().equals(c.owner()));
		set(Field.READY,CabinAutomation.ready(player.level().getServer(),c));
		set(Field.LEVEL,c.upgrades().brewing().level());
		set(Field.STORAGE,storage.level());
		set(Field.BOOK,state.unlocked().contains(BrewingPlans.BOOK));
		set(Field.TIER,plans.tier());
		set(Field.SLOTS,plans.capacity());
		set(Field.USED,plans.slots().size());
		set(Field.SHARDS,BrewingProduction.available(storage,new ItemStack(Items.AMETHYST_SHARD)));
		set(Field.CONFIRM,confirm);
		set(Field.INDEX,index+1);
		set(Field.SIZE,keys.size());
		set(Field.COUNT,storage.count(route.output()));
		String variant=route.key().getPath();
		set(Field.VARIANT,variant.contains("/long_") ? 1 : variant.contains("/strong_") ? 2 : 0);
		set(Field.STEPS,route.steps().size());
		set(Field.STAND,stand+1);
		set(Field.STEP,step+1);
		set(Field.BOTTLES,bottles);
		set(Field.AMOUNT,amount);
		set(Field.HAS_JOB,state.jobs().stream().anyMatch(j -> j.room().equals(BrewingPlans.ROOM)));
		icons.setItem(0,route.output().copy());
		icons.setItem(1,BrewingRecipes.water());
		for (int i=0;i<route.steps().size();i++) {
			var item=route.steps().get(i).reagent();
			icons.setItem(i+2,item.copy());
			int n=BrewingProduction.available(storage,item);
			if (!auto) for (int j=0;j<36;j++) {
				var held=player.getInventory().getItem(j);
				if (ItemStack.isSameItemSameComponents(item,held)) n+=held.getCount();
			}
			set(Field.values()[Field.A.ordinal()+i],n);
		}
		if (!auto) {
			var s=station(c);
			if (s!=null) set(Field.FUEL,((BrewingWork)s).cabinFuel());
			var next=route.steps().get(step);
			icons.setItem(10,next.output().copy());
			var trial=new ManualBrewing(player,c,s).fill(next,bottles,false);
			set(Field.VALID,trial.ready());
			status(trial.message());
			return;
		}
		if (!on(Field.LEVEL)) status("Install a potion room first");
		else if (!on(Field.STORAGE)) status("Install central storage first");
		else if (!on(Field.BOOK)) status("Install the Brewing Automation Book");
		else if (slot==null) {
			set(Field.VALID,plans.slots().size()<plans.capacity() && BrewingProduction.available(storage,route.output())>=3);
			status(plans.tier()==0 ? "Buy the first tier to unlock two slots" : plans.slots().size()==plans.capacity()
				? "All brewing slots in use" : "Hold three matching potions from storage");
		} else {
			set(Field.HELD,true);
			set(Field.EXACT,slot.exact());
			set(Field.MODE,slot.stock());
			set(Field.MIN,slot.min());
			set(Field.MAX,slot.max());
			status("Three potions held • refundable");
			if (current!=null) {
				set(Field.JOB,true);
				set(Field.LEFT,current.remaining());
				set(Field.STEP,BrewingProduction.index(route,current)+1);
				set(Field.PROGRESS,current.elapsed()/4);
				status(BrewingProduction.advance(player.level(),c,storage,current,0).status());
			}
		}
	}
	@Override public void broadcastChanges() {
		if (player!=null && ++ticks%10==0) sync();
		super.broadcastChanges();
	}
	@Override public boolean clickMenuButton(Player actor,int button) {
		if (player==null || !stillValid(actor) || keys.isEmpty()) return false;
		var c=cabin();
		var server=player.level().getServer();
		var storage=c.upgrades().storage();
		var state=storage.automation();
		var plans=BrewingPlans.of(storage);
		var route=route();
		var key=route.key();
		var slot=plans.slots().get(key);
		var current=job(state);
		if (button!=confirm) confirm=-1;
		if (button==PANEL) return AutomationMenu.open(player,cabinId,AutomationMenu.CRAFT,null);
		if (button==MANUAL || button==AUTO) auto=button==AUTO;
		else if (button>=PREV && button<=FORWARD || button==ACTIVE || button==HELD) {
			int change=switch(button) { case PREV -> -1; case BACK -> -10; case FORWARD -> 10; default -> 1; };
			for (int i=0;i<keys.size();i++) {
				index=Math.floorMod(index+change,keys.size());
				if (button==ACTIVE ? job(state)!=null : button!=HELD || plans.slots().containsKey(keys.get(index))) break;
			}
			step=0;
			amount=1;
		} else if (!auto) {
			if (!CabinBrewing.installed(c)) return false;
			if (button==STAND) stand=(stand+1)%CabinBrewing.count(c.upgrades().brewing().level());
			else if (button==STEP) step=(step+1)%route.steps().size();
			else if (button==LESS || button==MORE) bottles=Math.clamp(bottles+(button==MORE ? 1 : -1),1,3);
			else if (button==VANILLA && station(c)!=null) return player.openMenu(station(c)).isPresent();
			else if (button==FILL) {
				if (!new ManualBrewing(player,c,station(c)).fill(route.steps().get(step),bottles,true).ready()) return false;
				if (step+1<route.steps().size()) step++;
			} else return false;
		} else {
			if ((!player.getUUID().equals(c.owner()) && button!=LESS && button!=MORE && button!=ORDER) || !CabinAutomation.ready(server,c)
				|| !CabinBrewing.installed(c) || !state.unlocked().contains(BrewingPlans.BOOK)) return false;
			if ((button==DEPOSIT || button==RETURN || button==BUY) && confirm!=button) {
				confirm=button;
				sync();
				return true;
			}
			confirm=-1;
			if (button==BUY && plans.tier()<c.upgrades().brewing().level()) {
				int cost=(plans.tier()+1)*8;
				var shards=new ItemStack(Items.AMETHYST_SHARD);
				if (BrewingProduction.available(storage,shards)<cost) return false;
				storage=new BrewingPlans(plans.tier()+1,plans.slots()).apply(storage.withdraw(shards,cost).state());
			} else if (button==DEPOSIT) storage=BrewingProduction.pledge(storage,route);
			else if (button==RETURN) storage=BrewingProduction.refund(storage,key);
			else if (slot!=null) {
				int min=slot.min(),max=slot.max();
				boolean stock=slot.stock(),exact=slot.exact();
				if (button==CANCEL && current!=null) {
					if (current.batch().isPresent()) {
						var physical=BrewingProduction.find(player.level(),c,current);
						if (physical==null) return false;
						((BrewingWork)physical).cabinBatch(null);
					}
					storage=storage.withAutomation(state.jobs(state.jobs().stream().filter(j -> j!=current).toList()));
					if (current.stock()) stock=false;
				} else if (current!=null) return false;
				else if (button==LESS || button==MORE) amount=Math.clamp(amount+(button==MORE ? 1 : -1),1,1024);
				else if (button==ORDER) {
					var jobs=new ArrayList<>(state.jobs());
					if (jobs.isEmpty()) state=state.policy(state.policy().checked(server.overworld().getGameTime()));
					jobs.addFirst(BrewingProduction.order(key,amount,false));
					storage=storage.withAutomation(state.jobs(jobs));
				} else if (button==MODE) stock=!stock;
				else if (button==EXACT) exact=!exact;
				else if (button==MIN_DOWN || button==MIN_UP) min=Math.clamp(min+(button==MIN_UP ? 1 : -1),1,max);
				else if (button==MAX_DOWN || button==MAX_UP) max=Math.clamp(max+(button==MAX_UP ? 1 : -1),min,1024);
				else return false;
				if (min!=slot.min() || max!=slot.max() || stock!=slot.stock() || exact!=slot.exact())
					storage=plans.change(key,new BrewingPlans.Slot(slot.deposit(),exact,stock,min,max)).apply(storage);
			} else return false;
			if (storage==null) {
				player.sendSystemMessage(Component.literal("Check storage space and free samples."));
				return false;
			}
			if (storage!=c.upgrades().storage()) {
				CabinRegistry.get(server).updateUpgradeState(cabinId,c.upgrades().withStorage(storage));
				CabinRegistry.flush(server);
			}
		}
		sync();
		return true;
	}
}
