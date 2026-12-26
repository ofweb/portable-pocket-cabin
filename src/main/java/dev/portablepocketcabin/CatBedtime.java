package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.Vec3;

import java.util.HashSet;

/** Observe vanilla sleep, including the pocket's daytime naps. Never change the clock. */
public record CatBedtime(BlockPos bed, BlockPos place, long start) {
	private static final AttachmentType<Long> LAST_NIGHT = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("cat_gift_night"), Codec.LONG);

	static void register() {}

	static CatBedtime join(ServerLevel level, CabinRecord c, Cat cat, BlockPos bed) {
		if (!HouseCats.inside(c,bed) || !level.isLoaded(bed) || !level.getBlockState(bed).is(BlockTags.BEDS)
			|| !cat.blockPosition().closerThan(bed,16)) return null;
		var options = new HashSet<BlockPos>();
		for (var side : Direction.Plane.HORIZONTAL) {
			var pos = bed.relative(side);
			if (HouseCats.inside(c,pos) && HouseCats.safe(level,cat,pos)) options.add(pos);
		}
		if (options.isEmpty()) return null;
		var spot = cat.blockPosition();
		if (!options.contains(spot)) {
			var path = cat.getNavigation().createPath(options,0);
			if (path == null || !path.canReach() || !options.contains(path.getTarget())
				|| !cat.getNavigation().moveTo(path,1.1)) return null;
			spot = path.getTarget();
		}
		return new CatBedtime(bed.immutable(),spot.immutable(),level.getOverworldClockTime());
	}

	private boolean nearby(Cat cat) {
		return cat.position().distanceToSqr(Vec3.atBottomCenterOf(place)) < .64;
	}

	boolean tick(ServerLevel level, Cat cat, Player owner) {
		if (owner == null || !owner.isSleeping() || owner.getSleepingPos().filter(bed::equals).isEmpty()
			|| !level.getBlockState(bed).is(BlockTags.BEDS) || !HouseCats.safe(level,cat,place)) return false;
		if (!nearby(cat)) return !cat.getNavigation().isDone();
		cat.getNavigation().stop();
		cat.setLying(true);
		CatSignal.show(cat,CatMotion.Action.SIDE,24000);
		return true;
	}

	static long lastNight(Cat cat) {
		return cat.getAttachedOrElse(LAST_NIGHT,Long.MIN_VALUE);
	}

	// Record a roll even if the chance fails, so a frozen clock cannot farm gifts.
	static boolean claim(Cat cat, long start) {
		long night = Math.floorDiv(start,24000);
		if (Math.floorMod(start,24000) < 12000 || night <= lastNight(cat)) return false;
		cat.setAttached(LAST_NIGHT,night);
		return true;
	}

	/** Called only when the server has met the sleep threshold, before clearing sleeping poses. */
	public static void completed(ServerLevel level) {
		if (level.dimension() != PocketDimension.LEVEL_KEY) return;
		var server = level.getServer();
		var data = HouseCats.get(server);
		for (var owner : level.players()) {
			if (!owner.isAlive() || owner.isSpectator() || !owner.isSleeping() || !owner.isSleepingLongEnough()) continue;
			var c = CabinRegistry.get(server).findByOwner(owner.getUUID()).orElse(null);
			if (!HouseCats.ready(server,c)) continue;
			var home = data.homes.get(c.uuid());
			var goal = home == null ? null : data.active.get(home.cat());
			if (goal == null || goal.bedtime == null || goal.carried) continue;
			var sleep = goal.bedtime;
			var cat = goal.cat;
			if (!cat.isAlive() || cat.isOrderedToSit() || !cat.isLying() || !sleep.nearby(cat)
				|| !HouseCats.inside(c,sleep.place) || owner.getSleepingPos().filter(sleep.bed::equals).isEmpty()
				|| !level.getBlockState(sleep.bed).is(BlockTags.BEDS) || !claim(cat,sleep.start)) continue;
			float chance = level.environmentAttributes().getValue(EnvironmentAttributes.CAT_WAKING_UP_GIFT_CHANCE,cat.position());
			if (cat.getRandom().nextFloat() < chance) {
				cat.dropFromGiftLootTable(level,BuiltInLootTables.CAT_MORNING_GIFT,cat::spawnAtLocation);
			}
		}
	}
}
