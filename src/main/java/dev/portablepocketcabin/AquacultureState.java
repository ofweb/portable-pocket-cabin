package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.*;
import java.util.*;

/** One record per hall. The two viewing levels share the same four populations. */
record AquacultureState(List<Pool> pools,long cursor) {
	static final int MINUTE=1200;
	static final AquacultureState EMPTY=new AquacultureState(List.of(),0);
	static final Codec<AquacultureState> CODEC=RecordCodecBuilder.create(i->i.group(
		Pool.CODEC.listOf(4,4).fieldOf("pools").forGetter(AquacultureState::pools),
		Codec.LONG.fieldOf("clock").forGetter(AquacultureState::cursor)
	).apply(i,AquacultureState::new));
	AquacultureState { pools=List.copyOf(pools); }
	static AquacultureState built(long now) { return new AquacultureState(Collections.nCopies(4,Pool.EMPTY),now); }
	boolean installed() { return !pools.isEmpty(); }
	AquacultureState replace(int index,Pool changed) {
		var copy=new ArrayList<>(pools);
		copy.set(index,changed);
		return new AquacultureState(copy,cursor);
	}
	private static <T extends Enum<T>> Codec<T> names(Class<T> type){
		return Codec.STRING.comapFlatMap(name->{
			try{return DataResult.success(Enum.valueOf(type,name));}
			catch(IllegalArgumentException ex){return DataResult.error(()->"Unknown "+type.getSimpleName()+" "+name);}
		},Enum::name);
	}
	enum Stock {
		NONE(Items.AIR,0), SALMON(Items.SALMON,10), COD(Items.COD,8), TROPICAL(Items.TROPICAL_FISH,12),
		PUFFER(Items.PUFFERFISH,16), ANCHOVY(Butchery.ANCHOVY,6), HERRING(Butchery.HERRING,8),
		TUNA(Butchery.SKIPJACK_TUNA,16), SQUID(Butchery.SQUID,14), PRAWN(Butchery.PRAWNS,6);
		final Item item;
		final int minutes;
		Stock(Item item,int minutes){this.item=item;this.minutes=minutes;}
	}
	enum Bed {
		NONE(Items.AIR,0), MUSSELS(CookingPlants.MUSSEL_BED.asItem(),10), OYSTERS(CookingPlants.OYSTER_BED.asItem(),12),
		WAKAME(CookingPlants.WAKAME.asItem(),6), LAVER(CookingPlants.LAVER.asItem(),6),
		LETTUCE(CookingPlants.SEA_LETTUCE.asItem(),6), KELP(Items.KELP,5), SEAGRASS(Items.SEAGRASS,5);
		final Item item;
		final int minutes;
		Bed(Item item,int minutes){this.item=item;this.minutes=minutes;}
		boolean shellfish(){return this==MUSSELS || this==OYSTERS;}
	}
	enum Mode {
		FEED("FARM_FEEDING","Feeding"), BREED("FARM_BREEDING","Breeding"),
		HARVEST("FARM_SURPLUS","Surplus"), GATHER("harvest","Bed harvest"), FILTER("FARM_COLLECTION","Filtration");
		final String book,label;
		Mode(String book,String label){this.book=book;this.label=label;}
	}
	record Pool(Stock stock,int count,Bed bed,int growth,int clean,int meal,int quality,int spawn,int keep,int modes) {
		static final Pool EMPTY=new Pool(Stock.NONE,0,Bed.NONE,0,100,0,0,0,4,0);
		static final int CAP=10;
		static final Codec<Pool> CODEC=RecordCodecBuilder.<Pool>create(i->i.group(
			names(Stock.class).fieldOf("stock").forGetter(Pool::stock),
			Codec.intRange(0,CAP).fieldOf("count").forGetter(Pool::count),
			names(Bed.class).fieldOf("bed").forGetter(Pool::bed),
			Codec.intRange(0,12).fieldOf("growth").forGetter(Pool::growth),
			Codec.intRange(0,100).fieldOf("clean").forGetter(Pool::clean),
			Codec.intRange(0,20).fieldOf("meal").forGetter(Pool::meal),
			Codec.intRange(0,30).fieldOf("quality").forGetter(Pool::quality),
			Codec.intRange(0,16).fieldOf("spawn").forGetter(Pool::spawn),
			Codec.intRange(2,CAP).fieldOf("keep").forGetter(Pool::keep),
			Codec.intRange(0,31).fieldOf("modes").forGetter(Pool::modes)
		).apply(i,Pool::new)).validate(p->
			(p.stock==Stock.NONE ? p.count==0 : p.count>=2) && p.growth<=p.bed.minutes && p.spawn<=p.stock.minutes
				? DataResult.success(p) : DataResult.error(()->"Invalid aquaculture population or growth"));
		boolean active(Mode m) {return (modes & 1<<m.ordinal())!=0;}
		int mood(){
			if(count==0 || meal==0)return 0;
			return Math.clamp(30+quality+clean/4+(bed!=Bed.NONE?15:0)-Math.max(0,count-6)*5,0,100);
		}
		boolean ripe(){return bed!=Bed.NONE && growth>=bed.minutes;}
		boolean fertile(){return count>=2 && count<CAP && mood()>=70 && spawn>=stock.minutes;}
	}

