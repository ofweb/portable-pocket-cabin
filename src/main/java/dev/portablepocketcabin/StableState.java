package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.UUIDUtil;
import java.util.*;

/** The reservation survives travel, packing and chunk unload. Never spawn a copy from this index. */
record StableState(int level,int wings,boolean care,List<Reservation> stalls) {
	static final StableState EMPTY=new StableState(0,0,false,List.of());
	record Reservation(int slot,UUID id,String name,boolean away) {
		static final Codec<Reservation> CODEC=RecordCodecBuilder.create(i->i.group(
			Codec.intRange(0,12).fieldOf("slot").forGetter(Reservation::slot),
			UUIDUtil.CODEC.fieldOf("id").forGetter(Reservation::id),
			Codec.STRING.fieldOf("name").forGetter(Reservation::name),
			Codec.BOOL.fieldOf("away").forGetter(Reservation::away)
		).apply(i,Reservation::new));
	}
	static final Codec<StableState> CODEC=RecordCodecBuilder.create(i->i.group(
		Codec.intRange(0,5).fieldOf("level").forGetter(StableState::level),
		Codec.intRange(0,7).fieldOf("wings").forGetter(StableState::wings),
		Codec.BOOL.fieldOf("care").forGetter(StableState::care),
		Reservation.CODEC.listOf(0,13).fieldOf("stalls").forGetter(StableState::stalls)
	).apply(i,StableState::new));
	StableState { stalls=List.copyOf(stalls); }
	static StableState of(CabinRecord c){return c.upgrades().livestock().stable();}
	static int wing(int slot){return slot<5?0:slot<7?1:slot<9?2:3;}
	static int first(int wing){return switch(wing){case 0->0;case 1->5;case 2->7;default->9;};}
	int capacity(int wing){return wing==0?level:(wings & 1<<(wing-1))==0?0:wing==3?4:2;}
	Reservation at(int slot){for(var r:stalls)if(r.slot==slot)return r;return null;}
	Reservation find(UUID id){for(var r:stalls)if(r.id.equals(id))return r;return null;}
	int available(int wing){
		for(int n=first(wing);n<first(wing)+capacity(wing);n++)if(at(n)==null)return n;
		return -1;
	}
	StableState replace(int slot,Reservation r){
		var next=new ArrayList<>(stalls);
		next.removeIf(old->old.slot==slot);
		if(r!=null)next.add(r);
		return new StableState(level,wings,care,next);
	}
}
