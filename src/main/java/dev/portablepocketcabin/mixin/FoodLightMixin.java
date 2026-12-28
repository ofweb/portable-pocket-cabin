package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.FoodEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class FoodLightMixin {
	@Inject(method = "extract", at = @At("TAIL"))
	private void ppcMushroomVision(LightmapRenderState state, float partialTick, CallbackInfo ci) {
		var player = Minecraft.getInstance().player;
		if (player != null) state.nightVisionEffectIntensity = Math.max(state.nightVisionEffectIntensity, FoodEffects.vision(player));
	}
}
