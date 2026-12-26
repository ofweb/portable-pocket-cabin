package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatBlink;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CatRenderer.class)
abstract class CatBlinkRendererMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/animal/feline/Cat;Lnet/minecraft/client/renderer/entity/state/CatRenderState;F)V", at = @At("TAIL"))
	private void ppc$extractBlink(Cat cat, CatRenderState state, float partialTick, CallbackInfo ci) {
		float closure = CatBlink.closure(((CatBlink)cat).ppc$blinkTick() + partialTick);
		if (closure > 0) state.setData(CatBlink.CLOSURE, closure);
	}
}
