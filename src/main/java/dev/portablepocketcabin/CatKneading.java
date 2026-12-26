package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** Client-side timing for one alternating kneading bout per stationary spell. */
public interface CatKneading {
	RenderStateDataKey<Float> TIME = RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_kneading");
	int SETTLE_TICKS = 30;
	int CYCLE_TICKS = 20;
	int DURATION = 4 * CYCLE_TICKS;

	/** Negative while settling, DURATION or greater once finished or interrupted. */
	float ppc$kneadingTime(float partialTick);
}