	/** Mutate only this draft. Publish the population and new storage in one registry update. */
	static final class Work {
		CabinStorageState storage;
		Stock stock;
		Bed bed;
		int count,growth,clean,meal,quality,spawn,keep,modes;
		Work(Pool p,CabinStorageState storage){
			this.storage=storage;
			stock=p.stock; count=p.count; bed=p.bed; growth=p.growth; clean=p.clean;
			meal=p.meal; quality=p.quality; spawn=p.spawn; keep=p.keep; modes=p.modes;
		}
		Pool result(){return new Pool(stock,count,bed,growth,clean,meal,quality,spawn,keep,modes);}
		boolean take(Item item,int n){
			var sample=new ItemStack(item);
			if(CabinAutomation.available(storage,sample)<n)return false;
			storage=storage.withdraw(sample,n).state();
			return true;
		}
		boolean put(Item item,int n){
			var after=RoomJobs.put(storage,new ItemStack(item,n));
			if(after==null)return false;
			storage=after;
			return true;
		}
		boolean school(Stock type){
			if(stock!=Stock.NONE || type==Stock.NONE || !take(type.item,2))return false;
			stock=type; count=2; return true;
		}
		boolean seed(Bed type){
			if(bed!=Bed.NONE || type==Bed.NONE || !take(type.item,1))return false;
			bed=type; return true;
		}
		boolean withdrawSchool(){
			if(count==0 || !put(stock.item,count))return false;
			stock=Stock.NONE; count=meal=quality=spawn=0; return true;
		}
		boolean uproot(){
			if(bed==Bed.NONE || !put(bed.item,1))return false;
			bed=Bed.NONE; growth=0; return true;
		}
		boolean feed(){
			if(meal!=0 || count==0)return false;
			int n=Math.ceilDiv(count,4);
			if(take(Aquaculture.FEED,n))quality=30;
			else if(take(Items.DRIED_KELP,n))quality=15;
			else return false;
			meal=20; return true;
		}
		boolean filter(){
			if(clean>=100 || !take(Items.CHARCOAL,1))return false;
			clean=100;return true;
		}
		boolean breed(){
			if(!result().fertile())return false;
			count++;spawn=0;return true;
		}
		boolean harvest(){
			if(count<=2 || !put(stock.item,1))return false;
			count--;return true;
		}
		boolean gather(){
			if(!result().ripe() || !put(bed.item,bed.shellfish()?2:3))return false;
			growth=0;return true;
		}
		boolean auto(Mode mode){
			return (modes & 1<<mode.ordinal())!=0 && storage.automation().unlocked().contains(mode.book);
		}
		void step(){
			if(count>0 && auto(Mode.FEED))feed();
			if(clean<=40 && auto(Mode.FILTER))filter();
			if(bed!=Bed.NONE && clean>=25)growth=Math.min(bed.minutes,growth+1);
			if(auto(Mode.GATHER))gather();
			if(count==0)return;
			if(count<Pool.CAP && result().mood()>=70)spawn=Math.min(stock.minutes,spawn+1);
			if(auto(Mode.BREED))breed();
			if(count>keep && auto(Mode.HARVEST))harvest();
			clean=Math.max(0,clean-(count>6?3:2)+(bed!=Bed.NONE?1:0));
			if(meal>0 && --meal==0)quality=0;
		}
	}
	record Change(AquacultureState state,CabinStorageState storage){}
	Change advance(CabinStorageState storage,long now){
		long steps=Math.min(32,(now-cursor)/MINUTE);
		if(steps<=0 || !installed())return new Change(this,storage);
		if(pools.stream().allMatch(p->p.count==0 && p.bed==Bed.NONE))
			return new Change(new AquacultureState(pools,now-(now-cursor)%MINUTE),storage);
		var copy=new ArrayList<>(pools);
		// Interleave pools so offline time follows the same storage priority as live operation.
		for(int minute=0;minute<steps;minute++)for(int i=0;i<4;i++){
			var p=copy.get(i);
			if(p.count==0 && p.bed==Bed.NONE)continue;
			var work=new Work(p,storage);
			work.step();copy.set(i,work.result());storage=work.storage;
		}
		return new Change(new AquacultureState(copy,cursor+steps*MINUTE),storage);
	}
}
