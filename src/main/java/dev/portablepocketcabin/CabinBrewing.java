package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The potion room extends north from the east corridor. */
final class CabinBrewing {
	static final Identifier TYPE = PortablePocketCabin.id("brewing");
	/** Lantern spots on the 5x5 floor, as x and z from its north-west corner. */
	private static final List<int[]> LAMPS = List.of(new int[] {1, 1}, new int[] {3, 3});

	private CabinBrewing() {
	}

	/** The installed room, or where it would go: shell x s/2+3..s/2+9, y 0..4, z -8..-2, entrance in the south wall. */
	static CabinRoomSpace space(CabinRecord cabin) {
		return room(cabin).orElseGet(() -> {
			int x = cabin.progression().generalSize() / 2;
			return new CabinRoomSpace(CabinCorridor.EAST, new BlockPos(x + 3, 0, -8),
				new BlockPos(x + 9, 4, -2), new BlockPos(x + 6, 1, -2));
		});
	}

	private static java.util.Optional<CabinRoomSpace> room(CabinRecord cabin) {
		return cabin.progression().rooms().stream().filter(room -> room.type().equals(TYPE))
			.findFirst().flatMap(CabinRoom::space);
	}

	static boolean installed(CabinRecord cabin) {
		return cabin.upgrades().brewing().level() > 0 && room(cabin).isPresent();
	}

	static int count(int tier) { return tier == 5 ? 6 : tier; }

	static BlockPos basin(CabinRecord cabin) {
		return PocketDimension.cellCenter(cabin.cellIndex()).offset(space(cabin).minimum()).offset(3, 1, 1);
	}

	static BlockPos display(CabinRecord cabin) { return basin(cabin).east().above(); }

	static BlockPos desk(CabinRecord cabin) { return basin(cabin).west(); }

	static List<BlockPos> stands(CabinRecord cabin, int tier) {
		var positions = new java.util.ArrayList<BlockPos>();
		BlockPos basin = basin(cabin);
		for (int i = 0; i < count(tier); i++)
			positions.add(basin.offset(i % 2 == 0 ? -2 : 2, 1, 1 + i / 2));
		return positions;
	}

	static boolean fixture(CabinRecord cabin, BlockPos pos) {
		if (!installed(cabin) || !space(cabin).contains(cabin.cellIndex(), pos)) return false;
		return pos.equals(display(cabin)) || pos.equals(basin(cabin)) || pos.equals(desk(cabin)) || pos.equals(basin(cabin).east())
			|| lamps(cabin).containsKey(pos) || stands(cabin, 5).contains(pos) || stands(cabin, 5).contains(pos.above());
	}

