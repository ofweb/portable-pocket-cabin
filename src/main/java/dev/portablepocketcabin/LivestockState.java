package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import java.util.*;

/** The livestock wing uses real animals. Only their husbandry data is stored here. */
record LivestockState(Map<String,Pen> pens,long silo,Apiary apiary,AquacultureState aquaculture,StableState stable) {
	static final LivestockState EMPTY=new LivestockState(Map.of(),-1,Apiary.EMPTY,AquacultureState.EMPTY,StableState.EMPTY);
	static final int MINUTE=1200;
	enum Kind {
		COW("Cow pasture",EntityTypes.COW,Items.WHEAT,Blocks.GRASS_BLOCK,"Scratching post","Hay rack"),
		SHEEP("Sheep meadow",EntityTypes.SHEEP,Items.WOOL.white(),Blocks.GRASS_BLOCK,"Grazing patch","Wool bedding"),
		PIG("Pig pen",EntityTypes.PIG,Items.CARROT,Blocks.ROOTED_DIRT,"Mud bath","Rooting patch"),
		CHICKEN("Chicken coop",EntityTypes.CHICKEN,Items.EGG,Blocks.BAMBOO_PLANKS,"Nesting boxes","Perches"),
		DUCK("Duck pond",Butchery.DUCK,Items.LILY_PAD,Blocks.GRASS_BLOCK,"Swimming pool","Nesting island"),
		RABBIT("Rabbit warren",EntityTypes.RABBIT,Items.DANDELION,Blocks.MOSS_BLOCK,"Burrows","Hiding place"),
		GOAT("Goat enclosure",EntityTypes.GOAT,Items.GOAT_HORN,Blocks.STONE,"Climbing ledges","Rock garden");
		final String title,first,second;
		final EntityType<?> type;
		final Item icon;
		final Block floor;
		Kind(String title,EntityType<?> type,Item icon,Block floor,String first,String second) {
			this.title=title; this.type=type; this.icon=icon; this.floor=floor; this.first=first; this.second=second;
		}
		String book() { return "FARM_"+name(); }
		String id() { return name().toLowerCase(Locale.ROOT); }
		boolean milk() { return this==COW || this==GOAT; }
		boolean eggs() { return this==DUCK || this==CHICKEN; }
		boolean collects() { return milk() || eggs() || this==SHEEP; }
		static Kind of(EntityType<?> type) {
			for(var k:values()) if(k.type==type) return k;
			return null;
		}
	}
	enum Action {
		FEEDING(Items.WHEAT), BREEDING(Items.GOLDEN_CARROT), COLLECTION(Items.BUCKET), SURPLUS(Butchery.CLEAVER);
		final Item icon;
		Action(Item icon) { this.icon=icon; }
		String book() { return "FARM_"+name(); }
	}
	record Care(int mood,int quality,long fedUntil,int affection,Optional<UUID> friend,long touch,
			boolean protectedAnimal,int product,int age) {
		static final Codec<Care> CODEC=RecordCodecBuilder.create(i->i.group(
			Codec.intRange(0,100).fieldOf("mood").forGetter(Care::mood),
			Codec.intRange(0,30).fieldOf("food").forGetter(Care::quality),
			Codec.LONG.fieldOf("fed").forGetter(Care::fedUntil),
			Codec.intRange(0,15).fieldOf("affection").forGetter(Care::affection),
			UUIDUtil.STRING_CODEC.optionalFieldOf("friend").forGetter(Care::friend),
			Codec.LONG.fieldOf("touch").forGetter(Care::touch),
			Codec.BOOL.fieldOf("protected").forGetter(Care::protectedAnimal),
			Codec.INT.fieldOf("product").forGetter(Care::product),
			Codec.INT.fieldOf("age").forGetter(Care::age)
		).apply(i,Care::new));
		static Care fresh(int age) { return new Care(50,0,0,0,Optional.empty(),-MINUTE,false,0,age); }
		boolean happy(long now) { return mood>=70 && fedUntil>now && age==0; }
		int rate() { return mood>=90?150:mood>=70?125:mood>=50?100:mood>=25?50:25; }
		Care pet(UUID player,long now) {
			if(now-touch<MINUTE) return this;
			return new Care(mood,quality,fedUntil,Math.min(15,affection+5),Optional.of(player),now,protectedAnimal,product,age);
		}
		Care feed(int q,long now) { return new Care(mood,q,now+20L*MINUTE,affection,friend,touch,protectedAnimal,product,age); }
		Care protect() { return new Care(mood,quality,fedUntil,affection,friend,touch,!protectedAnimal,product,age); }
		Care collect() { return new Care(mood,quality,fedUntil,affection,friend,touch,protectedAnimal,product-500,age); }
		Care parent() { return new Care(mood,quality,fedUntil,affection,friend,touch,protectedAnimal,product,5*MINUTE); }
		Care step(long now,int comfort,boolean productive) {
			boolean fed=fedUntil>now;
			int target=fed ? comfort+quality+affection : 0;
			int next=mood+Math.clamp(target-mood,-5,5);
			int growth=age>0?Math.max(0,age-MINUTE):fed?Math.min(0,age+MINUTE):age;
			return new Care(next,quality,fedUntil,now-touch>20L*MINUTE?Math.max(0,affection-1):affection,friend,touch,
				protectedAnimal,Math.min(649,product+(fed && age>=0 && productive?rate():0)),growth);
		}
	}
	record Pen(int tier,int improvements,int modes,int target,int keep,long cursor,Map<UUID,Care> residents) {
		static final Pen EMPTY=new Pen(0,0,0,2,2,0,Map.of());
		static final Codec<Pen> CODEC=RecordCodecBuilder.create(i->i.group(
			Codec.intRange(0,5).fieldOf("tier").forGetter(Pen::tier),
			Codec.intRange(0,2).fieldOf("improvements").forGetter(Pen::improvements),
			Codec.intRange(0,15).fieldOf("modes").forGetter(Pen::modes),
			Codec.intRange(2,24).fieldOf("target").forGetter(Pen::target),
			Codec.intRange(2,24).fieldOf("keep").forGetter(Pen::keep),
			Codec.LONG.fieldOf("cursor").forGetter(Pen::cursor),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC,Care.CODEC).fieldOf("animals").forGetter(Pen::residents)
		).apply(i,Pen::new));
		Pen { residents=Map.copyOf(residents); }
		int radius() { return tier+1; }
		int cap() { return switch(tier) { case 1->4;case 2->6;case 3->10;case 4->16;case 5->24;default->0; }; }
		int comfortable() { return switch(tier) { case 1->2;case 2->4;case 3->6;case 4->10;case 5->16;default->0; }; }
		int comfort() {
			int crowd=Math.max(0,residents.size()-comfortable());
			return Math.max(0,30-30*crowd/Math.max(1,cap()-comfortable()))+improvements*25/2;
		}
		int average() { return (int)residents.values().stream().mapToInt(Care::mood).average().orElse(0); }
		boolean enabled(Action a) { return (modes & 1<<a.ordinal())!=0; }
		Pen toggle(Action a) { return new Pen(tier,improvements,modes^(1<<a.ordinal()),target,keep,cursor,residents); }
		Pen limit(int n) { return new Pen(tier,improvements,modes,Math.clamp(n,2,cap()),keep,cursor,residents); }
		Pen keep(int n) { return new Pen(tier,improvements,modes,target,Math.clamp(n,2,cap()),cursor,residents); }
		Pen improve() { return new Pen(tier,improvements+1,modes,target,keep,cursor,residents); }
		Pen upgrade(long now) { return new Pen(tier+1,improvements,modes,target,keep,tier==0?now:cursor,residents); }
		Pen update(UUID id,Care c) {
			var m=new HashMap<>(residents);
			if(c==null)m.remove(id);else m.put(id,c);
			return new Pen(tier,improvements,modes,target,keep,cursor,m);
		}
	}
	static final Codec<LivestockState> CODEC=RecordCodecBuilder.create(i->i.group(
		Codec.unboundedMap(Codec.STRING,Pen.CODEC).fieldOf("pens").forGetter(LivestockState::pens),
		Codec.LONG.fieldOf("silo").forGetter(LivestockState::silo),
		Apiary.CODEC.fieldOf("apiary").forGetter(LivestockState::apiary),
		AquacultureState.CODEC.optionalFieldOf("aquaculture",AquacultureState.EMPTY).forGetter(LivestockState::aquaculture),
		StableState.CODEC.optionalFieldOf("stable",StableState.EMPTY).forGetter(LivestockState::stable)
	).apply(i,LivestockState::new));
	LivestockState { pens=Map.copyOf(pens); }
	Pen pen(Kind k) { return pens.getOrDefault(k.id(),Pen.EMPTY); }
	LivestockState pen(Kind k,Pen p) {
		var m=new HashMap<>(pens);
		m.put(k.id(),p);
		return new LivestockState(m,silo,apiary,aquaculture,stable);
	}
	LivestockState stable(StableState value) { return new LivestockState(pens,silo,apiary,aquaculture,value); }
	LivestockState silo(long end) { return new LivestockState(pens,end,apiary,aquaculture,stable); }
	LivestockState apiary(Apiary a) { return new LivestockState(pens,silo,a,aquaculture,stable); }
	LivestockState aquaculture(AquacultureState value) { return new LivestockState(pens,silo,apiary,value,stable); }
}
