package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

/** The greenhouse snapshot owns both the culture and the paid yield. Wall models never drop items. */
record AlchemicalGarden(int tier,List<Plot> plots,Map<String,Target> targets) {
	static final String BOOK="alchemy_garden", AUTO="alchemy_harvest";
	static final AlchemicalGarden EMPTY=new AlchemicalGarden(0,List.of(),Map.of());
	static int capacity(int tier) { return switch(tier) { case 1->2; case 2->4; case 3->6; case 4->9; case 5->12; default->0; }; }
	record Cost(Item item,int count) {
		ItemStack stack() { return new ItemStack(item,count); }
	}
	enum Culture {
		LUMINOUS("Luminous fungi",1,30,Items.GLOWSTONE_DUST,4,8,
			List.of(new Cost(Items.GLOWSTONE_DUST,16),new Cost(Items.SHROOMLIGHT,4),new Cost(Items.WARPED_FUNGUS,4),new Cost(Items.BONE_MEAL,8)),
			List.of(new Cost(Items.NETHER_WART,2),new Cost(Items.BONE_MEAL,2))),
		BLAZE("Blaze crystal",2,20,Items.BLAZE_POWDER,2,2,
			List.of(new Cost(Items.BLAZE_ROD,8),new Cost(Items.MAGMA_BLOCK,4),new Cost(Items.AMETHYST_SHARD,16),new Cost(Items.BLACKSTONE,16)),
			List.of(new Cost(Items.LAVA_BUCKET,1),new Cost(Items.NETHER_WART,2))),
		MAGMA("Magma culture",3,30,Items.MAGMA_CREAM,3,5,
			List.of(new Cost(Items.MAGMA_CREAM,8),new Cost(Items.SLIME_BALL,4),new Cost(Items.MAGMA_BLOCK,4),new Cost(Items.CAULDRON,1)),
			List.of(new Cost(Items.LAVA_BUCKET,1),new Cost(Items.ROTTEN_FLESH,4),new Cost(Items.NETHER_WART,2))),
		QUARTZ("Quartz bed",4,40,Items.QUARTZ,8,12,
			List.of(new Cost(Items.QUARTZ,32),new Cost(Items.AMETHYST_SHARD,8),new Cost(Items.SMOOTH_BASALT,8),new Cost(Items.MAGMA_BLOCK,4)),
			List.of(new Cost(Items.LAVA_BUCKET,1),new Cost(Items.NETHERRACK,8)));

