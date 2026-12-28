package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

final class LivestockMenu extends ChestMenu {
	static final MenuType<ChestMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("livestock"),
		new ExtendedMenuType<>((id,inventory,cabin)->new LivestockMenu(id,inventory,cabin,0),UUIDUtil.STREAM_CODEC));
	static void register() {}
	static boolean open(ServerPlayer user,UUID cabin,int selection) {
		var c=CabinRegistry.get(user.level().getServer()).find(cabin).orElse(null);
		if(!Livestock.allowed(user,c) || !user.containerMenu.getCarried().isEmpty()) return false;
		return user.openMenu(new ExtendedMenuProvider<UUID>() {
			public UUID getScreenOpeningData(ServerPlayer player) { return cabin; }
			public Component getDisplayName() { return Component.literal("Livestock and bees"); }
			public ChestMenu createMenu(int id,Inventory inventory,Player player) { return new LivestockMenu(id,inventory,cabin,selection); }
		}).isPresent();
	}
	private final ServerPlayer player;
	private final UUID cabin;
	private int tab,confirm=-1,ticks;
	private final List<UUID> visible=new ArrayList<>();
	private LivestockMenu(int id,Inventory inventory,UUID cabin,int selection) {
		super(TYPE,id,inventory,new SimpleContainer(54),6);
		this.cabin=cabin;
		player=inventory.player instanceof ServerPlayer server?server:null;
		tab=selection;
		if(player!=null) refresh();
	}
	private CabinRecord record() { return CabinRegistry.get(player.level().getServer()).find(cabin).orElse(null); }
	@Override public boolean stillValid(Player user) { return player==null || player==user && Livestock.allowed(player,record()); }
	@Override public ItemStack quickMoveStack(Player user,int slot) { return ItemStack.EMPTY; }
	@Override public void broadcastChanges() {
		if(player!=null && ++ticks%20==0 && stillValid(player)) refresh();
		super.broadcastChanges();
	}
	private void icon(int slot,Item item,String label,String... details) {
		var stack=new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME,Component.literal(confirm==slot?"Confirm "+label:label));
		stack.set(DataComponents.LORE,new ItemLore(Arrays.stream(details).map(s->(Component)Component.literal(s)).toList()));
		if(slot==tab || slot==confirm || slot>=18 && slot<=21 && label.endsWith("• on")) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
		getContainer().setItem(slot,stack);
	}
	private void refresh() {
		var c=record();
		var farm=c.upgrades().livestock();
		var s=c.upgrades().storage();
		var books=s.automation().unlocked();
		long now=Livestock.clock(player.level());
		getContainer().clearContent();
		for(var k:Kind.values()) {
			var p=farm.pen(k);
			icon(k.ordinal(),k.icon,k.title,books.contains(k.book())?p.tier()==0?"Ready to build":"Tier "+p.tier():"Needs "+k.title+" Book");
		}
		icon(7,Items.BEEHIVE,"Greenhouse bees","Hanging flowers and honey");
		icon(8,Items.HAY_BLOCK,"Silage silo",farm.silo()<0?"Build the shared silo":farm.silo()==0?"Ready to fill":farm.silo()<=now?"Ready to collect":"Fermenting");
		visible.clear();
		if(tab==8) {
			icon(20,Items.WHEAT,"Compact 64 points of feed","Hay bale 18, wheat / carrot / beetroot 2","Vegetable scraps / short grass 1","Uses unprotected materials in that order");
			icon(22,Items.CLOCK,"Ferment for 40 minutes","Includes time packed on a running server");
			icon(24,LivestockFeed.SILAGE,"32 silage","For cattle, goats, sheep and pig mash");
			icon(40,farm.silo()<0?Items.BRICKS:farm.silo()==0?Items.HAY_BLOCK:farm.silo()<=now?LivestockFeed.SILAGE:Items.CLOCK,
				farm.silo()<0?"Build silo":farm.silo()==0?"Seal a batch":farm.silo()<=now?"Collect silage":Math.ceilDiv(farm.silo()-now,MINUTE)+" minutes left",
				farm.silo()<0?"32 bricks, 4 iron ingots":"Uses central storage");
			return;
		}
		if(tab==7) {
			int tier=c.upgrades().greenhouse().level();
			var a=farm.apiary();
			icon(19,Items.FLOWER_POT,Apiary.baskets(tier)+" hanging baskets","Use small flowers on wall baskets","Four species for full efficiency");
			icon(21,Items.BEE_NEST,a.bees().size()+" / "+Apiary.boxes(tier)*3+" bees","Hives start at greenhouse tier 2","Bring bees on leads or use an occupied hive","Sneak with one empty hive to retrieve them");
			icon(23,Items.WHEAT,"Pollination +"+a.bonus()+"%","Ordinary greenhouse crops only");
			icon(25,Items.HONEY_BLOCK,a.nectar()/1000+" harvests ready","Next harvest "+a.nectar()%1000/10+"%");
			icon(38,Items.HONEY_BOTTLE,"Bottle honey","Needs a glass bottle");
			icon(40,Items.BEEHIVE,"Automatic harvest "+List.of("off","honey","comb").get(a.mode()),
				books.contains("FARM_BEEKEEPING")?"Click to change":"Needs Beekeeping Automation Book");
			icon(42,Items.HONEYCOMB,"Collect honeycomb","Uses shears");
			return;
		}
		var k=Kind.values()[tab];
		var p=farm.pen(k);
		boolean installed=p.tier()>0;
		int t=p.tier()+1;
		icon(9,Items.OAK_DOOR,k.title+" • "+(installed?"Tier "+p.tier():"Not built"),
			installed?"Enter from the west wing":"Requires a 5x5 cabin and central storage","Costs come from central storage");
		if(t<=5) icon(10,books.contains(k.book())?Items.BRICKS:Items.BARRIER,books.contains(k.book())?(installed?"Expand to ":"Build ")+(2*t+3)+"x"+(2*t+3):"Install the species book",
			8*t+" oak planks and "+2*t+" iron ingots","Owner only • confirm twice");
		if(!installed) return;
		icon(11,Items.WHEAT,p.residents().size()+" / "+p.cap()+" animals","Comfortable up to "+p.comfortable(),"Bring leashed animals through the cabin door");
		icon(12,Items.APPLE,p.average()+"% happy","Space and habitat "+p.comfort()+" / 55","Pet or hand-feed for affection","Both parents need 70% happiness");
		if(p.improvements()<2) icon(13,Items.OAK_FENCE,p.improvements()==0?k.first:k.second,"8 spruce planks and 2 hay bales","Permanent habitat improvement");
		else icon(13,Items.HAY_BLOCK,"Habitat complete",k.first,k.second);
		icon(14,Items.GOLDEN_CARROT,"Breed up to "+p.target(),"Left click to raise, right click to lower","Only happy pairs can reproduce");
		icon(15,LivestockFeed.foods(k).getFirst(),"Feed hungry animals","Best available food from storage first","One serving per animal for 20 minutes");
		icon(16,Items.APPLE,"Breed one pair","Two fed, happy adults with space");
		if(k.collects()) icon(17,k.milk()?Items.MILK_BUCKET:k.eggs()?Items.EGG:Items.SHEARS,"Collect products","Milk tank or bucket, shears for sheep","Full storage keeps products ready");
		var preview=new Livestock.Work(player.level(),k,p,s);
		for(var action:Action.values()) {
			if(action==Action.COLLECTION && !k.collects()) continue;
			String name=action.name().toLowerCase(Locale.ROOT);
			icon(18+action.ordinal(),books.contains(action.book())?action.icon:Items.BARRIER,
				name+" • "+(p.enabled(action)?"on":"off"),books.contains(action.book())?"Owner can toggle":"Needs "+name+" book",
				action==Action.SURPLUS?"Consumes cleaver uses. Requires a kitchen.":"Automatic work uses storage",
				preview.status(action,now,CabinKitchen.installed(c)));
		}
		icon(22,Items.SHIELD,"Keep "+p.keep()+" adults","Click to raise, right click to lower","Only adults above this limit are surplus");
		icon(26,Items.NAME_TAG,"Animal records","Click an animal to toggle protection","Named animals are always protected");
		visible.addAll(p.residents().keySet().stream().sorted().toList());
		for(int i=0;i<visible.size();i++) {
			var id=visible.get(i);
			var animal=player.level().getEntity(id);
			var care=p.residents().get(id);
			String name=animal==null?"Unavailable":animal.getName().getString();
			icon(27+i,care.protectedAnimal() || animal!=null && animal.hasCustomName()?Items.NAME_TAG:care.fedUntil()<=now?Items.BOWL:k.icon,
				name+" • "+care.mood()+"%",care.fedUntil()<=now?"Hungry":"Nutrition "+care.quality()+" / 30",
				"Affection "+care.affection()+" / 15",care.age()<0?"Young":care.happy(now)?"Ready to breed":"Not ready to breed",
				care.product()>=500?"Ready to collect":care.rate()+"% potential productivity");
		}
	}
	private void warn(String reason) { Livestock.tell(player,reason); }
	@Override public void clicked(int slot,int button,ContainerInput input,Player user) {
		if(player==null || input!=ContainerInput.PICKUP || button<0 || button>1 || slot<0 || slot>=54 ||
			!stillValid(user) || getSlot(slot).getItem().isEmpty() || !getCarried().isEmpty()) return;
		boolean confirmed=confirm==slot;
		confirm=-1;
		if(slot<9) tab=slot;
		else {
			var c=record();
			boolean owner=c.owner().equals(player.getUUID());
			if(!owner && !(tab<7 && slot>=15 && slot<=17 || tab==7 && (slot==38 || slot==42))) {
				warn("Only the owner can change these settings."); return;
			}
			if(!confirmed && (tab<7 && (slot==10 || slot==13 || slot==21) || tab==8 && slot==40 && c.upgrades().livestock().silo()<=0))
				confirm=slot;
			else act(c,slot,button);
		}
		refresh();
	}
	private void act(CabinRecord c,int slot,int button) {
		var level=player.level();
		var registry=CabinRegistry.get(level.getServer());
		long now=Livestock.clock(level);
		var farm=c.upgrades().livestock();
		var s=c.upgrades().storage();
		var books=s.automation().unlocked();
		if(tab==8) {
			if(slot!=40) return;
			if(farm.silo()<0) {
				s=pay(s,Items.BRICK,32,Items.IRON_INGOT,4);
				farm=farm.silo(0);
			} else if(farm.silo()==0) {
				s=LivestockFeed.compact(s);
				farm=farm.silo(now+40L*MINUTE);
			} else if(farm.silo()<=now) {
				s=RoomJobs.put(s,new ItemStack(LivestockFeed.SILAGE,32));
				farm=farm.silo(0);
			}
		} else if(tab==7) {
			if(slot==40 && books.contains("FARM_BEEKEEPING")) farm=farm.apiary(farm.apiary().cycle());
			else if(slot==38 || slot==42) {
				var result=farm.apiary().harvest(farm,s,slot==42);
				if(result==null) { warn("Check nectar, tools and storage space."); return; }
				farm=result.farm(); s=result.storage();
			}
		} else {
			var k=Kind.values()[tab];
			var p=farm.pen(k);
			if(!books.contains(k.book()) || p.tier()==0 && slot!=10) return;
			if(!p.residents().isEmpty() && p.cursor()+MINUTE<=now) { warn("Wait for animal care to catch up."); return; }
			if(slot==10 && p.tier()<5 || slot==13 && p.improvements()<2) {
				if(c.progression().generalSize()<5) { warn("Expand the cabin to 5x5."); return; }
				int tier=p.tier()+1;
				s=slot==10?pay(s,Items.OAK_PLANKS,8*tier,Items.IRON_INGOT,2*tier):pay(s,Items.SPRUCE_PLANKS,8,Items.HAY_BLOCK,2);
				if(s==null) { warn("Check building materials and reserves."); return; }
				var installed=CabinCorridors.installForRoom(level,c.uuid(),c.owner(),CabinCorridor.WEST);
				if(!installed.success()) { warn("West corridor unavailable."); return; }
				p=slot==10?p.upgrade(now):p.improve();
				c=registry.find(cabin).orElseThrow();
				LivestockRoom.build(level,c,k,p);
			} else if(slot>=18 && slot<=21) {
				var action=Action.values()[slot-18];
				if(!books.contains(action.book())) { warn("Install the corresponding book first."); return; }
				if(action==Action.SURPLUS && !CabinKitchen.installed(c) && !p.enabled(action)) { warn("Install a kitchen first."); return; }
				p=p.toggle(action);
			} else if(slot==14) p=p.limit(p.target()+(button==0?1:-1));
			else if(slot==22) p=p.keep(p.keep()+(button==0?1:-1));
			else if(slot>=27 && slot-27<visible.size()) {
				var id=visible.get(slot-27);
				var care=p.residents().get(id);
				if(care==null) return;
				p=p.update(id,care.protect());
			} else if(slot>=15 && slot<=17) {
				var work=new Livestock.Work(level,k,p,s);
				if(slot==16) work.breed(now);
				else for(var entry:p.residents().entrySet()) {
					var care=entry.getValue();
					var animal=work.animal(entry.getKey());
					if(animal==null) continue;
					if(slot==15) care=work.feed(care,now);
					if(slot==17 && care.product()>=500 && work.collect(animal)) care=care.collect();
					work.pen=work.pen.update(entry.getKey(),care);
				}
				if(work.pen.equals(p)) warn("Check animals, supplies and storage space.");
				p=work.pen; s=work.storage;
			} else return;
			farm=farm.pen(k,p);
		}
		if(s==null) { warn("Check available ingredients, reserves and free space."); return; }
		registry.updateUpgradeState(cabin,c.upgrades().withLivestock(farm).withStorage(s));
	}
	private static CabinStorageState pay(CabinStorageState s,Item a,int m,Item b,int n) {
		return AlchemicalGarden.pay(s,List.of(new AlchemicalGarden.Cost(a,m),new AlchemicalGarden.Cost(b,n)));
	}
}
