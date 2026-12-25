package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import java.util.*;

import static dev.portablepocketcabin.GearPlans.*;
import static dev.portablepocketcabin.ProductionPolicy.*;

/** Server-owned draft. Only immutable specifications and orders reach the registry. */
final class GearMenu extends AbstractContainerMenu {
	static final MenuType<GearMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("gear"),
		new ExtendedMenuType<>(GearMenu::new,UUIDUtil.STREAM_CODEC));
	static final int PANEL=0,TEMPLATES=1,UPGRADES=2,REPAIRS=3,BUY=4,ANVIL=5,PREV=6,NEXT=7,EDIT=8,
		BASE_BACK=9,BASE_NEXT=10,CHOICE_BACK=11,CHOICE_NEXT=12,ADD=13,SAVE=14,DELETE=15,MODE=16,
		MIN_DOWN=17,MIN_UP=18,MAX_DOWN=19,MAX_UP=20,LESS=21,MORE=22,ORDER=23,CANCEL=24,ACTIVE=25;
	enum Field { PAGE,OWNER,READY,ROOM_LEVEL,BOOK,REPAIR_BOOK,LOADOUT,ANVIL_READY,REPAIR,TIER,SLOTS,COST,
		SHARDS,IRON,INDEX,SAVED,VALID,CHOICES,SELECTED,LEVELS,PRICE,TIME,COUNT,MODE,MIN,MAX,
		AMOUNT,JOB,STOCK,LEFT,PROGRESS,SECONDS,CONFIRM,ACTIVE,BASES }
	private final SimpleContainerData data=new SimpleContainerData(Field.values().length);
	private final SimpleContainer icons=new SimpleContainer(3);
	private final UUID id;
	private final ServerPlayer player;
	private int page=TEMPLATES,index,base,choice,amount=1,confirm,ticks;
	private List<Item> bases=List.of();
	private record Choice(Identifier id,int level,Component name) {}
	private List<Choice> choices=List.of();
	private final Map<Identifier,Integer> levels=new HashMap<>();

	static void register() {}
	static boolean open(ServerPlayer player,UUID id,boolean upgrades) {
		var c=CabinRegistry.get(player.level().getServer()).find(id).orElse(null);
		if (!AutomationMenu.valid(player,c) || !player.containerMenu.getCarried().isEmpty()) return false;
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer user) { return id; }
			public Component getDisplayName() { return Component.literal("Equipment automation"); }
			public GearMenu createMenu(int sync,Inventory inventory,Player user) {
				var menu=new GearMenu(sync,inventory,id);
				var gear=c.upgrades().storage().automation().policy().gear();
				if (upgrades || gear.slots()==0) menu.page=UPGRADES;
				else if (GearProduction.active(player.level(),c)!=null) menu.focus(gear,c.upgrades().storage());
				menu.sync();
				return menu;
			}
		}).isPresent();
	}

	GearMenu(int sync,Inventory inventory,UUID id) {
		super(TYPE,sync);
		this.id=id;
		player=inventory.player instanceof ServerPlayer p ? p : null;
		addDataSlots(data);
		for (int i=0;i<icons.getContainerSize();i++) addSlot(new Slot(icons,i,-1000,-1000) {
			@Override public boolean mayPickup(Player p) { return false; }
			@Override public boolean mayPlace(ItemStack stack) { return false; }
			@Override public boolean isFake() { return true; }
		});
	}
	private CabinRecord cabin() { return CabinRegistry.get(player.level().getServer()).find(id).orElse(null); }
	@Override public boolean stillValid(Player actor) { return player==null || actor==player && AutomationMenu.valid(player,cabin()); }
	@Override public ItemStack quickMoveStack(Player user,int slot) { return ItemStack.EMPTY; }
	@Override public void clicked(int slot,int button,ContainerInput input,Player user) {}
	int get(Field field) { return data.get(field.ordinal()); }
	boolean on(Field field) { return get(field)>0; }
	private void set(Field field,int value) { data.set(field.ordinal(),Math.min(32767,value)); }
	private void set(Field field,boolean value) { set(field,value ? 1 : 0); }
	ItemStack preview() { return icons.getItem(0); }
	String label(int i) { return icons.getItem(i).isEmpty() ? "" : icons.getItem(i).getHoverName().getString(); }
	private void label(int i,Component text) {
		var stack=new ItemStack(Items.PAPER);
		stack.set(DataComponents.CUSTOM_NAME,text);
		icons.setItem(i,stack);
	}
	private void begin(CabinRecord c,Template saved) {
		var storage=c.upgrades().storage();
		var available=new LinkedHashSet<Item>();
		if (saved!=null) available.add(saved.plain().getItem());
		for (var s : storage.stacks()) available.add(s.getItem());
		for (var s : CabinEnchantmentLibrary.inventory(player)) available.add(s.getItem());
		for (var rule : storage.automation().policy().recipes().values())
			BuiltInRegistries.ITEM.getOptional(rule.product()).ifPresent(available::add);
		bases=available.stream().filter(item -> {
			var stack=new ItemStack(item);
			return stack.isDamageableItem() && CabinEnchantmentLibrary.vanilla(stack);
		}).toList();
		page=EDIT;
		base=0;
		levels.clear();
		if (saved!=null) levels.putAll(saved.levels());
		options(c);
	}
	private void options(CabinRecord c) {
		choice=0;
		var list=new ArrayList<Choice>();
		if (!bases.isEmpty()) {
			var item=new ItemStack(bases.get(base));
			var library=c.upgrades().enchanting();
			var registry=player.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
			for (var e : library.known().entrySet()) {
				var holder=registry.get(e.getKey()).orElse(null);
				if (holder==null || !holder.value().isSupportedItem(item)) continue;
				int limit=Math.min(library.limit(),Math.min(e.getValue(),holder.value().getMaxLevel()));
				for (int n=limit;n>=1;n--) list.add(new Choice(e.getKey(),n,Enchantment.getFullname(holder,n)));
			}
		}
		list.sort(Comparator.comparing(Choice::id));
		choices=List.copyOf(list);
	}
	private Template draft() {
		return bases.isEmpty() ? null : new Template(index,BuiltInRegistries.ITEM.getKey(bases.get(base)),levels,DEMAND,1,2);
	}
	private CabinAutomationState.Job job(CabinStorageState storage,Template template) {
		return template==null ? null : storage.automation().jobs().stream().filter(j -> j.room().equals(ROOM)
			&& j.recipe().equals(template.key())).findFirst().orElse(null);
	}
	private void focus(GearPlans gear,CabinStorageState storage) {
		for (var order : storage.automation().jobs()) {
			var t=gear.find(order.recipe());
			if (t!=null) { index=t.slot(); return; }
		}
	}
	private void sync() {
		var c=cabin();
		if (!AutomationMenu.valid(player,c)) return;
		var storage=c.upgrades().storage();
		var state=storage.automation();
		var gear=state.policy().gear();
		var library=c.upgrades().enchanting();
		for (var f : Field.values()) set(f,0);
		icons.clearContent();
		set(Field.PAGE,page);
		set(Field.OWNER,player.getUUID().equals(c.owner()));
		set(Field.READY,CabinAutomation.ready(player.level().getServer(),c));
		set(Field.ROOM_LEVEL,library.level());
		set(Field.BOOK,state.unlocked().contains(ROOM));
		set(Field.REPAIR_BOOK,state.unlocked().contains(GearPlans.REPAIR));
		set(Field.LOADOUT,state.loadoutBookInstalled());
		set(Field.REPAIR,gear.repair());
		set(Field.ANVIL_READY,GearRepairs.ready(player.level(),c));
		set(Field.TIER,gear.tier());
		set(Field.SLOTS,gear.slots());
		set(Field.COST,gear.price(false));
		set(Field.SHARDS,CabinAutomation.available(storage,new ItemStack(Items.AMETHYST_SHARD)));
		set(Field.IRON,CabinAutomation.available(storage,new ItemStack(Items.IRON_INGOT)));
		set(Field.CONFIRM,confirm);
		set(Field.INDEX,index);
		set(Field.AMOUNT,amount);
		set(Field.ACTIVE,state.jobs().stream().anyMatch(j -> j.room().equals(ROOM)));
		if (page==UPGRADES) return;
		var saved=gear.at(index);
		var t=page==EDIT ? draft() : saved;
		set(Field.SAVED,saved!=null);
		if (page==EDIT) {
			set(Field.BASES,bases.size());
			set(Field.CHOICES,choices.size());
			if (!choices.isEmpty()) {
				var option=choices.get(choice);
				label(1,option.name());
				set(Field.SELECTED,levels.getOrDefault(option.id(),0)==option.level());
			}
		}
		if (t==null) return;
		var output=t.result(library,player.registryAccess());
		set(Field.VALID,!output.isEmpty());
		icons.setItem(0,output.isEmpty() ? t.plain() : output);
		set(Field.LEVELS,t.levels().size());
		set(Field.PRICE,t.shards());
		set(Field.TIME,t.ticks()/20);
		set(Field.MODE,t.mode());
		set(Field.MIN,t.min());
		set(Field.MAX,t.max());
		if (output.isEmpty()) {
			label(2,Component.literal(t.levels().isEmpty() ? "Select at least one enchantment." : "Conflicting or unavailable enchantments."));
			return;
		}
		set(Field.COUNT,storage.count(output));
		var order=job(storage,t);
		var plan=GearProduction.plan(player.level(),c,storage,t);
		String status=switch(plan.status()) {
			case READY -> plan.recipe()==null ? "Ready" : (order==null ? "First craft " : "Making ")+plan.recipe().result().getHoverName().getString();
			case RECIPE -> "Disabled or unavailable";
			case INPUT -> "Missing or reserved: "+plan.missing().getHoverName().getString();
			case STATION, BUSY -> "Waiting for a free station";
			case FULL -> "Storage full";
			case FUEL -> "Needs fuel";
			case CYCLE -> "Recipe loop or depth limit";
			default -> "Check room and book";
		};
		if (order!=null && page!=EDIT) {
			set(Field.JOB,true);
			set(Field.STOCK,order.stock());
			set(Field.LEFT,order.remaining());
			int elapsed=order.step().equals(t.key()) ? order.elapsed() : 0;
			set(Field.PROGRESS,100*elapsed/t.ticks());
			set(Field.SECONDS,Math.ceilDiv(t.ticks()-elapsed,20));
			if (plan.ready() && plan.recipe()==null) status=elapsed>0 ? "Enchanting" : "Queued";
		}
		label(2,Component.literal(status));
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
		var gear=state.policy().gear();
		var saved=gear.at(index);
		var order=job(storage,saved);
		if (button!=confirm) confirm=0;
		if (button==PANEL) return AutomationMenu.open(player,id,AutomationMenu.CRAFT,null);
		if (button==REPAIRS && gear.repair()) return LoadoutMenu.open(player,id);
		if (button==UPGRADES || button==TEMPLATES && gear.slots()>0) page=button;
		else if (page==TEMPLATES && gear.slots()>0 && (button==NEXT || button==PREV || button==ACTIVE)) {
			if (button==ACTIVE) focus(gear,storage);
			else index=Math.floorMod(index+(button==NEXT ? 1 : -1),gear.slots());
			amount=1;
		} else {
			if (!player.getUUID().equals(c.owner()) || !CabinAutomation.ready(server,c)
				|| c.upgrades().enchanting().level()==0) return false;
			if (page==UPGRADES && (button==BUY || button==ANVIL)) {
				if (confirm==0) { confirm=button; sync(); return true; }
				confirm=0;
				storage=GearPlans.purchase(storage,button==ANVIL);
				if (storage==null) return false;
			} else {
				if (!state.unlocked().contains(ROOM) || index>=gear.slots()) return false;
				if (page==TEMPLATES && button==EDIT && order==null) begin(c,saved);
				else if (page==EDIT && order==null) {
					if ((button==BASE_BACK || button==BASE_NEXT) && !bases.isEmpty()) {
						base=Math.floorMod(base+(button==BASE_NEXT ? 1 : -1),bases.size());
						levels.clear();
						options(c);
					} else if ((button==CHOICE_BACK || button==CHOICE_NEXT) && !choices.isEmpty())
						choice=Math.floorMod(choice+(button==CHOICE_NEXT ? 1 : -1),choices.size());
					else if (button==ADD && !choices.isEmpty()) {
						var option=choices.get(choice);
						if (!levels.remove(option.id(),option.level())) levels.put(option.id(),option.level());
					} else if (button==SAVE) {
						var t=draft();
						if (t==null || t.result(c.upgrades().enchanting(),player.registryAccess()).isEmpty()
							|| gear.templates().stream().anyMatch(o -> o.slot()!=index && o.base().equals(t.base()) && o.levels().equals(t.levels()))) {
							player.sendSystemMessage(Component.literal("Choose a valid, distinct equipment template."));
							return false;
						}
						storage=GearPlans.save(storage,gear.replace(index,t));
						page=TEMPLATES;
					} else if (button==DELETE && saved!=null) {
						if (confirm==0) { confirm=button; sync(); return true; }
						confirm=0;
						storage=GearPlans.save(storage,gear.replace(index,null));
						page=TEMPLATES;
					} else return false;
				} else if (page==TEMPLATES && saved!=null) {
					if (button==MORE || button==LESS) amount=Math.clamp(amount+(button==MORE ? 1 : -1),1,64);
					else if (button==CANCEL && order!=null) {
						state=state.jobs(state.jobs().stream().filter(j -> j!=order).toList());
						if (order.stock()) gear=gear.replace(index,saved.targets(DEMAND,saved.min(),saved.max()));
						storage=GearPlans.save(storage.withAutomation(state),gear);
					} else if (button==ORDER && order==null && saved.mode()!=OFF) {
						if (saved.result(c.upgrades().enchanting(),player.registryAccess()).isEmpty()) return false;
						var jobs=new ArrayList<>(state.jobs());
						if (jobs.isEmpty()) state=state.policy(state.policy().checked(server.overworld().getGameTime()));
						jobs.add(saved.order(amount,false));
						storage=storage.withAutomation(state.jobs(jobs));
					} else {
						int mode=saved.mode(),min=saved.min(),max=saved.max();
						if (button==MODE && order==null) mode=(mode+1)%3;
						else if (mode==STOCK && (button==MIN_DOWN || button==MIN_UP))
							min=Math.clamp(min+(button==MIN_UP ? 1 : -1),1,max);
						else if (mode==STOCK && (button==MAX_DOWN || button==MAX_UP))
							max=Math.clamp(max+(button==MAX_UP ? 1 : -1),min,64);
						else return false;
						storage=GearPlans.save(storage,gear.replace(index,saved.targets(mode,min,max)));
					}
				} else return false;
			}
			if (storage!=c.upgrades().storage()) {
				CabinRegistry.get(server).updateUpgradeState(id,c.upgrades().withStorage(storage));
				CabinRegistry.flush(server);
			}
		}
		sync();
		return true;
	}
}
