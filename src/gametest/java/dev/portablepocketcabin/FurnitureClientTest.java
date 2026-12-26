package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

import static dev.portablepocketcabin.CabinFurniture.*;

final class FurnitureClientTest {
	private static void place(ServerLevel level, int x, int y, int z, Block block, Direction front) {
		var pos = new BlockPos(x, 180 + y, z);
		var state = block.defaultBlockState();
		if (state.hasProperty(FurnitureBlock.FACING)) state = state.setValue(FurnitureBlock.FACING, front);
		level.setBlockAndUpdate(pos, Block.updateFromNeighbourShapes(state, level, pos));
	}

	private static void build(ServerLevel level) {
		var south = Direction.SOUTH;
		for (int x = -10; x <= 10; x++) {
			for (int z = -2; z <= 9; z++) place(level,x,-1,z,Blocks.SPRUCE_PLANKS,south);
			for (int y = 0; y <= 5; y++) place(level,x,y,-1,
				x % 5 == 0 ? Blocks.STRIPPED_DARK_OAK_LOG : Blocks.OAK_PLANKS,south);
		}
		place(level,-3,0,0,SOFA,south);
		place(level,-2,0,0,SOFA,south);
		place(level,-1,0,0,SOFA,south);
		place(level,-3,2,0,WALL_SHELF,south);
		place(level,-2,2,0,WALL_SHELF,south);
		place(level,-3,3,0,Blocks.POTTED_POPPY,south);
		place(level,-2,3,0,Blocks.LANTERN,south);
		place(level,0,0,0,FireplaceBlock.FIREPLACE,south);
		place(level,0,1,0,Blocks.POTTED_FERN,south);
		place(level,1,0,0,BOOKSHELF,south);
		place(level,1,1,0,BOOKSHELF,south);
		place(level,2,0,0,BEDSIDE_TABLE,south);
		place(level,2,1,0,Blocks.LANTERN,south);
		place(level,3,0,0,ROCKING_CHAIR,Direction.WEST);
		place(level,-3,0,2,ARMCHAIR,Direction.EAST);
		for (int x = -2; x < 1; x++)
			for (int z = 1; z < 3; z++) place(level,x,0,z,RUG,south);
		for (int x = 1; x <= 2; x++) {
			place(level,x,0,2,DINING_TABLE,south);
			place(level,x,0,3,BENCH,Direction.NORTH);
		}
		place(level,1,1,2,Blocks.POTTED_DANDELION,south);
		place(level,3,0,2,DINING_CHAIR,Direction.WEST);
	}

	static void run(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			world.getServer().runOnServer(server -> {
				var p = world.getConnection().getServerPlayer();
				build(server.overworld());
				server.overworld().setBlockAndUpdate(new BlockPos(0,180,6), Blocks.SPRUCE_PLANKS.defaultBlockState());
				p.teleportTo(server.overworld(), .5, 181, 6.5, Set.of(), 180, 17, false);
			});
			context.waitFor(mc -> mc.level.getBlockState(new BlockPos(-2,180,0)).is(SOFA));
			context.runOnClient(mc -> mc.gui.hud.toggle());
			context.waitTicks(35);
			context.takeScreenshot(TestScreenshotOptions.of("furniture").disableCounterPrefix());
			world.getServer().runOnServer(server -> {
				var p = world.getConnection().getServerPlayer();
				p.teleportTo(server.overworld(), 5.2, 180, 4.5, Set.of(), 128, 14, false);
				server.overworld().removeBlock(new BlockPos(0,180,6), false);
			});
			context.waitTicks(10);
			context.takeScreenshot(TestScreenshotOptions.of("furniture-dining").disableCounterPrefix());
			var pos = new BlockPos(0,180,4);
			for (var block : new Block[]{ARMCHAIR,SOFA,ROCKING_CHAIR,DINING_CHAIR,BENCH}) {
				world.getServer().runOnServer(server -> {
					var level = server.overworld();
					var p = world.getConnection().getServerPlayer();
					p.teleportTo(level, .5, 180, 5.5, Set.of(), 180, 20, false);
					p.getInventory().clearContent();
					place(level,0,0,4,block,Direction.SOUTH);
					level.getBlockState(pos).useWithoutItem(level,p,
						new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false));
					if (!(p.getVehicle() instanceof FurnitureSeat)) throw new AssertionError("Mount " + block);
				});
				context.waitFor(mc -> mc.player.getVehicle() instanceof FurnitureSeat);
				context.waitFor(mc -> mc.player.getDirection() == Direction.SOUTH);
				context.waitTicks(4);
				if (block == ROCKING_CHAIR) {
					context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
					context.waitTicks(24);
					context.takeScreenshot(TestScreenshotOptions.of("furniture-seat").disableCounterPrefix());
					context.runOnClient(mc -> mc.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
				}
				world.getServer().runOnServer(server -> {
					if (block == SOFA) server.overworld().removeBlock(pos,false);
					else world.getConnection().getServerPlayer().stopRiding();
				});
				context.waitFor(mc -> !mc.player.isPassenger());
				context.waitTicks(3);
				world.getServer().runOnServer(server -> {
					var p = world.getConnection().getServerPlayer();
					if (!server.overworld().getEntitiesOfClass(FurnitureSeat.class,new AABB(pos)).isEmpty()
						|| !p.blockPosition().equals(pos.south())) throw new AssertionError("Dismount " + block + " at " + p.position());
				});
			}
		}
	}
}
