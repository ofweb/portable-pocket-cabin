package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.animal.feline.Cat;

public final class CatMotion {
	public interface Landing {
		int ppc$landingAge();
	}

	public enum Action {
		IDLE, GREET, PET, ROLL, BEG, STALK, WIGGLE, POUNCE, BAT, WRESTLE, ZOOM, CIRCLE,
		CURL, SIDE, EAT, DRINK, SNIFF, SCRATCH, JUMP, HELD, WRIGGLE, LAP, CHATTER
	}
	public record Frame(Action action, float time, float weight, float voice, float yawning,
	                    float turn, boolean airborne, float vertical) {}
	public static final RenderStateDataKey<Frame> FRAME = RenderStateDataKey.create(() -> "portable_pocket_cabin:cat_motion");

	public static void extract(Cat cat, CatRenderState state, float partial) {
		var cue = CatSignal.get(cat);
		if (cue == null || cat.isBaby() || !cat.isAlive() || cat.isPassenger() || cat.hurtTime > 0 || cat.isInWater()) return;
		float t = Math.max(0, cat.level().getGameTime() - cue.start() + partial);
		Action action = t < cue.duration() ? cue.action() : Action.IDLE;
		if (cat.isLying() && action != Action.CURL && action != Action.SIDE)
			action = (cat.getId() & 1) == 0 ? Action.CURL : Action.SIDE;
		float dy = (float)(cat.getY() - cat.yo);
		boolean air = !cat.onGround() && Math.abs(dy) > .005f;
		int landed = ((Landing)cat).ppc$landingAge();
		if (!cat.isInSittingPose() && (action == Action.IDLE || action == Action.GREET)
			&& (air || landed < 10)) {
			action = Action.JUMP;
			t = air ? 0 : 6 + landed + partial;
		}
		float strength = action == Action.IDLE || action == Action.JUMP ? 1 :
			Math.clamp(Math.min(t, cue.duration() - t) / 4f, 0, 1);
		float yawn = action == Action.CIRCLE ? Math.clamp(Math.min(t-14,32-t)/6f,0,1) : 0;
		float turn = Math.clamp(Mth.wrapDegrees(cat.yBodyRot-cat.yBodyRotO)/24f,-1,1);
		state.setData(FRAME, new Frame(action,t,strength,CatFaceLayer.extract(cat,state,partial),yawn,turn,air,dy));
		if (cat.isLying() || yawn > 0) state.setData(CatBlink.CLOSURE, Math.max(state.lieDownAmount,yawn));
	}

	public static boolean busy(CatRenderState state) {
		var frame = state.getData(FRAME);
		return frame != null && frame.action != Action.IDLE;
	}
}
