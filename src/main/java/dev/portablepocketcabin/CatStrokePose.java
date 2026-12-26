package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.animal.feline.Cat;

/** Both views share one sweep and a small lift on the return. */
public record CatStrokePose(float weight, float sweep, float lift, float pitch) {
	public static final RenderStateDataKey<CatStrokePose> KEY =
		RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_stroke");

	public static CatStrokePose sample(Avatar player, float partial) {
		var stroke = CatStroke.get(player);
		if (stroke == null || !player.getMainHandItem().isEmpty() || player.isUsingItem()
			|| player.isSpectator() || !player.isAlive() || player.swinging) return null;
		long now = player.level().getGameTime();
		float age = now - stroke.start() + partial;
		float remaining = 20 - (now - stroke.refreshed()) - partial;
		if (age < 0 || remaining <= 0 || !(player.level().getEntity(stroke.target()) instanceof Cat cat)
			|| !cat.isAlive() || player.distanceToSqr(cat) > 36 || CatSignal.get(cat) == null) return null;
		float w = Math.min(1, Math.min(age, remaining) / 4);
		double phase = age * Math.PI / 8;
		double height = player.getEyeY() - .22 - cat.getEyeY();
		float pitch = (float)Math.atan2(cat.position().subtract(player.position()).horizontalDistance(), height);
		return new CatStrokePose(w*w*(3-2*w), (float)Math.cos(phase), Math.max(0, -(float)Math.sin(phase)),
			Math.clamp(pitch, .36f, 1.65f));
	}
}
