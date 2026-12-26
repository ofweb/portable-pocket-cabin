package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

final class CatStretchTest {
	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == PocketDimension.LEVEL_KEY);
		int id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var level = player.level();
			var spot = player.blockPosition().north(2);
			for (int i = -1; i <= 1; i++) level.setBlockAndUpdate(spot.east(i), Blocks.SPRUCE_PLANKS.defaultBlockState());
			player.teleportTo(level, player.getX(), player.getY(), player.getZ(), Set.of(), 180, 10, false);
			var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			cat.snapTo(spot.above(), 75, 0);
			cat.setYBodyRot(75);
			cat.setYHeadRot(75);
			cat.setTame(true, false);
			cat.setOwner(player);
			cat.setNoAi(true);
			cat.setLying(true);
			if (!level.addFreshEntity(cat)) throw new AssertionError("Cat failed to spawn");
			return cat.getId();
		});
		world.getConnection().waitForChunksRender();
		ctx.waitFor(mc -> mc.level.getEntity(id) instanceof Cat cat && cat.isLying() && cat.isTame());
		ctx.getInput().pressKey(options -> options.keyToggleGui);
		ctx.waitTicks(25);
		capture(ctx, "sleep");
		world.getServer().runOnServer(server -> ((Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id)).setLying(false));
		ctx.waitFor(mc -> ((CatStretch)mc.level.getEntity(id)).ppc$stretchTime(0) < CatStretch.DURATION);
		ctx.waitTicks(17);
		capture(ctx, "bow");
		ctx.waitTicks(16);
		capture(ctx, "lift");
		ctx.waitTicks(15);
		ctx.runOnClient(mc -> {
			if (((CatStretch)mc.level.getEntity(id)).ppc$stretchTime(0) < CatStretch.DURATION)
				throw new AssertionError("Stretch repeated or did not finish");
		});
		capture(ctx, "stand");

		// The repeatable sit/stand trigger should also yield to a new sitting pose.
		sit(world, id, true);
		ctx.waitFor(mc -> ((Cat)mc.level.getEntity(id)).isInSittingPose());
		ctx.waitTicks(22);
		sit(world, id, false);
		ctx.waitFor(mc -> ((CatStretch)mc.level.getEntity(id)).ppc$stretchTime(0) < CatStretch.DURATION);
		sit(world, id, true);
		ctx.waitFor(mc -> ((Cat)mc.level.getEntity(id)).isInSittingPose());
		ctx.waitTicks(2);
		ctx.runOnClient(mc -> {
			if (((CatStretch)mc.level.getEntity(id)).ppc$stretchTime(0) < CatStretch.DURATION)
				throw new AssertionError("Sitting failed to interrupt the animation");
		});
		ctx.getInput().pressKey(options -> options.keyToggleGui);
	}

	private static void sit(TestSingleplayerContext world, int id, boolean sitting) {
		world.getServer().runOnServer(server ->
			((Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id)).setInSittingPose(sitting));
	}

	private static void capture(ClientGameTestContext ctx, String pose) {
		ctx.takeScreenshot(TestScreenshotOptions.of("cat-" + pose).disableCounterPrefix());
	}
}
