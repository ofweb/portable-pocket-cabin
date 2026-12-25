package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Lounge cells mirror the cabin grid across X=0, outside every cabin's simulation and permissions. */
final class CabinLoungeRoom {
	private CabinLoungeRoom() { }
	private static final int FLAGS = CabinCorridorSnapshot.FLAGS;
	private static final int WIDTH = 10, DEPTH = 6, HEIGHT = 5;

	private static BlockPos mirror(BlockPos pos) { return new BlockPos(-pos.getX(), pos.getY(), pos.getZ()); }
	static BlockPos center(int index) { return mirror(PocketDimension.cellCenter(index)); }

	static int address(BlockPos pos) {
		if (pos.getX() >= 0) return -1;
		int index = (int) PocketDimension.cellIndexAt(mirror(pos)).orElse(-1);
		if (index < 0) return -1;
		BlockPos relative = pos.subtract(center(index));
		return Math.abs(relative.getX()) <= WIDTH && Math.abs(relative.getZ()) <= DEPTH + 1
			&& relative.getY() >= 0 && relative.getY() <= HEIGHT ? index : -1;
	}

	static boolean shell(int index, BlockPos pos) {
		BlockPos relative = pos.subtract(center(index));
		return Math.abs(relative.getX()) == WIDTH || Math.abs(relative.getZ()) >= DEPTH
			|| relative.getY() == 0 || relative.getY() == HEIGHT;
	}

	static BlockPos wingDoor(CabinRecord cabin) {
		return PocketDimension.cellCenter(cabin.cellIndex()).offset(cabin.progression().generalSize() / 2 + 9, 1, 0);
	}

	static BlockPos door(int index, int slot) {
		return center(index).offset((slot % 4) * 4 - 6, 1, slot < 4 ? -DEPTH : DEPTH);
	}

	static BlockPos mailbox(int index, int slot) { return door(index, slot).east().above(); }

	static void placeDoor(ServerLevel level, BlockPos door, Direction facing) {
		var lower = Blocks.IRON_DOOR.defaultBlockState().setValue(DoorBlock.FACING, facing);
		level.setBlock(door, lower, FLAGS);
		level.setBlock(door.above(), lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), FLAGS);
	}

	/** Repair missing structure after a crash. Never write into the shared floor's usable volume. */
	static void ensure(ServerLevel level, int index, CabinLoungeData.Hall hall) {
		var origin = center(index);
		for (int x = -WIDTH; x <= WIDTH; x++) {
			for (int z = -DEPTH; z <= DEPTH; z++) {
				boolean wall = Math.abs(x) == WIDTH || Math.abs(z) == DEPTH;
				for (int y = 0; y <= HEIGHT; y++) {
					if (!wall && y != 0 && y != HEIGHT) continue;
					var pos = origin.offset(x, y, z);
					if (!level.getBlockState(pos).isAir()) continue;
					Block block = wall ? (x % 4 == 0 ? Blocks.POLISHED_DEEPSLATE : Blocks.STONE_BRICKS)
						: y == 0 ? Blocks.DARK_OAK_PLANKS
						: x % 4 == 0 && z % 4 == 0 ? Blocks.SEA_LANTERN : Blocks.SPRUCE_PLANKS;
					level.setBlock(pos, block.defaultBlockState(), FLAGS);
				}
			}
		}
		for (int slot = 0; slot < CabinLoungeData.CAPACITY; slot++) update(level, index, slot, hall.at(slot));
	}

	static void update(ServerLevel level, int index, int slot, CabinLoungeData.Member member) {
		var door = door(index, slot);
		var facing = slot < 4 ? Direction.SOUTH : Direction.NORTH;
		boolean mail = member != null && CabinRegistry.get(level.getServer()).find(member.cabin())
			.filter(cabin -> cabin.upgrades().storage().level() > 0).isPresent();
		var wall = Blocks.STONE_BRICKS.defaultBlockState();
		level.setBlock(mailbox(index, slot), mail ? Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState() : wall, FLAGS);
		// Back the thin door and sign with solid blocks to keep the room enclosed.
		for (int i = 0; i < 3; i++) level.setBlock(door.above(i).relative(facing.getOpposite()), wall, FLAGS);
		if (member == null) {
			for (int i = 0; i < 3; i++) level.setBlock(door.above(i), wall, FLAGS);
			return;
		}
		placeDoor(level, door, facing);
		level.setBlock(door.above(2), Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, facing), FLAGS);
		if (level.getBlockEntity(door.above(2)) instanceof SignBlockEntity sign) {
			sign.setText(new SignText().setMessage(0, Component.literal("Cabin " + (slot + 1)))
				.setMessage(1, Component.literal(member.ownerName()))
				.setMessage(2, Component.literal(mail ? "Mail: copper" : "")), true);
			sign.setWaxed(true);
		}
	}
}
