package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatKneading;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.AdultFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AdultFelineModel.class)
abstract class CatKneadingModelMixin extends AbstractFelineModel<FelineRenderState> {
	protected CatKneadingModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void ppc$knead(FelineRenderState state, CallbackInfo ci) {
		if (!(state instanceof CatRenderState)) return;
		if (dev.portablepocketcabin.CatMotion.busy((CatRenderState)state)) return;
		Float time = state.getData(CatKneading.TIME);
		if (time == null) return;

		float fade = Math.min(1, Math.min(time, CatKneading.DURATION - time) / 8);
		float weight = fade * fade * (3 - 2 * fade);
		float phase = time * (float)(2 * Math.PI / CatKneading.CYCLE_TICKS);
		// Transfer weight before the free paw comes forward. Leave the hindquarters planted.
		float sway = (float)Math.sin(phase) * weight;
		float dip = sway * sway;
		body.x += .4f * sway;
		body.y += .32f * dip;
		body.xRot += .04f * dip;
		head.x += .6f * sway;
		head.y += .5f * weight + .55f * dip;
		head.xRot += (.35f - head.xRot) * weight + .06f * dip;
		head.zRot += .07f * sway;
		head.yRot *= 1 - .75f * weight;
		float reach = .11f * (float)Math.cos(phase) * weight;
		ppc$pressPaw(leftFrontLeg, weight, sway, reach);
		ppc$pressPaw(rightFrontLeg, weight, -sway, -reach);
	}

	@Unique
	private static void ppc$pressPaw(ModelPart leg, float weight, float load, float reach) {
		float angle = .26f * weight + .14f * load + reach;
		float lift = Math.min(0, load);
		leg.xRot -= angle;
		// Compensate for rotation of the ten-pixel foreleg so the loaded toe stays on the surface.
		leg.y += 10 * (1 - (float)Math.cos(angle)) - (float)Math.sin(angle) - 1.6f * lift * lift;
	}
}
