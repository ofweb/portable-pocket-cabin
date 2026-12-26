package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.Bees;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import net.minecraft.world.level.gamerules.GameRules;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

/** A protected hive uses vanilla hive occupant records. The colony never leaks into the corridor. */
record Apiary(List<Integer> pots,List<Occupant> bees,long cursor,int nectar,int mode) {
	static final Apiary EMPTY=new Apiary(List.of(),List.of(),0,0,0);
	static final Codec<Apiary> CODEC=RecordCodecBuilder.create(i->i.group(
		Codec.intRange(0,14).listOf(0,16).fieldOf("pots").forGetter(Apiary::pots),
		Occupant.CODEC.listOf(0,12).fieldOf("bees").forGetter(Apiary::bees),
		Codec.LONG.fieldOf("clock").forGetter(Apiary::cursor),
		Codec.INT.fieldOf("nectar").forGetter(Apiary::nectar),
		Codec.intRange(0,2).fieldOf("mode").forGetter(Apiary::mode)
	).apply(i,Apiary::new));
	static final List<Item> FLOWERS=List.of(Items.AIR,Items.POPPY,Items.DANDELION,Items.CORNFLOWER,Items.OXEYE_DAISY,
		Items.BLUE_ORCHID,Items.ALLIUM,Items.AZURE_BLUET,Items.RED_TULIP,Items.ORANGE_TULIP,Items.WHITE_TULIP,
		Items.PINK_TULIP,Items.LILY_OF_THE_VALLEY,Items.TORCHFLOWER,Items.CLOSED_EYEBLOSSOM);
	Apiary { pots=List.copyOf(pots); bees=List.copyOf(bees); }
	static int boxes(int tier) { return tier<2?0:1<<(tier-2); }
	static int baskets(int tier) { return tier==0?0:1<<tier; }
	int bonus() {
		int diversity=(int)pots.stream().filter(n->n>0).distinct().count();
		int efficiency=switch(diversity) { case 0->0;case 1->50;case 2->70;case 3->85;default->100; };
		return ((bees.size()+2)/3)*10*efficiency/100;
	}
	int flower(int i) { return i<pots.size()?pots.get(i):0; }
	Apiary plant(int i,int flower,long now) {
		var m=new ArrayList<>(pots);
		while(m.size()<=i)m.add(0);
		m.set(i,flower);
		return new Apiary(m,bees,bonus()==0?now:cursor,nectar,mode);
	}
	Apiary add(List<Occupant> occupants,int tier,long now) {
		if(occupants.isEmpty() || bees.size()+occupants.size()>boxes(tier)*3 ||
			occupants.stream().anyMatch(b->b.entityData().type()!=EntityTypes.BEE)) return null;
		var next=new ArrayList<>(bees);
		next.addAll(occupants);
		return new Apiary(pots,next,now,nectar,mode);
	}
	Apiary admit(ServerLevel level,CabinRecord c,Animal bee) {
		var next=add(List.of(Occupant.of(bee)),c.upgrades().greenhouse().level(),Livestock.clock(level));
		if(next!=null) bee.discard();
		return next;
	}
	Apiary cycle() { return new Apiary(pots,bees,cursor,nectar,(mode+1)%3); }
	static BlockPos pos(CabinRecord c,int index,boolean hive) {
		int tier=c.upgrades().greenhouse().level();
		var space=CabinGreenhouse.space(c,tier);
		int x=index%2==0?space.minimum().getX():space.maximum().getX();
		return PocketDimension.cellCenter(c.cellIndex()).offset(x,3,hive?3+index/2:5+3*(index/2));
	}
	static boolean fixture(CabinRecord c,BlockPos pos) {
		int tier=c.upgrades().greenhouse().level();
		if(tier==0 || pos.getY()!=PocketDimension.CELL_FLOOR_Y+3) return false;
		for(int i=0;i<boxes(tier);i++) if(pos(c,i,true).equals(pos)) return true;
		for(int i=0;i<baskets(tier);i++) if(pos(c,i,false).equals(pos)) return true;
		return false;
	}
	static void display(ServerLevel level,CabinRecord c,Apiary a) {
		int tier=c.upgrades().greenhouse().level();
		CabinCorridors.applyWorldEffect(()->{
			for(int i=0;i<baskets(tier);i++) show(level,pos(c,i,false),a.flower(i));
			for(int i=0;i<boxes(tier);i++) show(level,pos(c,i,true),a.nectar()>=(i+1)*1000?16:15);
		});
	}
	private static void show(ServerLevel level,BlockPos pos,int stage) {
		if(!level.isLoaded(pos)) return;
		var old=level.getBlockState(pos);
		var next=ArboretumBlocks.BASKET.defaultBlockState().setValue(CultureBlock.STAGE,stage);
		if(old!=next && (old.is(Blocks.GLASS) || old.is(ArboretumBlocks.BASKET))) level.setBlockAndUpdate(pos,next);
	}
	static InteractionResult use(ServerPlayer user,CabinRecord c,BlockPos pos) {
		var level=user.level();
		if(!Livestock.allowed(user,c) || user.isSpectator() || CabinGreenhouseGrowth.hasPending(level.getServer(),c.uuid()))
			return InteractionResult.FAIL;
		var farm=c.upgrades().livestock();
		var a=farm.apiary();
		int tier=c.upgrades().greenhouse().level();
		var held=user.getMainHandItem();
		Apiary next=null;
		long now=Livestock.clock(level);
		for(int i=0;i<baskets(tier);i++) if(pos(c,i,false).equals(pos)) {
			int flower=held.isEmpty()?0:FLOWERS.indexOf(held.getItem());
			if(flower>=0 && flower!=a.flower(i) && (held.isEmpty() || ItemStack.isSameItemSameComponents(held,new ItemStack(held.getItem())))) {
				if(flower>0) held.shrink(1);
				if(a.flower(i)>0) user.getInventory().placeItemBackInInventory(new ItemStack(FLOWERS.get(a.flower(i))));
				next=a.plant(i,flower,now);
			} else Livestock.tell(user,"Use a small flower or an empty hand.");
		}
		for(int i=0;i<boxes(tier);i++) if(pos(c,i,true).equals(pos)) {
			if(held.is(Items.BEEHIVE) || held.is(Items.BEE_NEST)) {
				var in=held.getOrDefault(DataComponents.BEES,Bees.EMPTY);
				if(in.bees().isEmpty() && !a.bees.isEmpty() && user.isShiftKeyDown() && held.getCount()==1) {
					int count=Math.min(3,a.bees.size());
					held.set(DataComponents.BEES,new Bees(a.bees.subList(0,count)));
					next=new Apiary(a.pots,a.bees.subList(count,a.bees.size()),now,a.nectar,a.mode);
				} else {
					next=a.add(in.bees(),tier,now);
					if(next!=null) held.set(DataComponents.BEES,Bees.EMPTY);
					else Livestock.tell(user,"Check hive occupants and colony capacity.");
				}
			} else if(LivestockMenu.open(user,c.uuid(),7)) return InteractionResult.SUCCESS_SERVER;
		}
		if(next!=null) {
			CabinRegistry.get(level.getServer()).updateUpgradeState(c.uuid(),c.upgrades().withLivestock(farm.apiary(next)));
			display(level,c,next);
			Livestock.tell(user,next.bees.size()+" bees • "+next.bonus()+"% pollination");
		}
		return InteractionResult.SUCCESS_SERVER;
	}
	record Change(LivestockState farm,CabinStorageState storage) {}
	Change harvest(LivestockState farm,CabinStorageState s,boolean comb) {
		if(nectar<1000) return null;
		if(comb) s=RoomJobs.put(KitchenTools.use(s,Items.SHEARS,1),new ItemStack(Items.HONEYCOMB,3));
		else {
			var bottle=new ItemStack(Items.GLASS_BOTTLE);
			if(CabinAutomation.available(s,bottle)<1) return null;
			s=s.withdraw(bottle,1).state();
			var honey=new ItemStack(Items.HONEY_BOTTLE);
			var filled=LiquidStorage.change(s,LiquidStorage.find(honey),1,true);
			s=filled==null?RoomJobs.put(s,honey):RoomJobs.put(filled,bottle);
		}
		return s==null?null:new Change(farm.apiary(new Apiary(pots,bees,cursor,nectar-1000,mode)),s);
	}
	static boolean pollinates(net.minecraft.world.level.block.state.BlockState state) {
		return state.getBlock() instanceof CropBlock || state.getBlock() instanceof StemBlock || state.getBlock() instanceof SweetBerryBushBlock;
	}
	static Change advance(ServerLevel level,CabinRecord c,LivestockState farm,CabinStorageState s,long now) {
		var a=farm.apiary();
		int tier=c.upgrades().greenhouse().level();
		if(tier==0) return new Change(farm,s);
		display(level,c,a);
		int bonus=a.bonus();
		if(bonus>0 && level.getRandom().nextBoolean()) {
			int index=level.getRandom().nextInt(baskets(tier));
			if(a.flower(index)>0) {
				var p=pos(c,index,false);
				level.sendParticles(ParticleTypes.FALLING_NECTAR,p.getX()+(index%2==0?1.2:-.2),p.getY()+.8,p.getZ()+.5,2,.1,.1,.1,.01);
			}
		}
		if(bonus==0) return new Change(farm,s);
		// In addition to vanilla growth, sample the same proportion of random ticks across planting beds.
		var random=level.getRandom();
		var space=CabinGreenhouse.space(c,tier);
		int width=CabinGreenhouse.WIDTHS[tier],length=CabinGreenhouse.LENGTHS[tier];
		var origin=PocketDimension.cellCenter(c.cellIndex()).offset(space.minimum()).offset(1,2,1);
		double attempts=width*length*20.0*level.getGameRules().get(GameRules.RANDOM_TICK_SPEED)*bonus/409600;
		for(int n=0;n<Math.min(128,(int)(attempts+random.nextDouble()));n++) {
			var pos=origin.offset(random.nextInt(width),0,random.nextInt(length));
			var crop=level.getBlockState(pos);
			if(pollinates(crop) && crop.isRandomlyTicking()) crop.randomTick(level,pos,random);
		}
		for(int n=0;n<24 && a.cursor+MINUTE<=now;n++) {
			int honey=Math.min(boxes(tier)*1000,a.nectar+10*bonus);
			a=new Apiary(a.pots,a.bees,a.cursor+MINUTE,honey,a.mode);
			farm=farm.apiary(a);
			if(a.mode>0 && s.automation().unlocked().contains("FARM_BEEKEEPING")) {
				var done=a.harvest(farm,s,a.mode==2);
				if(done!=null) { farm=done.farm(); s=done.storage(); a=farm.apiary(); }
			}
		}
		return new Change(farm,s);
	}
}
