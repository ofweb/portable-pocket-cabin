package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatStrokePose;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// Apply to the sleeve and worn armour as well as the player's arm.
@Mixin(HumanoidModel.class)
abstract class CatStrokeArmMixin {
	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
	private void ppc$reach(HumanoidRenderState state, CallbackInfo ci) {
		if (!(state instanceof AvatarRenderState)) return;
		var pose = state.getData(CatStrokePose.KEY);
		if (pose == null) return;
		var arm = ((HumanoidModel<?>)(Object)this).getArm(state.mainArm);
		int side = state.mainArm == HumanoidArm.RIGHT ? 1 : -1;
		float w = pose.weight();
		arm.xRot += w * (-pose.pitch() - .20f * pose.sweep() - .13f * pose.lift() - arm.xRot);
		arm.yRot += w * (-side * (.35f + .13f * pose.sweep()) - arm.yRot);
		arm.zRot += w * (-side * .14f - arm.zRot);
	}
}
