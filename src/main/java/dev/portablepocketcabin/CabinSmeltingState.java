package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

record CabinSmeltingState(boolean revealed, int level) {
	static final CabinSmeltingState EMPTY = new CabinSmeltingState(false, 0);
	static final Codec<CabinSmeltingState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
		Codec.BOOL.optionalFieldOf("revealed", false).forGetter(CabinSmeltingState::revealed),
		Codec.INT.optionalFieldOf("level", 0).forGetter(CabinSmeltingState::level)
	).apply(instance, CabinSmeltingState::new));
	CabinSmeltingState {
		if (level < 0 || level > 3 || level > 0 && !revealed)
			throw new IllegalArgumentException("Invalid smelting installation");
	}
	CabinSmeltingState reveal() { return new CabinSmeltingState(true, level); }
	CabinSmeltingState upgrade(int target) {
		if (target != level + 1) throw new IllegalArgumentException("Smelting requires the previous level");
		return new CabinSmeltingState(revealed, target);
	}
}
