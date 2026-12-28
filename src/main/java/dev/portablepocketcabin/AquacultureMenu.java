package dev.portablepocketcabin;

import net.fabricmc.fabric.api.menu.v1.*;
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
import static dev.portablepocketcabin.AquacultureState.*;

final class AquacultureMenu extends ChestMenu {
	static final MenuType<ChestMenu> TYPE=Registry.register(BuiltInRegistries.MENU,PortablePocketCabin.id("aquaculture"),
		new ExtendedMenuType<>((id,inventory,cabin)->new AquacultureMenu(id,inventory,cabin,0),UUIDUtil.STREAM_CODEC));
	static void register(){}
	static boolean open(ServerPlayer user,UUID cabin,int index){
		var c=CabinRegistry.get(user.level().getServer()).find(cabin).orElse(null);
		if(!Livestock.allowed(user,c) || !user.containerMenu.getCarried().isEmpty() || index<0 || index>=4)return false;
		return user.openMenu(new ExtendedMenuProvider<UUID>(){
			public UUID getScreenOpeningData(ServerPlayer player){return cabin;}
			public Component getDisplayName(){return Component.literal("Aquaculture • Pool controls");}
			public ChestMenu createMenu(int id,Inventory inventory,Player player){return new AquacultureMenu(id,inventory,cabin,index);}
		}).isPresent();
	}
	private final ServerPlayer player;
	private final UUID cabin;
	private static final String[] NAMES={"Northwest","Northeast","Southwest","Southeast"};
	private int pool,confirm=-1,ticks;
	private Pool shown;
	private AquacultureMenu(int id,Inventory inventory,UUID cabin,int index){
		super(TYPE,id,inventory,new SimpleContainer(54),6);
		this.cabin=cabin;
		player=inventory.player instanceof ServerPlayer server?server:null;
		pool=index;
		if(player!=null)refresh();
	}
	private CabinRecord record(){return CabinRegistry.get(player.level().getServer()).find(cabin).orElse(null);}
	@Override public boolean stillValid(Player user){return player==null || player==user && Livestock.allowed(player,record());}
	@Override public ItemStack quickMoveStack(Player user,int slot){return ItemStack.EMPTY;}
	@Override public void broadcastChanges(){
		if(player!=null && ++ticks%20==0 && stillValid(player))refresh();
		super.broadcastChanges();
	}
	private void icon(int slot,Item item,String label,String... details){
		var stack=new ItemStack(item);
		stack.set(DataComponents.CUSTOM_NAME,Component.literal(confirm==slot?"Confirm "+label:label));
		stack.set(DataComponents.LORE,new ItemLore(Arrays.stream(details).map(s->(Component)Component.literal(s)).toList()));
		if(slot==pool || slot==confirm || label.endsWith(" • on"))stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE,true);
		getContainer().setItem(slot,stack);
	}
	private static String name(Item item){return new ItemStack(item).getHoverName().getString();}
	private void refresh(){
		var c=record();
		var hall=c.upgrades().livestock().aquaculture();
		var books=c.upgrades().storage().automation().unlocked();
		getContainer().clearContent();
		if(!hall.installed()){
			icon(22,books.contains("AQUACULTURE")?Items.PRISMARINE:Items.BARRIER,"Build aquaculture hall",
				"Install the Aquaculture Book and expand to 5×5.","64 oak planks, 64 glass, 16 prismarine","Owner only • click twice to buy from storage");
			return;
		}
		for(int i=0;i<4;i++){
			var p=hall.pools().get(i);
			icon(i,p.count()>0?p.stock().item:p.bed()!=Bed.NONE?p.bed().item:Items.WATER_BUCKET,NAMES[i]+" pool",
				p.count()+" / 10 animals",p.bed()==Bed.NONE?"No bed":name(p.bed().item));
		}
		var p=hall.pools().get(pool);
		if(shown!=null && (shown.stock()!=p.stock() || shown.bed()!=p.bed()))confirm=-1;
		shown=p;
		icon(5,Items.COMPASS,"West wing • aquaculture door","Inputs and products use central storage.","Owner changes stocks, beds and automation.");
		icon(6,Items.HEART_OF_THE_SEA,p.mood()+"% happy", "Breeding needs 70% happiness.","Keep six or fewer for full space.","Grow a bed and use better feed.");
		icon(7,Items.WATER_BUCKET,"Water quality "+p.clean()+"%","Bed growth stops below 25%.","Beds slow fouling. Animals never starve to death.");
		icon(8,Items.CLOCK,"One step per game minute",Math.max(0,(Livestock.clock(player.level())-hall.cursor())/MINUTE)+" minutes pending");
		if(p.count()==0){
			for(var type:Stock.values())if(type!=Stock.NONE)
				icon(8+type.ordinal(),type.item,"Stock "+name(type.item),"Uses two plain catches from storage.",type.minutes+" happy minutes per offspring");
		}else{
			icon(9,p.stock().item,p.count()+" "+name(p.stock().item),"One school per pool • limit 10");
			icon(10,Aquaculture.FEED,"Feed school • "+p.meal()+" min left","One serving per four animals for 20 minutes.","Uses fish feed first, then dried kelp.");
			icon(11,Items.TURTLE_EGG,"Breed • "+p.spawn()+" / "+p.stock().minutes+" min","Click to breed one happy pair.");
			icon(12,Items.FISHING_ROD,"Harvest one","Always leaves a breeding pair.");
			icon(13,Items.SHIELD,"Keep "+p.keep()+" before auto harvest","Left raises, right lowers.");
			icon(17,Items.BUCKET,"Return school","Returns all catches to storage. Resets breeding.");
		}
		if(p.bed()==Bed.NONE){
			for(var bed:Bed.values())if(bed!=Bed.NONE)
				icon(17+bed.ordinal(),bed.item,"Plant "+name(bed.item),"Uses one from storage.",bed.minutes+" minutes per harvest");
		}else{
			icon(18,p.bed().item,name(p.bed().item)+" • "+p.growth()+" / "+p.bed().minutes+" min");
			icon(19,Items.SHEARS,"Gather "+(p.bed().shellfish()?2:3),p.ripe()?"Ready to gather":"Still growing");
			icon(26,Items.IRON_SHOVEL,"Remove bed","Returns the starter. Loses pending growth.");
		}
		icon(31,Items.CHARCOAL,"Refresh filter","Costs one charcoal to restore water quality.");
		for(var mode:Mode.values()){
			String title=switch(mode){case FEED->"Feeding";case BREED->"Breeding";case HARVEST->"Surplus";case FILTER->"Collection";case GATHER->"Harvest";};
			icon(36+mode.ordinal(),books.contains(mode.book)?Items.REDSTONE_TORCH:Items.BARRIER,
				mode.label+(p.active(mode)?" • on":" • off"),"Requires "+title+" Automation Book",
				mode==Mode.FILTER?"Uses one charcoal at 40% or below.":"Click to toggle automatic work.");
		}
	}
	@Override public void clicked(int slot,int button,ContainerInput input,Player user){
		if(player==null || input!=ContainerInput.PICKUP || button<0 || button>1 || slot<0 || slot>=54 ||
			!stillValid(user) || getSlot(slot).getItem().isEmpty() || !getCarried().isEmpty())return;
		boolean confirmed=confirm==slot;
		confirm=-1;
		var c=record();
		var farm=c.upgrades().livestock();
		var hall=farm.aquaculture();
		boolean owner=c.owner().equals(player.getUUID());
		if(!hall.installed()){
			if(slot==22 && owner){
				if(confirmed)AquacultureRoom.install(player,c);
				else confirm=slot;
			}else Livestock.tell(player,"Only the owner can build the hall.");
		}else if(slot<4)pool=slot;
		else if(shown!=null && shown.equals(hall.pools().get(pool))){
			if(hall.cursor()+MINUTE<=Livestock.clock(player.level()))Livestock.tell(player,"Wait for the pool to catch up.");
			else if(!owner && !(shown.count()>0 && slot>=10 && slot<=12 || shown.bed()!=Bed.NONE && slot==19 || slot==31))
				Livestock.tell(player,"Only the owner can change pool settings.");
			else if(!confirmed && (slot==17 && shown.count()>0 || slot==26))confirm=slot;
			else {
				var work=new Work(shown,c.upgrades().storage());
				if(act(work,slot,button)){
					var next=hall.replace(pool,work.result());
					CabinRegistry.get(player.level().getServer()).updateUpgradeState(cabin,c.upgrades()
						.withStorage(work.storage).withLivestock(farm.aquaculture(next)));
					Aquaculture.display(player.level(),c,next);
				}else Livestock.tell(player,"Check readiness, automation books, available supplies and storage space.");
			}
		}
		refresh();
	}
	private boolean act(Work w,int slot,int button){
		if(slot>=9 && slot<=17 && w.count==0)return w.school(Stock.values()[slot-8]);
		if(slot>=18 && slot<18+Bed.values().length-1 && w.bed==Bed.NONE)return w.seed(Bed.values()[slot-17]);
		if(slot>=36 && slot<36+Mode.values().length){
			var mode=Mode.values()[slot-36];
			if(!w.storage.automation().unlocked().contains(mode.book))return false;
			w.modes^=1<<mode.ordinal(); return true;
		}
		return switch(slot){
			case 10->w.feed();
			case 11->w.breed();
			case 12->w.harvest();
			case 13->{w.keep=Math.clamp(w.keep+(button==0?1:-1),2,Pool.CAP);yield true;}
			case 17->w.withdrawSchool();
			case 19->w.gather();
			case 26->w.uproot();
			case 31->w.filter();
			default->false;
		};
	}
}
