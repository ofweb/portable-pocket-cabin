package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** Client-only clock. Time is negative between blinks. */
public interface CatBlink {
	RenderStateDataKey<Float> CLOSURE = RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_blink");
	int DURATION = 28;

	int ppc$blinkTick();

	static float closure(float time) {
		if (time <= 0 || time >= DURATION) return 0;
		// Lower the eyelids for nine ticks, hold for six, then reopen more slowly.
		float x = Math.min(1f, Math.min(time / 9f, (DURATION - time) / 13f));
		return x * x * (3 - 2 * x);
	}
}
