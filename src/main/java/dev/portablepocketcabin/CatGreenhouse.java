package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.FarmlandBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A slow approach on an aisle, followed by watching. Never target a pollinator for combat. */
record CatGreenhouse(BlockPos aisle, BlockPos interest, UUID bee) {
	static CatGreenhouse plan(ServerLevel level, CabinRecord cabin, Cat cat, CabinRoomSpace room) {
		int tier = cabin.upgrades().greenhouse().level();
		if (tier == 0 || !room.equals(CabinGreenhouse.space(cabin,tier))) return null;
		var center = PocketDimension.cellCenter(cabin.cellIndex());
		var garden = new AABB(Vec3.atLowerCornerOf(center.offset(room.minimum()).offset(1,2,1)),
			Vec3.atLowerCornerOf(center.offset(room.maximum())));
		var sighting = spotBee(level,cat,garden);
		if (sighting != null) return sighting;

		// Managed bees live as hive occupants. Active flower baskets emit nectar particles.
		var apiary = cabin.upgrades().livestock().apiary();
		if (apiary.bonus() > 0 && cat.getRandom().nextBoolean()) {
			int count = Apiary.baskets(tier);
			int start = cat.getRandom().nextInt(count);
			for (int n = 0; n < count; n++) {
				int i = (start+n)%count;
				if (apiary.flower(i) == 0) continue;
				var basket = Apiary.pos(cabin,i,false);
				var watch = lookout(level,cat,garden,basket);
				if (watch != null && level.isLoaded(basket) && level.getBlockState(basket).is(ArboretumBlocks.BASKET))
					return new CatGreenhouse(watch,basket,null);
			}
		}
		return inspectPlants(level,cat,garden);
	}

	static CatGreenhouse spotBee(ServerLevel level, Cat cat, AABB garden) {
		for (var bee : level.getEntitiesOfClass(Animal.class,garden, a -> a.getType() == EntityTypes.BEE
			&& a.isAlive() && !a.isInvisible() && garden.contains(a.position()))) {
			var watch = lookout(level,cat,garden,bee.blockPosition());
			if (watch != null) return new CatGreenhouse(watch,bee.blockPosition(),bee.getUUID());
		}
		return null;
	}

	static CatGreenhouse inspectPlants(ServerLevel level, Cat cat, AABB garden) {
		// Scan at most one planting layer (319 positions at tier four), only when choosing this room.
		int width = (int)garden.getXsize(), area = width*(int)garden.getZsize();
		int first = cat.getRandom().nextInt(area);
		for (int i = 0; i < area; i++) {
			int index = (i+first)%area;
			var plant = BlockPos.containing(garden.minX+index%width,garden.minY,garden.minZ+index/width);
			if (!level.isLoaded(plant)) continue;
			var state = level.getBlockState(plant);
			if (!Apiary.pollinates(state) && !state.is(BlockTags.FLOWERS) &&
				!(state.getBlock() instanceof net.minecraft.world.level.block.VegetationBlock
					&& level.getBlockState(plant.below()).getBlock() instanceof FarmlandBlock)) continue;
			var watch = lookout(level,cat,garden,plant);
			if (watch != null) return new CatGreenhouse(watch,plant,null);
		}
		return null;
	}

	private static BlockPos lookout(ServerLevel level, Cat cat, AABB garden, BlockPos subject) {
		var base = new BlockPos(subject.getX(),(int)garden.minY,subject.getZ());
		for (var pos : BlockPos.withinManhattan(base,2,0,2)) {
			if (pos.equals(base) || !garden.contains(Vec3.atCenterOf(pos)) || !level.isLoaded(pos)) continue;
			if (level.getBlockState(pos.below()).getBlock() instanceof FarmlandBlock || !level.getBlockState(pos).isAir()) continue;
			if (HouseCats.safe(level,cat,pos)) return pos.immutable();
		}
		return null;
	}

	boolean watch(ServerLevel level, Cat cat) {
		if (cat.position().distanceToSqr(Vec3.atBottomCenterOf(aisle)) > 2.25)
			return !cat.getNavigation().isDone();
		if (bee != null) {
			var insect = level.getEntity(bee);
			if (insect == null || !insect.isAlive() || insect.isInvisible() || cat.distanceToSqr(insect) > 36
				|| !cat.hasLineOfSight(insect)) return false;
			cat.getLookControl().setLookAt(insect,70,50);
		} else {
			if (!level.isLoaded(interest) || level.getBlockState(interest).isAir()) return false;
			cat.getLookControl().setLookAt(Vec3.atCenterOf(interest));
		}
		return true;
	}
}
