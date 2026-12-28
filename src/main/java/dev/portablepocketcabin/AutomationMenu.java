package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.BlastingRecipe;

import java.util.*;
import static dev.portablepocketcabin.ProductionPolicy.*;
import static dev.portablepocketcabin.CabinAutomationState.Job;

/** Both entrances use the same server-side selections. The client sends only navigation and button presses. */
final class AutomationMenu extends AbstractContainerMenu {
	static final MenuType<AutomationMenu> TYPE = Registry.register(BuiltInRegistries.MENU,
		PortablePocketCabin.id("automation"),new ExtendedMenuType<>(AutomationMenu::new, UUIDUtil.STREAM_CODEC));
	static final int CRAFT=0, SMELT=1, GARDEN=2, STORAGE=3, BACK=4, NEXT=5, LEARN=6, MODE=7,
		MIN_DOWN=8, MIN_UP=9, MAX_DOWN=10, MAX_UP=11, LESS=12, MORE=13, ORDER=14, CANCEL=15,
		PREFERENCE=16, PREV_INPUT=17, NEXT_INPUT=18, SELECT=19, LOCK=20, UNPACK=21, JOB=22,
		PREV_PAGE=23,NEXT_PAGE=24, GEAR=25, KITCHEN=26, BREW=27, ALCHEMY=28, FARM=29, AQUA=30, STABLE=31, ACTIVATE=32, LARGE=100;
	static final List<String> GARDENS = List.of("harvest","replant","grove");
	static final List<Item> CROPS = List.of(Items.WHEAT,Items.WHEAT_SEEDS,Items.OAK_LOG);
	enum Field { TAB, INDEX, TOTAL, PRODUCT, AMOUNT, COUNT, AVAILABLE, INSTALLED, UNLOCKED, OWNER, COST, CONFIRM,
		MODE, MIN, MAX, BATCH, PREFERENCE, INGREDIENT, SELECTED, LOCK, UNPACK, RESERVE, JOB, REMAINING, PROGRESS,
		SECONDS, BLOCKED, MISSING, STEP, BLAST, READY, JOBS, STOCK_JOB, FUEL, INGREDIENTS, REVEALED, GARDEN_STATUS }
	private final SimpleContainerData data = new SimpleContainerData(Field.values().length*2);
	private final UUID cabinId;
	private final ServerPlayer player;
	private List<ProductionRecipe> recipes = List.of();
	private List<Item> items = List.of();
	private int tab, index, input, amount=1, ticks;
	private boolean confirm;

