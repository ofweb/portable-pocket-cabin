package dev.portablepocketcabin;

import net.minecraft.client.model.geom.ModelPart;

/** Short contact gestures. Distances are in the adult model's local pixels. */
final class CatSocialPose {
	private CatSocialPose() {}

	static void apply(CatRig r, CatMotion.Frame f) {
		float t = f.time(), w = f.weight();
		switch (f.action()) {
			case GREET -> {
				// Press the cheek in first. The shoulder follows as the head brushes past.
				float brush = pulse(t, 0, 9, 20, 33) * w;
				float shoulder = pulse(t, 6, 16, 24, 36) * w;
				r.head().x += 1.7f * brush;
				r.head().y -= .78f * brush;
				r.head().z += (.86f * shoulder - .65f * brush);
				r.head().zRot += .55f * brush;
				r.head().yRot += (.42f - r.head().yRot) * brush;
				r.body().x += .72f * shoulder;
				r.leftFrontLeg().zRot += .071f * shoulder;
				r.rightFrontLeg().zRot += .071f * shoulder;
				r.leftFrontLeg().x += .71f * shoulder;
				r.rightFrontLeg().x += .71f * shoulder;
			}
			case PET -> {
				float bump = pulse(t, 0, 6, 8, 15) * w;
				float lean = pulse(t, 4, 10, 14, 20) * w;
				r.head().z -= .78f * bump;
				r.head().y -= 1.24f * bump + .38f * lean;
				r.head().xRot += (-.47f - r.head().xRot) * bump;
				r.head().x += .86f * lean;
				r.head().zRot -= .45f * lean;
				r.body().y -= .55f * bump;
				r.body().x += .45f * lean;
			}
			case ROLL -> roll(r, t, w);
			case BEG -> {
				float lift = pulse(t % 36, 1, 10, 22, 32) * w;
				var paw = r.rightFrontLeg();
				paw.z += 2.4f * lift;
				paw.xRot += (-1.24f - paw.xRot + .12f * sin(t * .69f)) * lift;
				paw.yRot -= .14f * lift;
				r.body().x += .56f * lift;
				r.head().xRot += (-.53f - r.head().xRot) * lift;
				r.head().zRot += .23f * lift;
			}
			case HELD, WRIGGLE -> held(r, t, w, f.action() == CatMotion.Action.WRIGGLE);
			case LAP -> {
				// Reach over the knee, push from the rear paws, then relax into the seat.
				float reach = pulse(t, 0, 4, 6, 12) * w;
				float spring = pulse(t, 2, 7, 8, 14) * w;
				float land = pulse(t, 10, 14, 15, 21) * w;
				r.leftFrontLeg().xRot -= .95f * reach;
				r.rightFrontLeg().xRot -= .72f * reach;
				r.leftHindLeg().xRot += .64f * reach;
				r.rightHindLeg().xRot += .64f * reach;
				shift(r, -2.35f * spring + .65f * land, 2.5f * reach);
				r.head().y += (.57f + .12f * sin(t * .17f)) * w;
				r.head().zRot += .13f * w;
			}
			default -> {}
		}
	}

	private static void roll(CatRig r, float t, float weight) {
		float tuck = pulse(t, 0, 9, 43, 52) * weight;
		float back = pulse(t, 6, 20, 32, 46) * weight;
		float rock = pulse(t, 19, 23, 29, 34) * sin(t * .53f) * weight;
		float angle = 3.14f * back + .22f * rock;
		float c = (float)Math.cos(angle), s = sin(angle);
		float y = 17 + 3.65f * tuck;
		float kick = pulse(t, 12, 21, 31, 40) * sin(t * .76f) * weight;
		r.head().xRot += (.26f - r.head().xRot) * tuck;
		r.head().yRot *= 1 - tuck;
		r.head().y += 1.85f * back; // Keep the ears above the floor when belly-up.
		r.leftFrontLeg().xRot -= 1.36f * tuck - .56f * back + .23f * kick;
		r.rightFrontLeg().xRot -= 1.36f * tuck - .56f * back - .23f * kick;
		r.leftHindLeg().xRot -= 1.17f * tuck - .42f * back - .25f * kick;
		r.rightHindLeg().xRot -= 1.17f * tuck - .42f * back + .25f * kick;
		tail(r, 1.31f, 1.68f, tuck);
		// The parts are siblings. Rotate their pivots together about the spine.
		rotate(r.head(), c, s, y, angle);
		rotate(r.body(), c, s, y, angle);
		rotate(r.leftFrontLeg(), c, s, y, angle);
		rotate(r.rightFrontLeg(), c, s, y, angle);
		rotate(r.leftHindLeg(), c, s, y, angle);
		rotate(r.rightHindLeg(), c, s, y, angle);
		rotate(r.tail1(), c, s, y, angle);
		rotate(r.tail2(), c, s, y, angle);
	}

	private static void rotate(ModelPart p, float c, float s, float y, float angle) {
		float x = p.x, dy = p.y - 17;
		p.x = x * c - dy * s;
		p.y = y + x * s + dy * c;
		p.zRot += angle;
	}

	private static void held(CatRig r, float t, float w, boolean restless) {
		float kick = restless ? sin(t * .82f) * w : 0;
		float sway = sin(t * (restless ? .47f : .14f)) * w;
		// Tip down from the supporting forearm and let the hind feet hang freely.
		r.body().xRot -= .25f * w;
		r.body().x += .46f * sway;
		r.head().xRot += (-.14f - r.head().xRot) * w;
		r.head().yRot += .32f * sway;
		r.leftFrontLeg().xRot += (-.27f - r.leftFrontLeg().xRot) * w + .42f * kick;
		r.rightFrontLeg().xRot += (-.27f - r.rightFrontLeg().xRot) * w - .42f * kick;
		r.leftHindLeg().y += 3.3f * w;
		r.rightHindLeg().y += 3.3f * w;
		r.leftHindLeg().xRot += (.19f - r.leftHindLeg().xRot) * w - .54f * kick;
		r.rightHindLeg().xRot += (.19f - r.rightHindLeg().xRot) * w + .54f * kick;
		r.tail1().y += 4.1f * w;
		tail(r, .58f, .34f + .32f * sway, w);
		shift(r, 1.8f * w + .38f * sway, 0);
	}

	private static void tail(CatRig r, float pitch, float tipPitch, float w) {
		var base = r.tail1();
		var tip = r.tail2();
		base.xRot += (pitch - base.xRot) * w;
		tip.y += (base.y + 8 * (float)Math.cos(base.xRot) - tip.y) * w;
		tip.z += (base.z + 8 * sin(base.xRot) - tip.z) * w;
		tip.xRot += (tipPitch - tip.xRot) * w;
	}

	private static void shift(CatRig r, float dy, float dz) {
		move(r.head(), dy, dz);
		move(r.body(), dy, dz);
		move(r.leftFrontLeg(), dy, dz);
		move(r.rightFrontLeg(), dy, dz);
		move(r.leftHindLeg(), dy, dz);
		move(r.rightHindLeg(), dy, dz);
		move(r.tail1(), dy, dz);
		move(r.tail2(), dy, dz);
	}

	private static void move(ModelPart p, float dy, float dz) {
		p.y += dy;
		p.z += dz;
	}

	private static float sin(float t) { return (float)Math.sin(t); }

	private static float pulse(float t, int start, int peak, int release, int end) {
		float x = Math.clamp(Math.min((t - start) / (peak - start), (end - t) / (end - release)), 0, 1);
		return x * x * (3 - 2 * x);
	}
}
