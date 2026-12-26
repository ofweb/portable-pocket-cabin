package dev.portablepocketcabin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

/** Temporarily cover the two adult eye strips using the fur just above and below them. */
final class CatBlinkLayer extends RenderLayer<CatRenderState, AbstractFelineModel<CatRenderState>> {
	static void register() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof CatRenderer cat) helper.register(new CatBlinkLayer(cat));
		});
	}

	private CatBlinkLayer(CatRenderer renderer) {
		super(renderer);
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector collector, int light, CatRenderState state, float yaw, float pitch) {
		Float closure = state.getData(CatBlink.CLOSURE);
		if (closure == null || state.isInvisible || state.isBaby) return;
		// The body is drawn later. Resolve this cat's current head pose before submitting the lids.
		var model = getParentModel();
		model.setupAnim(state);
		stack.pushPose();
		model.root().translateAndRotate(stack);
		model.root().getChild("head").translateAndRotate(stack);
		collector.submitCustomGeometry(stack, RenderTypes.entityCutoutCull(state.texture), (pose, buffer) -> {
			for (int side = 0; side <= 1; side++) {
				float x = -2.5f + side * 3;
				float u = 5 + side * 3;
				float seam = -1 + .75f * closure;
				strip(pose, buffer, light, x, u, -1, seam - .17f * closure, 5.5f, 255);
				strip(pose, buffer, light, x, u, seam - .17f * closure, seam, 5.5f, 60);
				strip(pose, buffer, light, x, u, -.25f * closure, 0, 7.5f, 255);
			}
		});
		stack.popPose();
	}

	private static void strip(PoseStack.Pose pose, VertexConsumer buffer, int light, float x, float u,
	                          float top, float bottom, float v, int shade) {
		for (int i = 0; i < 4; i++) {
			boolean right = i >= 2;
			float y = i == 1 || i == 2 ? bottom : top;
			buffer.addVertex(pose, (x + (right ? 2 : 0)) / 16, y / 16, -3.015f / 16)
				.setColor(shade, shade, shade, 255).setUv((u + (right ? 1.99f : .01f)) / 64, v / 32)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
		}
	}
}
