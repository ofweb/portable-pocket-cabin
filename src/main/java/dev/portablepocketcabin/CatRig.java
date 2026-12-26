package dev.portablepocketcabin;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.state.CatRenderState;

public record CatRig(ModelPart head, ModelPart body, ModelPart tail1, ModelPart tail2,
                     ModelPart leftFrontLeg, ModelPart rightFrontLeg,
                     ModelPart leftHindLeg, ModelPart rightHindLeg, CatRenderState state) {
	public void animate(CatMotion.Frame frame) {
		expressiveTail(frame);
		switch (frame.action()) {
			case CIRCLE, CURL, SIDE -> CatSleepPose.apply(this,frame);
			case STALK, WIGGLE, POUNCE, BAT, WRESTLE, ZOOM, JUMP -> CatPlayPose.apply(this,frame);
			case EAT, DRINK, SNIFF, SCRATCH, CHATTER -> CatDailyPose.apply(this,frame);
			case GREET, PET, ROLL, BEG, HELD, WRIGGLE, LAP -> CatSocialPose.apply(this,frame);
			default -> {}
		}
	}

	private void expressiveTail(CatMotion.Frame f) {
		float beat = state.ageInTicks;
		float w = f.weight();
		float lift = 0, speed = .082f, sweep = .14f;
		switch (f.action()) {
			case CURL, SIDE, HELD, WRIGGLE, ROLL, JUMP, POUNCE -> { return; }
			case GREET, PET, BEG -> { lift = 1.25f; sweep = .32f; }
			case STALK, WIGGLE, BAT, CHATTER, ZOOM, WRESTLE -> { speed = .43f; sweep = .5f; }
			case SNIFF, SCRATCH -> { lift = .46f; sweep = .28f; }
			default -> {}
		}
		if (lift > 0 && !state.isSitting) {
			float angle = lift * w;
			float y = tail2.y - tail1.y, z = tail2.z - tail1.z;
			float c = (float)Math.cos(angle), s = (float)Math.sin(angle);
			tail2.y = tail1.y + c*y - s*z;
			tail2.z = tail1.z + s*y + c*z;
			tail1.xRot += angle;
			tail2.xRot += angle * .72f;
		}
		tail2.yRot += w * sweep * (float)Math.sin(beat * speed);
	}
}
