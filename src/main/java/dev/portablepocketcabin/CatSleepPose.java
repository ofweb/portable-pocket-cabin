package dev.portablepocketcabin;

import net.minecraft.client.model.geom.ModelPart;

/** Adult cat settling, breathing and dreaming. The renderer rolls the whole rig onto its side. */
final class CatSleepPose {
	private CatSleepPose() {}

	static void apply(CatRig r, CatMotion.Frame f) {
		switch (f.action()) {
			case CIRCLE -> circle(r, f.time(), f.weight());
			case CURL, SIDE -> sleep(r, f.time(), f.weight() * r.state().lieDownAmount,
				f.action() == CatMotion.Action.CURL);
			default -> {}
		}
		// Raise the chin with the jaw opening. Leave the neck free to follow the player's gaze.
		float yawn = f.yawning();
		r.head().xRot -= .56f * yawn;
		r.head().y -= .84f * yawn;
		r.head().z += .46f * yawn;
	}

	private static void circle(CatRig r, float t, float w) {
		// Body yaw follows the server. Shift weight between diagonal pairs on the spot.
		float step = (float)Math.sin(t * Math.PI / 4) * w;
		float settle = ease((t - 21) / 11) * w;
		r.head().yRot += (.48f - r.head().yRot) * w;
		r.head().xRot += (.34f - r.head().xRot) * w;
		r.head().y += .8f * w + .45f * Math.abs(step) + settle;
		r.body().y += settle;
		r.body().x += .34f * step;
		r.tail1().y += settle;
		r.tail2().y += settle;
		tread(r.leftFrontLeg(), step, settle);
		tread(r.rightFrontLeg(), -step, settle);
		tread(r.leftHindLeg(), -step, settle);
		tread(r.rightHindLeg(), step, settle);
	}

	private static void tread(ModelPart leg, float step, float settle) {
		leg.xRot += .26f * step;
		leg.y -= .78f * Math.max(0, step);
		leg.yScale -= .09f * settle;
		leg.y += .54f * settle;
	}

	private static void sleep(CatRig r, float t, float weight, boolean curl) {
		float w = weight * ease(t / 16);
		// In the rolled frame +X points down at the bed and +Y extends out from the belly.
		// Keep the lower flank planted as the ribcage expands.
		float breath = (.5f + .5f * (float)Math.sin(t * .14f)) * w;
		float dream = twitch(t % 187 - 94) + .55f * twitch(t % 187 - 100);
		ModelPart body = r.body();
		body.xScale += .052f * breath;
		body.x -= .104f * breath;
		body.zScale += .024f * breath;
		// Shorten the projected length of the rigid spine as the head folds around the chest.
		if (curl) {
			body.yScale -= .16f * w;
			body.z += 1.76f * w;
		}
		ModelPart head = r.head();
		head.xRot += ((curl ? 1.87f : .45f) - head.xRot) * w;
		head.yRot += (.09f - head.yRot) * w;
		head.zRot += (.07f - head.zRot) * w;
		head.x -= .12f * breath + .31f * w;
		head.y += ((curl ? 19 : 16) - head.y) * w;
		head.z += ((curl ? -4.85f : -8.7f) - head.z) * w;

		// Fold both paws beneath the chin, or let the lower one reach past the nose.
		paw(r.leftFrontLeg(), w, curl ? 1.7f : -1.7f, curl ? -.47f : -1.09f);
		paw(r.rightFrontLeg(), w, curl ? 2 : -1, (curl ? -.34f : -.73f) - .21f * dream);
		paw(r.leftHindLeg(), w, curl ? 1.35f : 4, curl ? -1.04f : -.28f);
		paw(r.rightHindLeg(), w, curl ? 1.5f : 4, (curl ? -.95f : .2f) + .13f * dream);

		// Wrap the tail around the tucked feet, keeping the tip hinged to the moving base.
		ModelPart base = r.tail1(), tip = r.tail2();
		base.z += ((curl ? 5 : 8) - base.z) * w;
		base.xRot += ((curl ? .09f : .64f) - base.xRot) * w;
		tip.y += (base.y + 8 * (float)Math.cos(base.xRot) - tip.y) * w;
		tip.z += (base.z + 8 * (float)Math.sin(base.xRot) - tip.z) * w;
		tip.xRot += ((curl ? -1.44f : -.69f) - tip.xRot + .18f * twitch(t % 131 - 78)) * w;
	}

	private static void paw(ModelPart leg, float w, float z, float pitch) {
		leg.z += (z - leg.z) * w;
		leg.xRot += (pitch - leg.xRot) * w;
		leg.zRot *= 1 - w;
	}

	private static float twitch(float t) {
		return ease(t / 1.5f) - ease((t - 1.5f) / 3);
	}

	private static float ease(float t) {
		float x = Math.clamp(t, 0, 1);
		return x * x * (3 - 2 * x);
	}
}
