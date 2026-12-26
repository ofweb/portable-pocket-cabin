package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

final class CatGroomingTest {
	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == PocketDimension.LEVEL_KEY);
		int id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var level = player.level();
			var spot = player.blockPosition().north(2);
			for (int i = -1; i <= 1; i++) level.setBlockAndUpdate(spot.east(i), Blocks.SPRUCE_PLANKS.defaultBlockState());
			player.teleportTo(level, player.getX(), player.getY(), player.getZ(), Set.of(), 180, 10, false);
			var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			cat.snapTo(spot.above(), 60, 0);
			cat.setYBodyRot(60);
			cat.setYHeadRot(60);
			cat.setTame(true, false);
			cat.setOwner(player);
			cat.setNoAi(true);
			cat.setInSittingPose(true);
			if (!level.addFreshEntity(cat)) throw new AssertionError("Cat failed to spawn");
			return cat.getId();
		});
		world.getConnection().waitForChunksRender();
		ctx.waitFor(mc -> mc.level.getEntity(id) instanceof Cat cat && cat.isInSittingPose() && cat.isTame());
		ctx.getInput().pressKey(options -> options.keyToggleGui);
		ctx.waitTicks(15);
		assertIdle(ctx, id);
		capture(ctx, "seated");
		ctx.waitFor(mc -> ((CatGrooming)mc.level.getEntity(id)).ppc$groomTime(0) < CatGrooming.DURATION);
		ctx.waitTicks(14);
		ctx.runOnClient(mc -> {
			var cat = mc.level.getEntity(id);
			if (((CatGrooming)cat).ppc$groomTime(0) >= CatGrooming.DURATION ||
				((CatStretch)cat).ppc$stretchTime(0) < CatStretch.DURATION)
				throw new AssertionError("Expected grooming without stretching");
		});
		capture(ctx, "lick");
		ctx.waitTicks(19);
		capture(ctx, "wash");
		ctx.waitTicks(50);
		assertIdle(ctx, id);
		capture(ctx, "finished");

		// Renew the sitting pose, then interrupt the next wash with a stand.
		sit(world, id, false);
		ctx.waitFor(mc -> !((Cat)mc.level.getEntity(id)).isInSittingPose());
		ctx.waitTicks(2);
		sit(world, id, true);
		ctx.waitFor(mc -> ((CatGrooming)mc.level.getEntity(id)).ppc$groomTime(0) < CatGrooming.DURATION);
		ctx.waitTicks(18);
		sit(world, id, false);
		ctx.waitFor(mc -> !((Cat)mc.level.getEntity(id)).isInSittingPose());
		ctx.waitTicks(2);
		assertIdle(ctx, id);
		ctx.waitFor(mc -> ((CatStretch)mc.level.getEntity(id)).ppc$stretchTime(0) < CatStretch.DURATION);
		assertIdle(ctx, id);
		ctx.getInput().pressKey(options -> options.keyToggleGui);
	}

	private static void assertIdle(ClientGameTestContext ctx, int id) {
		ctx.runOnClient(mc -> {
			if (((CatGrooming)mc.level.getEntity(id)).ppc$groomTime(0) < CatGrooming.DURATION)
				throw new AssertionError("Unexpected grooming pose");
		});
	}

	private static void sit(TestSingleplayerContext world, int id, boolean sitting) {
		world.getServer().runOnServer(server ->
			((Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id)).setInSittingPose(sitting));
	}

	private static void capture(ClientGameTestContext ctx, String pose) {
		ctx.takeScreenshot(TestScreenshotOptions.of("groom-" + pose).disableCounterPrefix());
	}
}
