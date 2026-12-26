package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.Set;

final class CatBlinkTest {
	static void run(ClientGameTestContext ctx, TestSingleplayerContext world) {
		if (CatBlink.closure(-1) != 0 || CatBlink.closure(0) != 0 || CatBlink.closure(9) != 1
			|| CatBlink.closure(15) != 1 || CatBlink.closure(28) != 0 || CatBlink.closure(29) != 0
			|| Math.abs(CatBlink.closure(4.5f) - .5f) > .001f || Math.abs(CatBlink.closure(21.5f) - .5f) > .001f)
			throw new AssertionError("Unexpected eyelid easing");
		ctx.waitFor(mc -> mc.level != null && mc.level.dimension() == PocketDimension.LEVEL_KEY);
		int id = world.getServer().computeOnServer(server -> {
			var player = world.getConnection().getServerPlayer();
			var level = player.level();
			var spot = player.blockPosition().north(2);
			level.setBlockAndUpdate(spot, Blocks.SPRUCE_PLANKS.defaultBlockState());
			player.teleportTo(level, spot.getX()+.5, spot.getY(), spot.getZ()+2, Set.of(), 180, 8, false);
			var cat = EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND);
			cat.snapTo(spot.above(), 0, 0);
			cat.setYBodyRot(0);
			cat.setYHeadRot(0);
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
		ctx.waitTicks(10);
		ctx.waitFor(mc -> ((CatBlink)mc.level.getEntity(id)).ppc$blinkTick() < -5);
		capture(ctx, "open");
		ctx.waitFor(mc -> CatBlink.closure(((CatBlink)mc.level.getEntity(id)).ppc$blinkTick()) == 1);
		capture(ctx, "closed");
		ctx.waitFor(mc -> ((CatBlink)mc.level.getEntity(id)).ppc$blinkTick() < 0);
		capture(ctx, "reopened");
		world.getServer().runOnServer(server -> ((Cat)server.getLevel(PocketDimension.LEVEL_KEY).getEntity(id)).setLying(true));
		ctx.waitFor(mc -> ((Cat)mc.level.getEntity(id)).isLying());
		ctx.waitTicks(3);
		ctx.runOnClient(mc -> {
			if (((CatBlink)mc.level.getEntity(id)).ppc$blinkTick() != CatBlink.DURATION)
				throw new AssertionError("Blink while lying down");
		});
		ctx.getInput().pressKey(options -> options.keyToggleGui);
	}

	private static void capture(ClientGameTestContext ctx, String pose) {
		ctx.takeScreenshot(TestScreenshotOptions.of("cat-blink-" + pose).disableCounterPrefix());
	}
}
