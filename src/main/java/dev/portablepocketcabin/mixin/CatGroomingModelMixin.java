package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatGrooming;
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
abstract class CatGroomingModelMixin extends AbstractFelineModel<FelineRenderState> {
	protected CatGroomingModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void ppc$groom(FelineRenderState state, CallbackInfo ci) {
		if (!(state instanceof CatRenderState) || !state.isSitting) return;
		if (dev.portablepocketcabin.CatMotion.busy((CatRenderState)state)) return;
		Float time = state.getData(CatGrooming.TIME);
		if (time == null) return;

		float t = time;
		float raise = ppc$groomPulse(t, 2, 13, 66, 77);
		float focus = ppc$groomPulse(t, 0, 12, 67, CatGrooming.DURATION);
		// Two licks, a high sweep down the cheek, then a shorter second pass.
		float lick = ppc$groomPulse(t, 11, 15, 16, 20) + ppc$groomPulse(t, 20, 24, 25, 30)
			+ ppc$groomPulse(t, 44, 49, 50, 54);
		float wash = ppc$groomPulse(t, 27, 34, 36, 45) + .89f * ppc$groomPulse(t, 52, 58, 60, 68);

		// The front leg is a single rigid segment. Tuck its base inside the chest
		// as it lifts, so only the forearm reaches the muzzle. Keep the other paw planted.
		leftFrontLeg.z += 3.35f * raise;
		leftFrontLeg.x += .25f * raise;
		leftFrontLeg.xRot += (-1.55f - leftFrontLeg.xRot) * raise - .70f * wash;
		leftFrontLeg.yRot -= .30f * wash;
		head.xRot += (.54f - head.xRot) * focus + .18f * lick - .31f * wash;
		head.yRot += (-.32f - head.yRot) * focus + .48f * wash;
		head.zRot += .11f * focus - .35f * wash;
		head.y += .78f * focus + .32f * lick - .35f * wash;
		head.z -= .73f * focus;
	}

	@Unique
	private static float ppc$groomPulse(float t, int start, int peak, int release, int end) {
		float x = Math.clamp(Math.min((t - start) / (peak - start), (end - t) / (end - release)), 0, 1);
		return x * x * (3 - 2 * x);
	}
}
