package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

record CabinGreenhouseState(boolean revealed, int level, AlchemicalGarden garden) {
	CabinGreenhouseState(boolean revealed,int level) { this(revealed,level,AlchemicalGarden.EMPTY); }
	static final CabinGreenhouseState EMPTY = new CabinGreenhouseState(false, 0);
	static final Codec<CabinGreenhouseState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("revealed", false).forGetter(CabinGreenhouseState::revealed),
		Codec.INT.optionalFieldOf("level", 0).forGetter(CabinGreenhouseState::level),
		AlchemicalGarden.CODEC.optionalFieldOf("garden",AlchemicalGarden.EMPTY).forGetter(CabinGreenhouseState::garden)
	).apply(instance, CabinGreenhouseState::new));
	CabinGreenhouseState {
		if (level < 0 || level > 4 || level > 0 && !revealed || level==0 && garden.tier()>0)
			throw new IllegalArgumentException("Invalid greenhouse installation");
	}
	CabinGreenhouseState reveal() { return new CabinGreenhouseState(true, level,garden); }
	CabinGreenhouseState upgrade(int target) {
		if (target != level + 1) throw new IllegalArgumentException("Greenhouse requires the previous level");
		return new CabinGreenhouseState(revealed, target,garden);
	}
}
