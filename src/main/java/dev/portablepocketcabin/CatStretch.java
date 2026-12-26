package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** Client-only pose clock, owned by a single cat. No server state or AI changes. */
public interface CatStretch {
	RenderStateDataKey<Float> TIME = RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_stretch");
	int DURATION = 44;
	float ppc$stretchTime(float partialTick);
}