	/** The hanging lanterns the potion room comes with. */
	static Map<BlockPos, BlockState> lamps(CabinRecord cabin) {
		BlockPos corner = PocketDimension.cellCenter(cabin.cellIndex()).offset(space(cabin).minimum()).offset(1, 3, 1);
		var result = new LinkedHashMap<BlockPos, BlockState>();
		for (int[] lamp : LAMPS) {
			result.put(corner.offset(lamp[0], 0, lamp[1]), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
		}
		return result;
	}

	static CabinUpgradeService.Outcome validate(ServerLevel pocket, CabinRecord cabin, int next) {
		int tier = cabin.upgrades().brewing().level();
		if (next != tier + 1) return CabinUpgradeService.Outcome.failure("Upgrade the potion room in order.");
		if (tier > 0) {
			for (BlockPos pos : stands(cabin, next).subList(count(tier), count(next)))
				if (!pocket.getBlockState(pos).is(Blocks.BOOKSHELF))
					return CabinUpgradeService.Outcome.failure("Brewing stand site obstructed.");
			return CabinUpgradeService.Outcome.success("");
		}
		if (cabin.progression().generalSize() < 5) return CabinUpgradeService.Outcome.failure("Expand the main room to 5x5 first.");
		var corridor = CabinCorridors.validateInstall(pocket, cabin, CabinCorridor.EAST);
		if (!corridor.success()) return corridor;
		var volume = space(cabin).volume(cabin.cellIndex());
		for (CabinRoom room : cabin.progression().rooms()) {
			if (room.space().isPresent() && !Collections.disjoint(volume, room.space().get().volume(cabin.cellIndex()))) {
				return CabinUpgradeService.Outcome.failure("The potion room overlaps an installed room.");
			}
		}
		var shared = CabinCorridorLayout.blocks(cabin.cellIndex(), cabin.progression().generalSize(), cabin.palette(), CabinCorridor.EAST);
		for (BlockPos pos : volume) {
			BlockState state = pocket.getBlockState(pos);
			if (!state.isAir() && !state.equals(shared.get(pos))) {
				return CabinUpgradeService.Outcome.failure("Brewing installation is obstructed at " + pos.toShortString());
			}
		}
		return CabinUpgradeService.Outcome.success("");
	}

	/** While the potion room installs, its room and a newly added corridor pause like other installing rooms. */
	static boolean paused(CabinRecord cabin, BlockPos pos) {
		if (cabin.upgrades().installation().filter(installation -> installation.target().isBrewing()).isEmpty()) return false;
		return space(cabin).volume(cabin.cellIndex()).contains(pos)
			|| !cabin.progression().corridors().contains(CabinCorridor.EAST) && CabinCorridorLayout.volume(cabin.cellIndex(),
				cabin.progression().generalSize(), CabinCorridor.EAST).contains(pos);
	}

	/** Builds the corridor if needed, the shell, the entrance, and the lamps. Every step is a plain placement, so recovery can repeat it. */
	static void install(ServerLevel pocket, CabinRecord cabin, CabinUpgradeState.Installation installation) {
		CabinCorridors.applyWorldEffect(() -> {
			if (installation.expectedState() == 0) shell(pocket, cabin);
			int next = installation.targetState();
			for (BlockPos pos : stands(cabin, next).subList(count(installation.expectedState()), count(next))) {
				if (!pocket.getBlockState(pos).is(Blocks.BREWING_STAND))
					pocket.setBlock(pos, Blocks.BREWING_STAND.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			}
		});
	}

	private static void shell(ServerLevel pocket, CabinRecord cabin) {
		CabinCorridors.applyWorldEffect(() -> {
			if (!cabin.progression().corridors().contains(CabinCorridor.EAST)) {
				CabinCorridorLayout.blocks(cabin.cellIndex(), cabin.progression().generalSize(), cabin.palette(), CabinCorridor.EAST)
					.forEach((pos, state) -> pocket.setBlock(pos, state, CabinCorridorSnapshot.FLAGS));
			}
			var space = space(cabin);
			BlockPos center = PocketDimension.cellCenter(cabin.cellIndex());
			for (BlockPos pos : space.volume(cabin.cellIndex())) {
				if (!space.shell(cabin.cellIndex(), pos)) continue;
				int y = pos.getY() - center.getY();
				Block block = y == 0 ? cabin.palette().floor().planksBlock()
					: y == 4 ? cabin.palette().roof().planksBlock() : cabin.palette().walls().planksBlock();
				pocket.setBlock(pos, block.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			}
			BlockPos entrance = center.offset(space.entrance());
			pocket.setBlock(entrance, Blocks.AIR.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			pocket.setBlock(entrance.above(), Blocks.AIR.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			for (BlockPos pos : stands(cabin, 5)) {
				pocket.setBlock(pos.below(), Blocks.BOOKSHELF.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
				if (pocket.isEmptyBlock(pos)) pocket.setBlock(pos, Blocks.BOOKSHELF.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			}
			pocket.setBlock(basin(cabin), Blocks.WATER_CAULDRON.defaultBlockState()
				.setValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL, 3), CabinCorridorSnapshot.FLAGS);
			pocket.setBlock(desk(cabin), Blocks.LECTERN.defaultBlockState()
				.setValue(net.minecraft.world.level.block.LecternBlock.FACING, net.minecraft.core.Direction.SOUTH), CabinCorridorSnapshot.FLAGS);
			pocket.setBlock(basin(cabin).east(), Blocks.BOOKSHELF.defaultBlockState(), CabinCorridorSnapshot.FLAGS);
			pocket.setBlock(display(cabin), Blocks.OAK_SHELF.defaultBlockState()
				.setValue(net.minecraft.world.level.block.ShelfBlock.FACING, net.minecraft.core.Direction.SOUTH), CabinCorridorSnapshot.FLAGS);
			lamps(cabin).forEach((pos, state) -> pocket.setBlock(pos, state, CabinCorridorSnapshot.FLAGS));
		});
	}
}