	static void register() {}
	static boolean open(ServerPlayer player,UUID cabinId,int tab,Item item) {
		var cabin = CabinRegistry.get(player.level().getServer()).find(cabinId).orElse(null);
		if (!valid(player,cabin) || !player.containerMenu.getCarried().isEmpty()) return false;
		return player.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer user) { return cabinId; }
			public Component getDisplayName() { return Component.literal("Automation Control Panel"); }
			public AutomationMenu createMenu(int sync,Inventory inventory,Player user) {
				var menu = new AutomationMenu(sync,inventory,cabinId);
				menu.populate(tab,item);
				menu.sync();
				return menu;
			}
		}).isPresent();
	}

	AutomationMenu(int sync,Inventory inventory,UUID cabinId) {
		super(TYPE,sync);
		this.cabinId = cabinId;
		player = inventory.player instanceof ServerPlayer p ? p : null;
		addDataSlots(data);
	}
	private CabinRecord cabin() { return CabinRegistry.get(player.level().getServer()).find(cabinId).orElse(null); }
	static boolean valid(ServerPlayer player,CabinRecord c) {
		return !player.isSpectator() && player.isAlive() && CabinStorage.mayUse(c,player.getUUID())
			&& c.upgrades().storage().level()>0 && !c.upgrades().operationInProgress() && CabinReconciliation.isOccupant(player,c);
	}
	@Override public boolean stillValid(Player actor) { return player==null || actor==player && valid(player,cabin()); }
	@Override public ItemStack quickMoveStack(Player user,int slot) { return ItemStack.EMPTY; }
	private void set(Field key,int value) {
		int i = key.ordinal()*2;
		data.set(i,value & 65535);
		data.set(i+1,value >>> 16);
	}
	int get(Field key) {
		int i = key.ordinal()*2;
		return (data.get(i)&65535) | data.get(i+1)<<16;
	}
	boolean on(Field key) { return get(key)>0; }
	ItemStack icon(Field key) { return on(key) ? new ItemStack(Item.byId(get(key))) : ItemStack.EMPTY; }

	private void populate(int page,Item focus) {
		tab = page;
		index = input = 0;
		amount = 1;
		confirm = false;
		var storage = cabin().upgrades().storage();
		var state = storage.automation();
		if (tab==STORAGE) {
			var set = new LinkedHashSet<Item>();
			for (var s : storage.stacks()) set.add(s.getItem());
			for (var id : state.policy().locks().keySet()) BuiltInRegistries.ITEM.getOptional(id).ifPresent(set::add);
			for (var id : state.reserves().keySet()) BuiltInRegistries.ITEM.getOptional(id).ifPresent(set::add);
			for (var id : state.policy().products().stream().sorted().toList()) BuiltInRegistries.ITEM.getOptional(id).ifPresent(set::add);
			items = List.copyOf(set);
			index = focus==null ? 0 : Math.max(0,items.indexOf(focus));
		} else if (tab==GARDEN) index = focus==null ? 0 : Math.max(0,CROPS.indexOf(focus));
		else {
			var room = tab==CRAFT ? "craft" : "smelt";
			recipes = player.level().getServer().getRecipeManager().getRecipes().stream()
				.map(ProductionRecipe::of).filter(Objects::nonNull).filter(r -> r.room().equals(room))
				.filter(r -> r.rule(state.policy())!=null || r.made(player))
				.sorted(Comparator.comparing((ProductionRecipe r) -> r.rule(state.policy())==null)
					.thenComparing(r -> r.key().toString())).toList();
			for (int i=0; i<recipes.size(); i++) if (focus!=null && recipes.get(i).result().is(focus)) { index=i; break; }
		}
	}
	private int size() { return tab==STORAGE ? items.size() : tab==GARDEN ? GARDENS.size() : recipes.size(); }
	private String room() { return switch(tab) {
		case CRAFT -> "craft";
		case SMELT -> "smelt";
		case GARDEN -> GARDENS.get(index);
		default -> "storage";
	}; }
	private ProductionRecipe selected() { return tab<=SMELT && !recipes.isEmpty() ? recipes.get(index) : null; }
	private ItemStack sample() {
		if (size()==0) return ItemStack.EMPTY;
		return switch (tab) {
			case STORAGE -> new ItemStack(items.get(index));
			case GARDEN -> new ItemStack(CROPS.get(index));
			default -> selected().result();
		};
	}
	private List<Item> ingredients() {
		return selected()==null ? List.of() : selected().inputs().stream().flatMap(i -> i.items().map(h -> h.value())).distinct().toList();
	}
	private Job current(CabinAutomationState state) {
		Job first=null;
		for (var job : state.jobs()) if (job.room().equals(room())) {
			if (!job.stock() || selected()!=null && selected().key().equals(job.recipe())) return job;
			if (first==null) first=job;
		}
		return first;
	}
	private void sync() {
		var c = cabin();
		if (!valid(player,c)) return;
		var storage = c.upgrades().storage();
		var state = storage.automation();
		var policy = state.policy();
		var server = player.level().getServer();
		for (var field : Field.values()) set(field,0);
		set(Field.TAB,tab);
		set(Field.INDEX,index);
		set(Field.TOTAL,size());
		set(Field.OWNER,player.getUUID().equals(c.owner()) ? 1 : 0);
		set(Field.READY,CabinAutomation.ready(server,c) ? 1 : 0);
		set(Field.INSTALLED,RoomJobs.installed(c,room()) ? 1 : 0);
		set(Field.UNLOCKED,state.unlocked().contains(room()) ? 1 : 0);
		set(Field.REVEALED,CabinBookItem.automationRevealed(state,room()) ? 1 : 0);
		set(Field.UNPACK,policy.unpack() ? 1 : 0);
		set(Field.AMOUNT,amount);
		set(Field.CONFIRM,confirm ? 1 : 0);
		set(Field.JOBS,state.jobs().size());
		set(Field.FUEL,state.burnTicks());
		var sample = sample();
		if (!sample.isEmpty()) {
			set(Field.PRODUCT,Item.getId(sample.getItem()));
			set(Field.BATCH,sample.getCount());
			set(Field.COUNT,ProductionQueue.count(storage,sample));
			set(Field.AVAILABLE,CabinAutomation.available(storage,sample));
			set(Field.LOCK,policy.locks().getOrDefault(id(sample),0));
			set(Field.RESERVE,state.reserves().getOrDefault(id(sample),0));
		}
		var recipe = selected();
		if (recipe!=null) {
			var rule = recipe.rule(policy);
			set(Field.BLAST,recipe.recipe() instanceof BlastingRecipe ? 1 : 0);
			if (rule==null) set(Field.COST,recipe.price());
			else {
				set(Field.MODE,rule.mode());
				set(Field.MIN,rule.min());
				set(Field.MAX,rule.max());
				set(Field.PREFERENCE,rule.preference());
			}
			var choices = ingredients();
			set(Field.INGREDIENTS,choices.size());
			if (!choices.isEmpty()) {
				var ingredient = choices.get(input);
				set(Field.INGREDIENT,Item.getId(ingredient));
				set(Field.SELECTED,rule!=null && rule.ingredients().contains(BuiltInRegistries.ITEM.getKey(ingredient)) ? 1 : 0);
			}
		}
		var job = current(state);
		if (job==null) return;
		set(Field.JOB,1);
		set(Field.STOCK_JOB,job.stock() ? 1 : 0);
		set(Field.REMAINING,job.remaining());
		var step = job;
		if (ProductionQueue.production(job.room())) {
			var level = server.getLevel(PocketDimension.LEVEL_KEY);
			var plan = ProductionQueue.preview(level,c,storage,job);
			set(Field.BLOCKED,plan.status().ordinal());
			if (!plan.missing().isEmpty()) set(Field.MISSING,Item.getId(plan.missing().getItem()));
			var active = plan.recipe()!=null ? plan.recipe() : ProductionRecipe.lookup(server,job.step());
			if (active!=null) {
				step = active.job(1);
				set(Field.STEP,Item.getId(active.result().getItem()));
			}
		} else if (RoomJobs.garden(job.room()) && job.elapsed()>=RoomJobs.duration(server,job)) {
			set(Field.BLOCKED,ProductionQueue.Status.PLANT.ordinal());
			set(Field.GARDEN_STATUS,GardenJobs.scan(server,c,job.room(),false).ordinal());
		}
		int duration = RoomJobs.duration(server,step);
		int elapsed = job.step().equals(step.recipe()) ? Math.min(duration,job.elapsed()) : 0;
		set(Field.PROGRESS,100*elapsed/duration);
		set(Field.SECONDS,Math.ceilDiv(duration-elapsed,20));
	}
	@Override public void broadcastChanges() {
		if (player!=null && ++ticks%10==0) sync();
		super.broadcastChanges();
	}

	@Override public boolean clickMenuButton(Player actor,int button) {
		if (player==null || !stillValid(actor)) return false;
		var c = cabin();
		var server = player.level().getServer();
		var storage = c.upgrades().storage();
		var state = storage.automation();
		var policy = state.policy();
		if (button==STABLE) return StableMenu.open(player,cabinId,false);
		if (button==AQUA) return AquacultureMenu.open(player,cabinId,0);
		if (button==FARM) return LivestockMenu.open(player,cabinId,0);
		if (button==ALCHEMY) return AlchemyMenu.open(player,cabinId,0);
		if (button==BREW) return BrewingMenu.open(player,cabinId,0,true);
		if (button==KITCHEN) return KitchenMenu.open(player,cabinId,false);
		if (button==GEAR) return GearMenu.open(player,cabinId,false);
		int delta = button>=LARGE ? 16 : 1;
		if (button>=LARGE) button -= LARGE;
		if (button!=LEARN) confirm=false;
		if (button>=CRAFT && button<=STORAGE) populate(button,null);
		else if ((button==BACK || button==NEXT || button==PREV_PAGE || button==NEXT_PAGE) && size()>0) {
			int step = button==BACK ? -1 : button==NEXT ? 1 : button==PREV_PAGE ? -10 : 10;
			index = Math.floorMod(index+step,size());
			input = 0;
		} else if ((button==PREV_INPUT || button==NEXT_INPUT) && !ingredients().isEmpty())
			input = Math.floorMod(input+(button==NEXT_INPUT ? 1 : -1),ingredients().size());
		else if (button==MORE || button==LESS) amount = Math.clamp(amount+(button==MORE ? delta : -delta),1,64);
		else if (button==JOB && current(state)!=null) {
			var job = current(state);
			for (int i=0;i<recipes.size();i++) if (recipes.get(i).key().equals(job.recipe())) { index=i; input=0; break; }
		} else {
			if (!player.getUUID().equals(c.owner()) || !CabinAutomation.ready(server,c)) return false;
			var sample = sample();
			var recipe = selected();
			var rule = recipe==null ? null : recipe.rule(policy);
			if (recipe!=null) {
				var latest = ProductionRecipe.lookup(server,recipe.key());
				if (latest==null || latest.recipe()!=recipe.recipe()) return false;
			}
			if (tab==STORAGE) {
				if (button==UNPACK) policy = policy.toggleUnpacking();
				else if (sample.isEmpty()) return false;
				else if (button==LOCK) policy = policy.lock(id(sample),(policy.locks().getOrDefault(id(sample),0)+1)%3);
				else if (button==MIN_DOWN || button==MIN_UP) {
					var reserves = new HashMap<>(state.reserves());
					int reserve = Math.clamp(reserves.getOrDefault(id(sample),0)+(button==MIN_UP ? delta : -delta),0,1000000);
					if (reserve==0) reserves.remove(id(sample)); else reserves.put(id(sample),reserve);
					state = state.reserves(reserves);
				} else return false;
			} else if (button==CANCEL && current(state)!=null) {
				state = CabinAutomation.cancel(state,current(state));
				policy = state.policy();
			} else if (button==ACTIVATE) {
				state = CabinBookItem.activate(c,player.getUUID(),room());
				if (state==null) return false;
			} else if (!state.unlocked().contains(room()) || !RoomJobs.installed(c,room())) return false;
			else if (button==ORDER && (tab==GARDEN || recipe!=null && recipe.enabled(policy))) {
				var jobs = new ArrayList<>(state.jobs());
				if (jobs.stream().anyMatch(j -> j.room().equals(room()) && !j.stock())) return false;
				if (jobs.isEmpty()) policy=policy.checked(server.overworld().getGameTime());
				jobs.addFirst(tab==GARDEN ? new Job(room(),Identifier.withDefaultNamespace(room()),
					Identifier.withDefaultNamespace("air"),1,amount,0) : recipe.job(amount));
				state = state.jobs(jobs);
			} else if (button==LEARN && recipe!=null && rule==null) {
				if (!confirm) { confirm=true; sync(); return true; }
				confirm=false;
				var paid = recipe.learn(player,storage);
				if (paid==null) { sync(); return false; }
				storage=paid;
				state=paid.automation();
				policy=state.policy();
			} else if (rule!=null) {
				int min=rule.min(),max=rule.max();
				switch(button) {
					case MODE -> rule=rule.targets((rule.mode()+1)%3,min,max);
					case MIN_DOWN, MIN_UP -> rule=rule.targets(rule.mode(),Math.clamp(min+(button==MIN_UP ? delta : -delta),1,max),max);
					case MAX_DOWN, MAX_UP -> rule=rule.targets(rule.mode(),min,Math.clamp(max+(button==MAX_UP ? delta : -delta),min,1000000));
					case PREFERENCE -> rule=rule.preferences((rule.preference()+1)%3,rule.ingredients());
					case SELECT -> {
						if (ingredients().isEmpty()) return false;
						var id = BuiltInRegistries.ITEM.getKey(ingredients().get(input));
						var allowed = new ArrayList<>(rule.ingredients());
						if (!allowed.remove(id)) allowed.add(id);
						rule=rule.preferences(allowed.isEmpty() ? 0 : Math.max(1,rule.preference()),allowed);
					}
					default -> { return false; }
				}
				policy=policy.recipe(recipe.key(),rule);
			} else return false;
			var next=storage.withAutomation(state.policy(policy));
			CabinRegistry.get(server).updateUpgradeState(cabinId,c.upgrades().withStorage(next));
			CabinRegistry.flush(server);
			if (button==CANCEL) FurnaceProduction.detachCancelled(player.level(),c,next.automation());
		}
		sync();
		return true;
	}
}
