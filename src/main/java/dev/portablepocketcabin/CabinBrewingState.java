package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

record CabinBrewingState(boolean revealed, int level) {
	static final CabinBrewingState EMPTY = new CabinBrewingState(false, 0);
	static final Codec<CabinBrewingState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("revealed", false).forGetter(CabinBrewingState::revealed),
		Codec.INT.optionalFieldOf("level", 0).forGetter(CabinBrewingState::level)
	).apply(instance, CabinBrewingState::new));
	CabinBrewingState {
		if (level < 0 || level > 5 || level > 0 && !revealed)
			throw new IllegalArgumentException("Invalid brewing installation");
	}
	CabinBrewingState reveal() { return new CabinBrewingState(true, level); }
	CabinBrewingState upgrade(int target) {
		if (target != level + 1) throw new IllegalArgumentException("Brewing requires the previous level");
		return new CabinBrewingState(revealed, target);
	}
}
