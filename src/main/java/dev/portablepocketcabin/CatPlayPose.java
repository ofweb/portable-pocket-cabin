package dev.portablepocketcabin;

import net.minecraft.client.model.geom.ModelPart;

/** Adult feline motion layered on the tracked entity's position, gaze and gait. */
final class CatPlayPose {
	private CatPlayPose() {}

	static void apply(CatRig r, CatMotion.Frame f) {
		float t = f.time();
		float w = f.weight();
		switch (f.action()) {
			case STALK -> crouch(r, w, 0);
			case WIGGLE -> crouch(r, w, w * (float)Math.sin(t * 1.17f));
			case POUNCE, JUMP -> leap(r, f);
			case BAT -> swat(r, t, w);
			case WRESTLE -> {
				// Rear over the planted back feet, then jab twice and rock back.
				float rear = w * (.76f + .24f * (float)Math.sin(t * .63f));
				pitch(r, -.32f * rear);
				r.head().xRot += .26f * rear;
				r.leftFrontLeg().xRot -= .8f * rear;
				r.rightFrontLeg().xRot -= .8f * rear;
				swat(r, t * 1.6f, w);
			}
			case ZOOM -> {
				float bank = w * f.turn();
				r.body().zRot += .19f * bank;
				r.body().x += 1.45f * bank;
				r.head().x += .95f * bank;
				r.head().zRot += .12f * bank;
				r.tail2().yRot -= .45f * bank;
				if (f.airborne()) leap(r, f);
			}
			default -> {}
		}
	}

	// All eight parts are siblings. Rotate the chest about the hips and keep
	// the head level, as a cat tracking its target does through the jump.
	private static void pitch(CatRig r, float angle) {
		float rise = (float)Math.sin(angle);
		float pull = 1 - (float)Math.cos(angle);
		r.body().xRot += angle;
		r.body().y += 17 * rise;
		r.body().z += 17 * pull;
		r.head().y += 16 * rise;
		r.head().z += 16 * pull;
		r.leftFrontLeg().y += 12 * rise;
		r.rightFrontLeg().y += 12 * rise;
		r.leftFrontLeg().z += 12 * pull;
		r.rightFrontLeg().z += 12 * pull;
	}

	private static void crouch(CatRig r, float w, float sway) {
		// Lower the shoulders more than the hips. Hide the tops of the rigid
		// legs inside the chest rather than pushing the paws through the floor.
		r.body().y += 3.2f * w;
		r.body().xRot += .12f * w;
		r.head().y += 3.6f * w;
		r.head().z -= .6f * w;
		r.leftFrontLeg().xRot *= 1 - .52f * w;
		r.rightFrontLeg().xRot *= 1 - .52f * w;
		r.body().yRot += .075f * sway;
		r.leftHindLeg().x += .65f * sway;
		r.rightHindLeg().x += .65f * sway;
		r.tail1().y += w;
		r.tail2().y += w;
		r.tail1().x += 1.35f * sway;
		r.tail2().x += 1.35f * sway;
		r.tail2().yRot -= .32f * sway;
	}

	private static void leap(CatRig r, CatMotion.Frame f) {
		float t = f.time();
		float w = f.weight();
		boolean hunting = f.action() == CatMotion.Action.POUNCE;
		// A short pounce may stay on the ground if the target is very close.
		// Furniture jumps follow the actual ascent and descent, including drops.
		if (!f.airborne() && (!hunting || t >= 9)) {
			crouch(r, w * pulse(t, 6, 11, 16), 0);
			return;
		}
		float up = f.airborne() ? Math.clamp(f.vertical() * 2.5f, -1, 1) : 1 - t / 4.5f;
		float reach = (hunting ? 1.17f : .91f) + .47f * up;
		pitch(r, w * (-.19f * up - .1f));
		r.head().xRot += .18f * w;
		angle(r.leftFrontLeg(), -reach, w);
		angle(r.rightFrontLeg(), -.88f * reach, w);
		angle(r.leftHindLeg(), .48f + .52f * up, w);
		angle(r.rightHindLeg(), .56f + .52f * up, w);
	}

	private static void swat(CatRig r, float t, float w) {
		float cycle = t % 20;
		boolean left = cycle < 10;
		float side = left ? 1 : -1;
		float beat = cycle % 10;
		float lift = w * pulse(beat, 0, 3, 10);
		float strike = w * pulse(beat, 3, 5, 9);
		ModelPart paw = left ? r.leftFrontLeg() : r.rightFrontLeg();
		// Gather the paw just below the muzzle before reaching across the toy.
		paw.z += 2.4f * lift - 1.85f * strike;
		paw.y += .68f * lift;
		paw.xRot -= 1.46f * lift - .30f * strike;
		paw.yRot += side * (.44f * strike - .2f * lift);
		r.head().xRot += .31f * strike;
		r.head().zRot -= side * .14f * lift;
		r.body().x -= side * .5f * lift;
	}

	private static void angle(ModelPart leg, float target, float weight) {
		leg.xRot += (target - leg.xRot) * weight;
	}

	private static float pulse(float t, float start, float peak, float end) {
		float x = Math.clamp(Math.min((t - start) / (peak - start), (end - t) / (end - peak)), 0, 1);
		return x * x * (3 - 2 * x);
	}
}
