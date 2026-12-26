package dev.portablepocketcabin;

import dev.portablepocketcabin.CatMotion.Action;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.client.model.animal.feline.AdultFelineModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

final class CatMotionTest {
	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == PocketDimension.LEVEL_KEY);
		int id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var level = player.level();
			var spot = player.blockPosition().north(2);
			for (int i = -1; i <= 1; i++) level.setBlockAndUpdate(spot.east(i), Blocks.SPRUCE_PLANKS.defaultBlockState());
			player.teleportTo(level, player.getX(), player.getY(), player.getZ(), Set.of(), 180, 10, false);
			player.getInventory().clearContent();
			var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			cat.snapTo(spot.above(), 60, 0);
			cat.setYBodyRot(60);
			cat.setYHeadRot(60);
			cat.setTame(true, false);
			cat.setOwner(player);
			cat.setNoAi(true);
			if (!level.addFreshEntity(cat)) throw new AssertionError("Cat failed to spawn");
			return cat.getId();
		});
		world.getConnection().waitForChunksRender();
		ctx.waitFor(mc -> mc.level.getEntity(id) instanceof Cat cat && cat.isTame());
		ctx.getInput().pressKey(options -> options.keyToggleGui);
		ctx.runOnClient(mc -> {
			var state = new CatRenderState();
			CatMotion.extract((Cat)mc.level.getEntity(id),state,0);
			if (state.getData(CatMotion.FRAME) != null) throw new AssertionError("Unmarked cat animated");
			checkRig(new AdultFelineModel<>(mc.getEntityModels().bakeLayer(ModelLayers.CAT)));
		});
		for (Action action : Action.values()) {
			if (action == Action.PET) ctx.getInput().pressKey(options -> options.keyToggleGui);
			world.getServer().runOnServer(server -> {
				var player = world.getConnection().getServerPlayer();
				var cat = (Cat)player.level().getEntity(id);
				cat.setYRot(-58);
				cat.setYHeadRot(-58);
				cat.setYBodyRot(-58);
				cat.setInSittingPose(action == Action.LAP || action == Action.BEG);
				cat.setLying(action == Action.CURL || action == Action.SIDE);
				CatSignal.show(cat,action,100);
				if (action == Action.PET) CatStroke.begin(player,cat,false);
			});
			ctx.waitFor(mc -> {
				var cat = (Cat)mc.level.getEntity(id);
				var state = new CatRenderState();
				CatMotion.extract(cat,state,.5f);
				var frame = state.getData(CatMotion.FRAME);
				return frame != null && frame.action() == action && frame.time() >= 2 &&
					(action != Action.PET || CatStrokePose.sample(mc.player,.5f) != null);
			});
			ctx.waitTicks(switch (action) {
				case ROLL, CURL, SIDE, CIRCLE -> 18;
				case POUNCE, BAT, LAP -> 2;
				default -> 6;
			});
			ctx.takeScreenshot(TestScreenshotOptions.of("motion-" + action.name()).disableCounterPrefix());
			if (action == Action.PET) ctx.getInput().pressKey(options -> options.keyToggleGui);
		}
		ctx.getInput().pressKey(options -> options.keyToggleGui);
	}

	private static void checkRig(AdultFelineModel<CatRenderState> model) {
		var head = model.root().getChild("head");
		var ear = head.getChild("ppc_ear1");
		for (var action : Action.values()) {
			var state = new CatRenderState();
			state.isSitting = action == Action.LAP || action == Action.BEG;
			state.lieDownAmount = action == Action.CURL || action == Action.SIDE ? 1 : 0;
			for (float t = 0; t <= 120; t += .5f) {
				state.setData(CatMotion.FRAME,new CatMotion.Frame(action,t,1,0,0,.7f,t < 8,.35f-.08f*t));
				model.setupAnim(state);
				if (action == Action.WRIGGLE && ear.zRot == 0) throw new AssertionError("Ears did not fold");
				if (action == Action.PET && t == 10 && head.zRot >= 0) throw new AssertionError("Missing lean");
				if (!Float.isFinite(head.xRot + head.yRot + head.zRot + head.x + head.y + head.z))
					throw new AssertionError(action + " invalid head pose at " + t);
			}
		}
		model.setupAnim(new CatRenderState());
		if (ear.zRot != 0 || head.zRot != 0) throw new AssertionError("Leaked pose to next cat");
	}
}
