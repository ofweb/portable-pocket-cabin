package dev.portablepocketcabin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.CatRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.lang.ref.WeakReference;
import java.util.Comparator;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Facial reactions for the adult cabin cat. Audio observations never affect gameplay. */
public final class CatFaceLayer extends RenderLayer<CatRenderState, AbstractFelineModel<CatRenderState>> {
	private static final Identifier WHITE = Identifier.withDefaultNamespace("textures/block/white_concrete.png");
	private static final Set<Identifier> MEOWS = SoundEvents.CAT_SOUNDS.values().stream()
		.map(variant -> variant.adultSounds())
		.flatMap(set -> Stream.of(set.ambientSound(), set.begForFoodSound(), set.purreowSound(), set.hissSound()))
		.map(sound -> sound.value().location()).collect(Collectors.toUnmodifiableSet());
	private static final WeakHashMap<Cat, Integer> calls = new WeakHashMap<>();
	private static final RenderStateDataKey<Float> LISTEN = RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_listen");
	private record Noise(WeakReference<ClientLevel> level, long tick, Vec3 point) {}
	private static Noise noise;

	static void register() {
		ClientLifecycleEvents.CLIENT_STARTED.register(client ->
			client.getSoundManager().addListener((sound, event, range) -> hear(client, sound)));
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof CatRenderer cat) helper.register(new CatFaceLayer(cat));
		});
	}

	private CatFaceLayer(CatRenderer renderer) {
		super(renderer);
	}

	private static void hear(Minecraft client, SoundInstance sound) {
		if (!client.isSameThread() || client.level == null || sound.isRelative() || sound.isLooping()) return;
		switch (sound.getSource()) {
			case PLAYERS, BLOCKS, NEUTRAL, HOSTILE -> {}
			default -> { return; }
		}
		var level = client.level;
		long tick = level.getGameTime();
		// Cap the rate at which rapid footsteps or machinery can turn the ears.
		boolean listen = noise == null || noise.level.get() != level || tick - noise.tick >= 12;
		boolean meow = MEOWS.contains(sound.getIdentifier());
		if (!listen && !meow) return;
		var point = new Vec3(sound.getX(), sound.getY(), sound.getZ());
		if (listen) noise = new Noise(new WeakReference<>(level), tick, point);
		if (meow) {
			// A positional play-sound packet doesn't identify its source entity.
			level.getEntitiesOfClass(Cat.class, AABB.ofSize(point, 2, 2, 2)).stream()
				.min(Comparator.comparingDouble(cat -> cat.distanceToSqr(point)))
				.filter(cat -> cat.isTame() && !cat.isBaby())
				.ifPresent(cat -> calls.put(cat, cat.tickCount));
		}
	}

	static float extract(Cat cat, CatRenderState state, float partial) {
		if (noise != null && noise.level.get() == cat.level()) {
			float elapsed = cat.level().getGameTime() - noise.tick + partial;
			double distance = cat.distanceToSqr(noise.point);
			if (elapsed >= 0 && elapsed < 12 && distance > .25 && distance < 64) {
				double yaw = Math.toRadians(state.bodyRot + state.yRot);
				double side = Math.cos(yaw) * (noise.point.x - state.x) + Math.sin(yaw) * (noise.point.z - state.z);
				float swivel = Math.min(1, Math.min(elapsed / 2, (12 - elapsed) / 7));
				state.setData(LISTEN, side > 0 ? swivel : -swivel);
			}
		}
		Integer start = calls.get(cat);
		if (start == null) return 0;
		float t = cat.tickCount - start + partial;
		if (t >= 13) calls.remove(cat);
		return Math.clamp(Math.min(t / 3, (13 - t) / 8), 0, 1);
	}

	public static void ears(ModelPart head, CatRenderState state) {
		var frame = state.getData(CatMotion.FRAME);
		if (frame == null || !head.hasChild("ppc_ear1") || !head.hasChild("ppc_ear2")) return;
		float fold = frame.weight() * switch (frame.action()) {
			case WRIGGLE, WRESTLE, ZOOM -> .84f;
			case CURL, SIDE, PET, LAP -> .39f;
			case POUNCE, JUMP -> .52f;
			case STALK, WIGGLE, CHATTER, BEG, SNIFF -> -.31f;
			default -> 0;
		};
		Float listen = state.getData(LISTEN);
		float swivel = listen == null ? 0 : listen;
		for (int side = -1; side <= 1; side += 2) {
			ModelPart ear = head.getChild(side < 0 ? "ppc_ear1" : "ppc_ear2");
			float flick = Math.max(0, side * swivel);
			ear.zRot += side * (.72f * fold + .38f * flick);
			ear.xRot -= .52f * fold + .18f * frame.yawning();
			ear.yRot -= side * (.35f * fold + .92f * flick);
		}
	}

	@Override
	public void submit(PoseStack stack, SubmitNodeCollector collector, int light, CatRenderState state, float yaw, float pitch) {
		var frame = state.getData(CatMotion.FRAME);
		if (frame == null || state.isInvisible || state.isBaby) return;
		float t = frame.time();
		float lap = frame.action() == CatMotion.Action.DRINK ? beat(t, 1.65f) * frame.weight() : 0;
		float jaw = frame.weight() * switch (frame.action()) {
			case CHATTER -> .51f * beat(t, 2.4f);
			case EAT -> .47f * beat(t, .87f);
			default -> 0;
		};
		float open = Math.max(Math.max(jaw, .40f * lap), Math.max(.73f * frame.voice(), frame.yawning()));
		if (open < .015f) return;
		var model = getParentModel();
		model.setupAnim(state);
		stack.pushPose();
		model.root().translateAndRotate(stack);
		model.root().getChild("head").translateAndRotate(stack);
		collector.submitCustomGeometry(stack, RenderTypes.entityCutout(WHITE), (pose, buffer) -> {
			float bottom = 1.12f + open * 1.13f;
			strip(pose, buffer, light, .58f + .46f * open, 1.12f, bottom, -4.025f, -4.025f, 0x401623);
			strip(pose, buffer, light, .42f + .19f * open, bottom - .37f * open, bottom + 1.14f * lap,
				-4.045f, -4.045f - .74f * lap, 0xff8296);
		});
		stack.popPose();
	}

	private static float beat(float t, float speed) {
		// Match CatDailyPose so the tongue reaches the water at the bottom of each nod.
		return .5f + .5f * (float)Math.sin(t * speed);
	}

	private static void strip(PoseStack.Pose pose, VertexConsumer buffer, int light, float width,
			float top, float bottom, float zTop, float zBottom, int color) {
		for (int i = 0; i < 4; i++) {
			boolean low = i == 1 || i == 2;
			buffer.addVertex(pose, (i >= 2 ? width : -width) / 16, (low ? bottom : top) / 16, (low ? zBottom : zTop) / 16)
				.setColor(0xff000000 | color).setUv(.5f, .5f)
				.setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, 0, 0, -1);
		}
	}
}