		final String title;
		final int tier,minutes,min,max;
		final Item output;
		final List<Cost> setup,feed;
		Culture(String title,int tier,int minutes,Item output,int min,int max,List<Cost> setup,List<Cost> feed) {
			this.title=title; this.tier=tier; this.minutes=minutes; this.output=output;
			this.min=min; this.max=max; this.setup=setup; this.feed=feed;
		}
		int duration() { return minutes*1200; }
	}
	record Target(int min,int max,boolean filling) {
		static final Codec<Target> CODEC=RecordCodecBuilder.create(i->i.group(
			Codec.intRange(1,32000).fieldOf("min").forGetter(Target::min),
			Codec.intRange(1,32000).fieldOf("max").forGetter(Target::max),
			Codec.BOOL.fieldOf("filling").forGetter(Target::filling)
		).apply(i,Target::new));
	}
	record Plot(int learned,int selected,boolean auto,long end,int amount) {
		static final Plot EMPTY=new Plot(0,-1,false,0,0);
		static final Codec<Plot> CODEC=RecordCodecBuilder.create(i->i.group(
			Codec.intRange(0,15).fieldOf("learned").forGetter(Plot::learned),
			Codec.intRange(-1,3).fieldOf("selected").forGetter(Plot::selected),
			Codec.BOOL.fieldOf("auto").forGetter(Plot::auto),
			Codec.LONG.fieldOf("end").forGetter(Plot::end),
			Codec.intRange(0,12).fieldOf("amount").forGetter(Plot::amount)
		).apply(i,Plot::new));
		Culture culture() { return selected<0 ? null : Culture.values()[selected]; }
		boolean knows(Culture c) { return (learned & (1<<c.ordinal()))!=0; }
		boolean ready(long now) { return amount>0 && end<=now; }
		Plot automatic(boolean value) { return new Plot(learned,selected,value,end,amount); }
		Plot idle() { return new Plot(learned,selected,auto,0,0); }
		int stage(long now) {
			if (selected<0) return 0;
			int age=amount==0 ? 0 : ready(now) ? 3 : end-now>culture().duration()/2 ? 1 : 2;
			return 1+selected*4+age;
		}
	}
	static final Codec<AlchemicalGarden> CODEC=RecordCodecBuilder.create(i->i.group(
		Codec.intRange(0,5).fieldOf("tier").forGetter(AlchemicalGarden::tier),
		Plot.CODEC.listOf(0,12).fieldOf("plots").forGetter(AlchemicalGarden::plots),
		Codec.unboundedMap(Codec.STRING,Target.CODEC).fieldOf("targets").forGetter(AlchemicalGarden::targets)
	).apply(i,AlchemicalGarden::new));
	AlchemicalGarden {
		plots=List.copyOf(plots);
		targets=Map.copyOf(targets);
		if (plots.size()!=capacity(tier)) throw new IllegalArgumentException("Invalid pedestal count");
		for (var p : plots) if (p.selected()<0 ? p.amount()!=0 || p.auto() :
			!p.knows(p.culture()) || p.culture().tier>tier || p.amount()>0 && (p.amount()<p.culture().min || p.amount()>p.culture().max))
			throw new IllegalArgumentException("Invalid culture");
	}
	Target target(Culture c) { return targets.getOrDefault(c.name(),new Target(8,32,false)); }
	AlchemicalGarden target(Culture c,Target value) {
		var copy=new HashMap<>(targets);
		copy.put(c.name(),value);
		return new AlchemicalGarden(tier,plots,copy);
	}
	AlchemicalGarden plot(int i,Plot value) {
		var copy=new ArrayList<>(plots);
		copy.set(i,value);
		return new AlchemicalGarden(tier,copy,targets);
	}
	List<Cost> price() {
		return List.of(new Cost(Items.BLACKSTONE,8*(tier+1)),new Cost(Items.AMETHYST_SHARD,4*(tier+1)));
	}
	static CabinStorageState pay(CabinStorageState storage,List<Cost> costs) {
		for (var cost : costs) {
			var stack=cost.stack();
			if (cost.item()==Items.LAVA_BUCKET) {
				var liquid=LiquidStorage.change(storage,LiquidStorage.find(stack),-1,true);
				if (liquid!=null) { storage=liquid; continue; }
			}
			if (CabinAutomation.available(storage,stack)<cost.count()) return null;
			var transfer=storage.withdraw(stack,cost.count());
			if (transfer.moved().getCount()!=cost.count()) return null;
			storage=transfer.state();
			if (cost.item()==Items.LAVA_BUCKET) {
				storage=RoomJobs.put(storage,new ItemStack(Items.BUCKET));
				if (storage==null) return null;
			}
		}
		return storage;
	}
	record Change(AlchemicalGarden garden,CabinStorageState storage) {
		CabinUpgradeState apply(CabinUpgradeState u) {
			return u.withStorage(storage).withGreenhouse(new CabinGreenhouseState(true,u.greenhouse().level(),garden));
		}
	}
	Change upgrade(CabinStorageState storage) {
		if (tier>=5 || !storage.automation().unlocked().contains(BOOK)) return null;
		var paid=pay(storage,price());
		if (paid==null) return null;
		var copy=new ArrayList<>(plots);
		while (copy.size()<capacity(tier+1)) copy.add(Plot.EMPTY);
		return new Change(new AlchemicalGarden(tier+1,copy,targets),paid);
	}
	Change plant(CabinStorageState storage,int i,Culture c) {
		var p=plots.get(i);
		if (tier<c.tier || p.amount()!=0 || p.auto() || p.culture()==c) return null;
		var paid=p.knows(c) ? storage : pay(storage,c.setup);
		return paid==null ? null : new Change(plot(i,new Plot(p.learned() | 1<<c.ordinal(),c.ordinal(),false,0,0)),paid);
	}
	Change start(CabinStorageState storage,int i,long now,RandomSource random) {
		var p=plots.get(i);
		var c=p.culture();
		if (c==null || p.amount()!=0) return null;
		var paid=pay(storage,c.feed);
		if (paid==null) return null;
		int amount=c.min+random.nextInt(c.max-c.min+1);
		return new Change(plot(i,new Plot(p.learned(),p.selected(),p.auto(),now+c.duration(),amount)),paid);
	}
	Change harvest(CabinStorageState storage,int i,long now) {
		var p=plots.get(i);
		if (!p.ready(now)) return null;
		var after=RoomJobs.put(storage,new ItemStack(p.culture().output,p.amount()));
		return after==null ? null : new Change(plot(i,p.idle()),after);
	}

