package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;

/** A single recent placement, never a scan of the room or a saved queue. */
public final class CatCuriosity {
	private BlockPos item;
	private Block block;
	private long noticed, cooldown, arrived;

	public static void placed(ServerLevel level, ServerPlayer player, BlockPos pos) {
		if (level.dimension() != PocketDimension.LEVEL_KEY || player.isSpectator() || !level.isLoaded(pos)) return;
		var state = level.getBlockState(pos);
		if (!CabinFurniture.ALL.contains(state.getBlock()) && !CatFurniture.soft(state)
			&& !state.is(CatFurniture.PERCH) && !state.is(CatFurniture.HEAT)
			&& !state.is(CatFurniture.POST) && !state.is(Blocks.CRAFTING_TABLE)) return;
		var server = level.getServer();
		var cabin = CabinRegistry.get(server).findByCell(PocketDimension.cellIndexAt(pos).orElse(-1)).orElse(null);
		if (cabin == null || !cabin.isHousehold(player.getUUID()) || !HouseCats.ready(server,cabin)
			|| !HouseCats.inside(cabin,pos)) return;
		var data = HouseCats.get(server);
		var home = data.homes.get(cabin.uuid());
		if (home == null) return;
		var goal = data.active.get(home.cat());
		if (goal == null || goal.carried || goal.cat.isOrderedToSit() || goal.cat.isLying()
			|| !goal.cat.blockPosition().closerThan(pos,8) || !HouseCats.inside(cabin,goal.cat.blockPosition())) return;
		goal.curiosity.notice(pos,state.getBlock(),Livestock.clock(level));
	}

	private void notice(BlockPos pos, Block placed, long now) {
		if (now < cooldown) return;
		item = pos.immutable();
		block = placed;
		noticed = now;
	}

	private boolean present(ServerLevel level) {
		return item != null && level.isLoaded(item) && level.getBlockState(item).is(block)
			&& !CabinCorridors.isPaused(level,item);
	}

	// Wait one second for the builder to finish. A burst of placements makes one invitation.
	BlockPos approach(ServerLevel level, CabinRecord cabin, Cat cat, long now) {
		if (item == null || now < noticed + 20) return null;
		if (now > noticed + 300 || !present(level) || !HouseCats.inside(cabin,item)
			|| !cat.blockPosition().closerThan(item,8)) {
			item = null;
			return null;
		}
		cooldown = now + 600;
		arrived = 0;
		var options = new HashSet<BlockPos>();
		for (var side : Direction.Plane.HORIZONTAL) {
			var feet = item.relative(side);
			if (!HouseCats.inside(cabin,feet) || !HouseCats.safe(level,cat,feet)) continue;
			if (feet.equals(cat.blockPosition())) return feet;
			options.add(feet);
		}
		var path = options.isEmpty() ? null : cat.getNavigation().createPath(options,0);
		if (path != null && path.canReach() && options.contains(path.getTarget())) return path.getTarget();
		item = null;
		return null;
	}

	boolean inspect(ServerLevel level, Cat cat, BlockPos feet, long now) {
		if (!present(level) || !HouseCats.safe(level,cat,feet)) return false;
		if (cat.position().distanceToSqr(Vec3.atBottomCenterOf(feet)) > .64) return !cat.getNavigation().isDone();
		if (arrived == 0) arrived = now;
		CatSignal.show(cat,CatMotion.Action.SNIFF,70);
		if (now - arrived >= 70) return false;
		cat.getNavigation().stop();
		// Lower the nose, look up, then pause for a second sniff.
		var focus = Vec3.atCenterOf(item).add(0,(now-arrived)%40 < 20 ? -.31 : .12,0);
		cat.getLookControl().setLookAt(focus);
		return true;
	}

	void finish() { item = null; }
}
