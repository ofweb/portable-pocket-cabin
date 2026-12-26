package dev.portablepocketcabin;

import net.minecraft.client.model.geom.ModelPart;

final class CatDailyPose {
	static void apply(CatRig r, CatMotion.Frame f) {
		float w = f.weight(), t = f.time();
		var head = r.head();
		switch (f.action()) {
			case EAT, DRINK -> {
				boolean water = f.action() == CatMotion.Action.DRINK;
				float bob = w * (float)Math.sin(t * (water ? 1.65 : .87));
				head.xRot += (.91f - head.xRot) * w + .08f * bob;
				head.y += (water ? 4.1f : 3.8f) * w + .31f * bob;
				head.z -= 1.2f * w;
				if (!r.state().isSitting) {
					r.body().xRot += .14f * w;
					r.body().y += 2.2f * w;
				}
			}
			case SNIFF -> {
				float inhale = (float)Math.sin(t * 1.47) * w;
				head.z -= 1.1f * w + .23f * inhale;
				head.y += w * (1 + (float)Math.cos(t * .16)) + .13f * inhale;
				head.zRot += .17f * w * (float)Math.sin(.18 * t);
			}
			case CHATTER -> {
				head.xRot += .042f * w * (float)Math.sin(2.4 * t);
				head.z -= .86f * w;
			}
			case SCRATCH -> {
				float lift = w * (.92f + .08f * (float)Math.cos(t * 1.3));
				r.body().xRot -= .48f * lift;
				r.body().y -= 7.4f * lift;
				r.body().z += 1.9f * lift;
				head.y -= 7 * lift;
				head.z += 2 * lift;
				float stroke = (float)Math.sin(t * .65);
				rake(r.leftFrontLeg(), w, stroke);
				rake(r.rightFrontLeg(), w, -stroke);
			}
			default -> {}
		}
	}

	private static void rake(ModelPart leg, float w, float stroke) {
		leg.y -= (5 + stroke) * w;
		leg.z += 1.45f * w;
		leg.xRot += (-1.65f - leg.xRot - .38f * stroke) * w;
	}
}