	// Run events in completion order. Unpaid idle time cannot be banked. Limit work per server check.
	Change advance(CabinStorageState storage,long now,RandomSource random) {
		var current=new Change(this,storage);
		if (!storage.automation().unlocked().contains(AUTO)) return current;
		var blocked=new HashSet<Integer>();
		for (int round=0;round<48;round++) {
			int index=-1;
			long when=now;
			var g=current.garden;
			for (int i=0;i<plots.size();i++) {
				var p=g.plots.get(i);
				if (!p.auto() || blocked.contains(i) || !p.ready(now)) continue;
				long due=p.end()==0 ? now : p.end();
				if (index==-1 || due<when) { index=i; when=due; }
			}
			if (index>=0) {
				var taken=g.harvest(current.storage,index,when);
				if (taken==null) {
					var p=g.plots.get(index);
					blocked.add(index);
					current=new Change(g.plot(index,new Plot(p.learned(),p.selected(),true,0,p.amount())),current.storage);
					continue;
				}
				current=taken;
			}
			for (int i=0;i<plots.size();i++) {
				g=current.garden;
				var p=g.plots.get(i);
				if (!p.auto() || p.amount()!=0 || index>=0 && index!=i) continue;
				var c=p.culture();
				var target=g.target(c);
				int stock=current.storage.count(new ItemStack(c.output));
				int growing=g.plots.stream().filter(other->other.auto() && other.culture()==c).mapToInt(Plot::amount).sum();
				boolean filling=stock<target.min() || target.filling() && stock<target.max();
				if (filling!=target.filling()) {
					g=g.target(c,new Target(target.min(),target.max(),filling));
					current=new Change(g,current.storage);
				}
				if (filling && stock+growing<target.max()) {
					var started=g.start(current.storage,i,when,random);
					if (started!=null) current=started;
				}
			}
			if (index<0) break;
		}
		return current;
	}

	static BlockPos position(CabinRecord cabin,int i) {
		int level=cabin.upgrades().greenhouse().level();
		var space=CabinGreenhouse.space(cabin,level);
		int x=i%2==0 ? space.minimum().getX() : space.maximum().getX();
		return PocketDimension.cellCenter(cabin.cellIndex()).offset(x,2,4+i/2*(level<=2 ? 1 : 2));
	}
	static void display(ServerLevel level,CabinRecord cabin,long now) {
		var garden=cabin.upgrades().greenhouse().garden();
		for (int i=0;i<garden.plots.size();i++) {
			var pos=position(cabin,i);
			if (!level.isLoaded(pos)) continue;
			var old=level.getBlockState(pos);
			var next=ArboretumBlocks.PEDESTAL.defaultBlockState().setValue(CultureBlock.STAGE,garden.plots.get(i).stage(now));
			if (old!=next && (old.is(Blocks.GLASS) || old.is(ArboretumBlocks.PEDESTAL)))
				CabinCorridors.applyWorldEffect(()->level.setBlockAndUpdate(pos,next));
		}
	}
}
