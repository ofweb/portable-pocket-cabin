package dev.portablepocketcabin;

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

final class CatKneadingTest {
	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == PocketDimension.LEVEL_KEY);
		ctx.runOnClient(mc -> {
			var model = new AdultFelineModel<CatRenderState>(mc.getEntityModels().bakeLayer(ModelLayers.CAT));
			var left = model.root().getChild("left_front_leg");
			var right = model.root().getChild("right_front_leg");
			var body = model.root().getChild("body");
			var state = new CatRenderState();
			state.setData(CatKneading.TIME, 25f);
			model.setupAnim(state);
			if (left.y <= right.y || body.x <= 0) throw new AssertionError("Missing left press");
			state.setData(CatKneading.TIME, 35f);
			model.setupAnim(state);
			if (right.y <= left.y || body.x >= 0) throw new AssertionError("Missing right press");
			model.setupAnim(new CatRenderState());
			if (left.y != right.y || body.x != 0) throw new AssertionError("Pose leaked into next cat");
		});
		int id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var level = player.level();
			var spot = player.blockPosition().north(2);
			for (int i = -1; i <= 1; i++) level.setBlockAndUpdate(spot.east(i), Blocks.SPRUCE_PLANKS.defaultBlockState());
			player.teleportTo(level, player.getX(), player.getY(), player.getZ(), Set.of(), 180, 10, false);
			var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			cat.snapTo(spot.above(), 35, 0);
			cat.setYBodyRot(35);
			cat.setYHeadRot(35);
			cat.setTame(true, false);
			cat.setOwner(player);
			cat.setNoAi(true);
			if (!level.addFreshEntity(cat)) throw new AssertionError("Cat failed to spawn");
			return cat.getId();
		});
		world.getConnection().waitForChunksRender();
		ctx.waitFor(mc -> mc.level.getEntity(id) instanceof Cat cat && cat.isTame());
		ctx.getInput().pressKey(options -> options.keyToggleGui);
		ctx.waitTicks(CatKneading.SETTLE_TICKS + 5);
		checkIdle(ctx, id, "Kneading on planks");
		world.getServer().runOnServer(server -> {
			var cat = (Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id);
			for (int i = -1; i <= 1; i++)
				cat.level().setBlockAndUpdate(cat.blockPosition().below().east(i), Blocks.WOOL.red().defaultBlockState());
		});
		ctx.waitFor(mc -> active((Cat)mc.level.getEntity(id)));
		ctx.waitTicks(24);
		ctx.takeScreenshot(TestScreenshotOptions.of("knead-left").disableCounterPrefix());
		ctx.waitTicks(10);
		ctx.takeScreenshot(TestScreenshotOptions.of("knead-right").disableCounterPrefix());
		ctx.waitTicks(CatKneading.DURATION);
		checkIdle(ctx, id, "Kneading repeated");
		world.getServer().runOnServer(server -> {
			var cat = (Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id);
			cat.level().setBlockAndUpdate(cat.blockPosition().below(), Blocks.SPRUCE_PLANKS.defaultBlockState());
			cat.level().setBlockAndUpdate(cat.blockPosition(), Blocks.CARPET.blue().defaultBlockState());
			cat.setPos(cat.getX(), cat.getY() + .0625, cat.getZ());
			cat.setInSittingPose(true);
		});
		ctx.waitFor(mc -> ((Cat)mc.level.getEntity(id)).isInSittingPose());
		ctx.waitTicks(35);
		checkIdle(ctx, id, "Kneading while sitting");
		world.getServer().runOnServer(server -> ((Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id)).setInSittingPose(false));
		ctx.waitFor(mc -> ((CatStretch)mc.level.getEntity(id)).ppc$stretchTime(0) < CatStretch.DURATION);
		ctx.waitTicks(34);
		checkIdle(ctx, id, "Overlapping stretch");
		ctx.waitFor(mc -> active((Cat)mc.level.getEntity(id)));
		world.getServer().runOnServer(server -> ((Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id)).setLying(true));
		ctx.waitFor(mc -> ((Cat)mc.level.getEntity(id)).isLying());
		ctx.waitTicks(2);
		checkIdle(ctx, id, "Lying down did not interrupt kneading");
		ctx.getInput().pressKey(options -> options.keyToggleGui);
	}

	private static boolean active(Cat cat) {
		float time = ((CatKneading)cat).ppc$kneadingTime(0);
		return time >= 0 && time < CatKneading.DURATION;
	}

	private static void checkIdle(ClientGameTestContext ctx, int id, String error) {
		ctx.runOnClient(mc -> {
			if (active((Cat)mc.level.getEntity(id))) throw new AssertionError(error);
		});
	}
}
