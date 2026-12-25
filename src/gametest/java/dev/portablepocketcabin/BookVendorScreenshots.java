package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;

import java.util.Set;

final class BookVendorScreenshots {
	static void capture(ClientGameTestContext context) {
		try (var world = context.worldBuilder().create()) {
			BlockPos stall = world.getServer().computeOnServer(server -> {
				var player = world.getConnection().getServerPlayer();
				var level = player.level();
				var pos = player.blockPosition().atY(180);
				for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++)
					level.setBlockAndUpdate(pos.offset(x, -1, z), Blocks.OAK_PLANKS.defaultBlockState());
				level.setBlockAndUpdate(pos, BookVendors.BOOKSTALL.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.SOUTH));
				player.teleportTo(level, pos.getX() + 1, pos.getY(), pos.getZ() + 3.5, Set.of(), 180, 14, false);
				player.getInventory().clearContent();
				player.getInventory().add(new ItemStack(Items.EMERALD, 64));
				var vendor = EntityTypes.VILLAGER.create(level, EntitySpawnReason.STRUCTURE);
				vendor.snapTo(pos.east(), 0, 0);
				vendor.setNoAi(true);
				BookVendors.assign(vendor, pos);
				vendor.setVillagerData(vendor.getVillagerData().withLevel(4));
				level.addFreshEntity(vendor);
				return pos;
			});
			world.getConnection().waitForClientboundPackets();
			world.getConnection().waitForChunksRender();
			context.waitTicks(10);
			context.runOnClient(client -> client.gui.toastManager().clear());
			context.takeScreenshot(TestScreenshotOptions.of("bookstall-vendor").disableCounterPrefix());
			world.getServer().runOnServer(server -> BookOrderMenu.open(world.getConnection().getServerPlayer(), stall));
			world.getConnection().waitForClientboundPackets();
			context.waitFor(client -> client.player.containerMenu instanceof BookOrderMenu orders && orders.tier() == 4);
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("bookstall-order").disableCounterPrefix());
			context.runOnClient(client -> client.gameMode.handleInventoryButtonClick(client.player.containerMenu.containerId, BookOrderMenu.BUY));
			world.getConnection().waitForServerboundPackets();
			world.getConnection().waitForClientboundPackets();
			context.waitFor(client -> client.player.containerMenu instanceof BookOrderMenu orders && orders.pending() == 1 && orders.emeralds() == 28);
			context.waitTicks(3);
			context.takeScreenshot(TestScreenshotOptions.of("bookstall-paid").disableCounterPrefix());
			world.getServer().runOnServer(server -> {
				var player = world.getConnection().getServerPlayer();
				player.closeContainer();
				player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "time set noon");
				server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "weather clear");
			});
			for (boolean shop : new boolean[]{false, true}) {
				world.getServer().runOnServer(server -> {
					var player = world.getConnection().getServerPlayer();
					var level = player.level();
					var center = stall.offset(shop ? -24 : 24, 0, 0);
					for (int x = -25; x <= 16; x++) for (int z = -26; z <= 15; z++) {
						int path = z - (shop ? 6 : 3);
						level.setBlock(center.offset(x, 0, z), (Math.abs(path) <= 1 ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK).defaultBlockState(), 2);
					}
					var piece = new BookVillagePiece(center, Direction.SOUTH, "plains", shop);
					var box = piece.getBoundingBox();
					piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(),
						level.getRandom(), box, ChunkPos.containing(center), center);
					var villagers = level.getEntitiesOfClass(Villager.class, AABB.of(box));
					if (villagers.size() != (shop ? 2 : 1)) throw new AssertionError("Wrong village vendor count");
					villagers.forEach(v -> v.setNoAi(true));
					player.teleportTo(level, center.getX() + (shop ? 5.5 : 3), center.getY() + (shop ? 4 : 2),
						center.getZ() + (shop ? 10.5 : 5.5), Set.of(), 154, 13, false);
				});
				world.getConnection().waitForClientboundPackets();
				world.getConnection().waitForChunksRender();
				context.waitTicks(10);
				context.runOnClient(client -> client.gui.toastManager().clear());
				context.takeScreenshot(TestScreenshotOptions.of(shop ? "bookstall-shop" : "bookstall-outdoor").disableCounterPrefix());
			}
			world.getServer().runOnServer(server -> {
				var player = world.getConnection().getServerPlayer();
				var center = stall.offset(-24, 0, 0);
				player.teleportTo(player.level(), center.getX() + .5, center.getY() + 1.65,
					center.getZ() + 3.4, Set.of(), 180, 15, false);
			});
			world.getConnection().waitForClientboundPackets();
			context.waitTicks(10);
			context.runOnClient(client -> client.gui.toastManager().clear());
			context.takeScreenshot(TestScreenshotOptions.of("bookstall-inside").disableCounterPrefix());
		}
	}
}
