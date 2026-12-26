package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatStretch;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CatRenderer.class)
abstract class CatRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/animal/feline/Cat;Lnet/minecraft/client/renderer/entity/state/CatRenderState;F)V", at = @At("TAIL"))
	private void ppc$extractStretch(Cat cat, CatRenderState state, float partialTick, CallbackInfo ci) {
		dev.portablepocketcabin.CatMotion.extract(cat,state,partialTick);
		float time = ((CatStretch)cat).ppc$stretchTime(partialTick);
		if (time < CatStretch.DURATION) state.setData(CatStretch.TIME, time);
	}
}
