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

import static dev.portablepocketcabin.KitchenPlans.*;
import static dev.portablepocketcabin.ProductionPolicy.*;

/** Server-authoritative recipe and carcass controls. Preview items never leave this menu. */
final class KitchenMenu extends AbstractContainerMenu {
	static final MenuType<KitchenMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("kitchen_automation"),
		new ExtendedMenuType<>(KitchenMenu::new,UUIDUtil.STREAM_CODEC));
	static final int PANEL=0,FOOD=1,MEAT=2,UPGRADES=3,BUY=4,BUY_MEAT=5,PREV=6,NEXT=7,BACK=8,FORWARD=9,
		DEPOSIT=10,RETURN=11,MODE=12,MIN_DOWN=13,MIN_UP=14,MAX_DOWN=15,MAX_UP=16,LESS=17,MORE=18,
		ORDER=19,CANCEL=20,TOGGLE=21,BLOOD=22,SELECT=23,PREF=24,INPUT=25,ACTIVE=26,SEASON=27;
	enum Field { PAGE,OWNER,READY,INSTALLED,BOOK,MEAT_BOOK,TIER,BUTCHER,SLOTS,USED,COST,IRON_COST,SHARDS,IRON,
		INDEX,SIZE,CONFIRM,HELD,COUNT,NEEDED,INGREDIENTS,STEPS,MODE,MIN,MAX,AMOUNT,JOB,LEFT,PROGRESS,
		ENABLED,KEEP,BLOOD,MARKED,PREFERENCE,ALTERNATIVES,VALID,BATCH,HAS_JOB,TASTES,SEASONED,FINISH }
	private final SimpleContainerData data=new SimpleContainerData(Field.values().length);
	private final SimpleContainer icons=new SimpleContainer(3);
	private final UUID cabinId;
	private final ServerPlayer player;
	private List<Identifier> keys=List.of();
	private int page=FOOD,index,input,amount=1,confirm,ticks;

	static void register() {}
	static boolean open(ServerPlayer player,UUID id,boolean meat) {
		var c=CabinRegistry.get(player.level().getServer()).find(id).orElse(null);
		if (!AutomationMenu.valid(player,c) || !player.containerMenu.getCarried().isEmpty()) return false;
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer user) { return id; }
			public Component getDisplayName() { return Component.literal("Kitchen automation"); }
			public KitchenMenu createMenu(int sync,Inventory inventory,Player user) {
				var menu=new KitchenMenu(sync,inventory,id);
				var plans=c.upgrades().storage().automation().policy().kitchen();
				menu.populate(plans.tier()+plans.butcher()==0 ? UPGRADES : meat ? MEAT : FOOD);
				menu.sync();
				return menu;
			}
		}).isPresent();
	}
	KitchenMenu(int sync,Inventory inventory,UUID id) {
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
	@Override public boolean stillValid(Player actor) { return player==null || actor==player && AutomationMenu.valid(player,cabin()); }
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
		icons.setItem(2,label);
	}
	private KitchenRecipes recipes() { return KitchenRecipes.of(player.level().getServer()); }
	private Identifier key() { return keys.isEmpty() ? null : keys.get(index); }
	private void populate(int target) {
		index=input=0;
		amount=1;
		page=target;
		if (page==UPGRADES) { keys=List.of(); return; }
		if (page==MEAT) { keys=CarcassData.all().keySet().stream().sorted().toList(); return; }
		var storage=cabin().upgrades().storage();
		var plans=storage.automation().policy().kitchen();
		var stocked=new HashSet<Item>();
		for (var s : storage.stacks()) stocked.add(s.getItem());
		var list=new LinkedHashSet<>(plans.slots().keySet().stream().sorted().toList());
		for (var k : recipes().keys()) if (stocked.contains(recipes().get(k).result().create().getItem())) list.add(k);
		list.addAll(recipes().keys());
		keys=List.copyOf(list);
	}
	private List<Item> options(CookingRecipe recipe) {
		return recipe.ingredients().stream().filter(i -> i.ingredient().items().count()>1)
			.flatMap(i -> i.ingredient().items()).map(h -> h.value()).distinct().toList();
	}
	private CabinAutomationState.Job job(CabinAutomationState state) {
		return state.jobs().stream().filter(j -> j.room().equals(page==MEAT ? BUTCHERY : KITCHEN) && j.recipe().equals(key())).findFirst().orElse(null);
	}
	private void sync() {
		var c=cabin();
		if (!AutomationMenu.valid(player,c)) return;
		var storage=c.upgrades().storage();
		var state=storage.automation();
		var plans=state.policy().kitchen();
		for (var f : Field.values()) set(f,0);
		icons.clearContent();
		set(Field.PAGE,page);
		set(Field.OWNER,player.getUUID().equals(c.owner()));
		set(Field.READY,CabinAutomation.ready(player.level().getServer(),c));
		set(Field.INSTALLED,CabinKitchen.installed(c));
		set(Field.BOOK,state.unlocked().contains(KITCHEN));
		set(Field.MEAT_BOOK,state.unlocked().contains(BUTCHERY));
		set(Field.TIER,plans.tier());
		set(Field.BUTCHER,plans.butcher());
		set(Field.SLOTS,capacity(plans.tier()));
		set(Field.USED,plans.slots().size());
		set(Field.COST,plans.price(false));
		set(Field.IRON_COST,plans.price(true));
		set(Field.SHARDS,CabinAutomation.available(storage,new ItemStack(Items.AMETHYST_SHARD)));
		set(Field.IRON,CabinAutomation.available(storage,new ItemStack(Items.IRON_INGOT)));
		set(Field.CONFIRM,confirm);
		set(Field.INDEX,index);
		set(Field.SIZE,keys.size());
		set(Field.AMOUNT,amount);
		set(Field.HAS_JOB,state.jobs().stream().anyMatch(j -> j.room().equals(page==MEAT ? BUTCHERY : KITCHEN)));
		if (key()==null) return;
		var current=job(state);
		if (page==MEAT) {
			var animal=plans.animal(key());
			var data=CarcassData.all().get(key());
			if (data==null) return;
			icons.setItem(0,new ItemStack(data.carcass()));
			set(Field.ENABLED,animal.enabled());
			set(Field.KEEP,animal.keep());
			set(Field.BLOOD,animal.blood());
			set(Field.VALID,data.dressing()!=CarcassData.Dressing.NONE);
			status(animal.enabled() ? "Waiting for available carcasses" : "Automatic processing disabled");
		} else {
			var slot=plans.slots().get(key());
			set(Field.HELD,slot!=null);
			var recipe=recipes().get(key());
			if (recipe==null) {
				if (slot!=null) icons.setItem(0,slot.held().getFirst());
				status("Recipe removed. Retrieve samples.");
				return;
			}
			var complexity=recipes().complexity(key());
			var product=recipe.result().create();
			icons.setItem(0,product);
			set(Field.FINISH,KitchenSeasoning.finishing(recipe));
			set(Field.BATCH,product.getCount());
			set(Field.NEEDED,complexity.tier());
			set(Field.INGREDIENTS,complexity.ingredients());
			set(Field.STEPS,complexity.steps());
			set(Field.COUNT,slot!=null ? KitchenSeasoning.count(storage,recipe) : CabinAutomation.available(storage,product));
			if (slot==null) {
				boolean possible=plans.deposit(storage,recipes(),key())!=null;
				set(Field.VALID,possible);
				status(plans.tier()<complexity.tier() ? "Upgrade the kitchen first" : plans.slots().size()>=capacity(plans.tier()) ?
					"All slots in use" : possible ? "Ready to deposit" : "Needs 10 free samples and a unique dish");
				return;
			}
			var rule=slot.rule();
			set(Field.TASTES,!recipe.tastes().isEmpty());
			set(Field.SEASONED,slot.season());
			set(Field.MODE,rule.mode());
			set(Field.MIN,rule.min());
			set(Field.MAX,rule.max());
			set(Field.PREFERENCE,rule.preference());
			var options=options(recipe);
			set(Field.ALTERNATIVES,options.size());
			if (!options.isEmpty()) {
				input%=options.size();
				var item=new ItemStack(options.get(input));
				icons.setItem(1,item);
				set(Field.MARKED,rule.ingredients().contains(id(item)));
			}
			status(on(Field.FINISH) ? "Counter finish needs matching seasoning" : "10 samples held separately");
		}
		if (current!=null) {
			set(Field.JOB,true);
			set(Field.LEFT,current.remaining());
			var step=recipes().get(current.step());
			if (step!=null) set(Field.PROGRESS,(int)Math.min(100,100L*current.elapsed()/KitchenStation.duration(step)));
			status(new KitchenProduction(player.level(),c,storage).advance(current,false).status());
		}
	}
	@Override public void broadcastChanges() {
		if (player!=null && ++ticks%10==0) sync();
		super.broadcastChanges();
	}

	@Override public boolean clickMenuButton(Player actor,int button) {
		if (player==null || !stillValid(actor)) return false;
		var c=cabin();
		var server=player.level().getServer();
		var storage=c.upgrades().storage();
		var state=storage.automation();
		var plans=state.policy().kitchen();
		var current=job(state);
		if (button!=confirm) confirm=0;
		if (button==PANEL) return AutomationMenu.open(player,cabinId,AutomationMenu.CRAFT,null);
		if (button>=FOOD && button<=UPGRADES) populate(button);
		else if (!keys.isEmpty() && button>=PREV && button<=FORWARD) {
			index=Math.floorMod(index+switch(button) { case PREV -> -1; case NEXT -> 1; case BACK -> -10; default -> 10; },keys.size());
			input=0;
			amount=1;
		} else if (button==ACTIVE && page!=UPGRADES) {
			for (var j : state.jobs()) if (keys.contains(j.recipe())) { index=keys.indexOf(j.recipe()); input=0; break; }
		} else {
			if (!player.getUUID().equals(c.owner()) || !CabinAutomation.ready(server,c) || !CabinKitchen.installed(c)) return false;
			if (page==UPGRADES && (button==BUY || button==BUY_MEAT)) {
				if (confirm==0) { confirm=button; sync(); return true; }
				confirm=0;
				storage=plans.purchase(storage,button==BUY_MEAT);
			} else if (key()==null) return false;
			else if (page==MEAT && state.unlocked().contains(BUTCHERY) && plans.butcher()>0) {
				var rule=plans.animal(key());
				if (button==TOGGLE) {
					rule=new Animal(!rule.enabled(),rule.keep(),rule.blood());
					if (current!=null) storage=storage.withAutomation(state.jobs(state.jobs().stream().filter(j -> j!=current).toList()));
				} else if (button==BLOOD && plans.butcher()==4) rule=new Animal(rule.enabled(),rule.keep(),!rule.blood());
				else if (button==MIN_DOWN || button==MIN_UP) rule=new Animal(rule.enabled(),Math.clamp(rule.keep()+(button==MIN_UP ? 1 : -1),0,256),rule.blood());
				else return false;
				storage=KitchenPlans.save(storage,plans.animal(key(),rule));
			} else if (page==FOOD && state.unlocked().contains(KITCHEN)) {
				var slot=plans.slots().get(key());
				if (button==DEPOSIT || button==RETURN) {
					if (confirm==0) { confirm=button; sync(); return true; }
					confirm=0;
					storage=button==DEPOSIT ? plans.deposit(storage,recipes(),key()) : plans.reclaim(storage,key());
				} else if (slot!=null && recipes().get(key())!=null) {
					var rule=slot.rule();
					int min=rule.min(),max=rule.max();
					if (button==LESS || button==MORE) amount=Math.clamp(amount+(button==MORE ? 1 : -1),1,64);
					else if (button==SEASON && !recipes().get(key()).tastes().isEmpty())
						storage=KitchenPlans.save(storage,plans.slot(key(),new KitchenPlans.Slot(slot.held(),rule,!slot.season())));
					else if (button==CANCEL && current!=null) {
						storage=storage.withAutomation(state.jobs(state.jobs().stream().filter(j -> j!=current).toList()));
						if (current.stock()) rule=rule.targets(DEMAND,min,max);
					} else if (button==ORDER && current==null && rule.mode()!=OFF) {
						var orders=new ArrayList<>(state.jobs());
						if (orders.isEmpty()) state=state.policy(state.policy().checked(server.overworld().getGameTime()));
						orders.addFirst(KitchenProduction.order(key(),amount,false));
						storage=storage.withAutomation(state.jobs(orders));
					} else if (button==MODE && current==null) rule=rule.targets(rule.mode()==DEMAND ? STOCK : DEMAND,min,max);
					else if (button==MIN_DOWN || button==MIN_UP) rule=rule.targets(rule.mode(),Math.clamp(min+(button==MIN_UP?1:-1),1,max),max);
					else if (button==MAX_DOWN || button==MAX_UP) rule=rule.targets(rule.mode(),min,Math.clamp(max+(button==MAX_UP?1:-1),min,1024));
					else if (button==PREF) rule=rule.preferences((rule.preference()+1)%3,rule.ingredients());
					else if (button==INPUT || button==SELECT) {
						var options=options(recipes().get(key()));
						if (options.isEmpty()) return false;
						if (button==INPUT) input=(input+1)%options.size();
						else {
							var selected=new ArrayList<>(rule.ingredients());
							var item=BuiltInRegistries.ITEM.getKey(options.get(input%options.size()));
							if (!selected.remove(item)) selected.add(item);
							rule=rule.preferences(rule.preference(),selected);
						}
					} else return false;
					if (!rule.equals(slot.rule())) storage=KitchenPlans.save(storage,plans.slot(key(),new KitchenPlans.Slot(slot.held(),rule,slot.season())));
				} else return false;
			} else return false;
			if (storage==null) {
				player.sendSystemMessage(Component.literal("Check free storage, deposits and upgrade requirements."));
				sync();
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
