package dev.portablepocketcabin.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.portablepocketcabin.CatStrokePose;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class CatStrokeHandMixin {
	// Inside vanilla's push/pop for the empty arm. Maps and the off hand retain their transforms.
	@Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderPlayerArm(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IFFLnet/minecraft/world/entity/HumanoidArm;)V"))
	private void ppc$pet(AbstractClientPlayer player, float partial, float pitch, InteractionHand hand,
			float swing, ItemStack stack, float equip, PoseStack poses, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		if (hand != InteractionHand.MAIN_HAND || !stack.isEmpty()) return;
		var pose = CatStrokePose.sample(player, partial);
		if (pose == null) return;
		int side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
		float w = pose.weight();
		poses.translate(-side * w * (.29f + .06f * pose.sweep()),
			w * (.22f + .07f * pose.lift()), -w * (.18f + .11f * pose.sweep()));
		poses.mulPose(Axis.YP.rotation(side * .10f * w));
		poses.mulPose(Axis.XP.rotation(w * (.07f + .05f * pose.sweep())));
	}
}
