package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatStretch;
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
abstract class CatStretchModelMixin extends AbstractFelineModel<FelineRenderState> {
	protected CatStretchModelMixin(ModelPart root) {
		super(root);
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void ppc$stretch(FelineRenderState state, CallbackInfo ci) {
		if (!(state instanceof CatRenderState)) return;
		var frame = state.getData(dev.portablepocketcabin.CatMotion.FRAME);
		if (frame != null) new dev.portablepocketcabin.CatRig(head,body,tail1,tail2,leftFrontLeg,rightFrontLeg,
			leftHindLeg,rightHindLeg,(CatRenderState)state).animate(frame);
		if (dev.portablepocketcabin.CatMotion.busy((CatRenderState)state)) return;
		Float time = state.getData(CatStretch.TIME);
		if (time == null) return;

		// Elongate the spine over planted hind feet, then lift the chin on recovery.
		float t = time;
		float bow = ppc$ease(t, 2, 15) - ppc$ease(t, 24, 37);
		float lift = ppc$ease(t, 27, 35) - ppc$ease(t, 35, CatStretch.DURATION);
		float reach = ppc$ease(t, 0, 14) - ppc$ease(t, 23, 38);
		float tilt = .30f * bow;
		float back = tail1.z - body.z;
		body.xRot += tilt;
		body.y += back * (float)Math.sin(tilt);
		body.z += back * (1 - (float)Math.cos(tilt));
		head.y += 4.7f * bow - .7f * lift;
		head.z -= .45f * bow;
		head.xRot += (.32f - head.xRot) * bow - .24f * lift;
		head.yRot *= 1 - .8f * bow;
		ppc$reach(leftFrontLeg, reach);
		ppc$reach(rightFrontLeg, ppc$ease(t, 2, 16) - ppc$ease(t, 25, 39));

		// Lift from the base. Both tail segments are siblings, so move the tip pivot too.
		float flag = ppc$ease(t, 0, 12) - ppc$ease(t, 26, CatStretch.DURATION);
		float swing = (.1f + .18f * (float)Math.sin(t * .22f)) * flag;
		float turn = flag * 1.08f;
		float dy = tail2.y - tail1.y;
		float dz = tail2.z - tail1.z;
		tail1.xRot += turn;
		tail2.y = tail1.y + dy * (float)Math.cos(turn) - dz * (float)Math.sin(turn);
		tail2.z = tail1.z + dy * (float)Math.sin(turn) + dz * (float)Math.cos(turn);
		tail2.xRot += .72f * flag;
		tail2.zRot += swing;
	}

	@Unique
	private static void ppc$reach(ModelPart leg, float amount) {
		// Lower each shoulder by the lost vertical reach, keeping the paw on the floor.
		float angle = 1.04f * amount;
		leg.xRot -= angle;
		leg.y += 10 * (1 - (float)Math.cos(angle)) - (float)Math.sin(angle);
	}

	@Unique
	private static float ppc$ease(float t, float start, float end) {
		float x = Math.clamp((t - start) / (end - start), 0, 1);
		return x * x * (3 - 2 * x);
	}
}
