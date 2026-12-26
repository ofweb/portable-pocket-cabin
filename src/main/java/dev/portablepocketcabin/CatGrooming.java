package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** Client-only timeline for a seated cat's paw wash, in game ticks. */
public interface CatGrooming {
	RenderStateDataKey<Float> TIME = RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_grooming");
	int DURATION = 80;
	float ppc$groomTime(float partialTick);
}
