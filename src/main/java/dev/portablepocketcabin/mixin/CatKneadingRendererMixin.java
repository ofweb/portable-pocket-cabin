package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatKneading;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CatRenderer.class)
abstract class CatKneadingRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/animal/feline/Cat;Lnet/minecraft/client/renderer/entity/state/CatRenderState;F)V", at = @At("TAIL"))
	private void ppc$extractKneading(Cat cat, CatRenderState state, float partialTick, CallbackInfo ci) {
		float time = ((CatKneading)cat).ppc$kneadingTime(partialTick);
		if (time >= 0 && time < CatKneading.DURATION) state.setData(CatKneading.TIME, time);
	}
}
