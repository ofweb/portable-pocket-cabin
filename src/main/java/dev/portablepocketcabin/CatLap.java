package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatSoundVariants;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A short, voluntary lap visit. Neither the player nor the cat becomes the other's passenger. */
final class CatLap {
	private static final int HOLD_GAP = 12;
	private UUID guest, stroking;
	private FurnitureSeat seat;
	private Vec3 anchor;
	private long settled = -1;
	private long end, lastStroke, nextStroke, nextPurr;

	boolean occupied() { return seat != null; }

	// The vanilla use key sends repeated interactions while the pointer stays on the animal.
	// Only the first contact grants familiarity and hearts. Holding cannot keep the cat on a lap.
	boolean stroke(ServerPlayer player, Cat cat, long now) {
		boolean ongoing = player.getUUID().equals(stroking) && now - lastStroke <= HOLD_GAP;
		stroking = player.getUUID();
		lastStroke = now;
		if (!ongoing) {
			nextStroke = now;
			nextPurr = now;
		}
		if (now >= nextStroke) {
			CatStroke.begin(player, cat, ongoing);
			cat.getLookControl().setLookAt(player, 70, 50);
			nextStroke = now + 10;
		}
		if (now >= nextPurr) {
			var sounds = SoundEvents.CAT_SOUNDS.get(CatSoundVariants.SoundSet.CLASSIC).adultSounds();
			cat.playSound(sounds.purrSound().value(), .8f, .95f + cat.getRandom().nextFloat() * .1f);
			nextPurr = now + 40;
		}
		return ongoing;
	}

	boolean continuing(ServerPlayer player, long now) {
		return player.getUUID().equals(stroking) && now - lastStroke <= HOLD_GAP;
	}

	boolean invite(Cat cat, CabinRecord cabin, ServerPlayer player, long now) {
		if (occupied() || !(player.getVehicle() instanceof FurnitureSeat chair)
			|| cat.isOrderedToSit() || cat.isLying() || cat.level() != player.level()
			|| !cabin.isHousehold(player.getUUID()) || !HouseCats.inside(cabin, chair.blockPosition())
			|| cat.distanceToSqr(chair) > 36 || !cat.hasLineOfSight(player)) return false;
		seat = chair;
		guest = player.getUUID();
		anchor = chair.position();
		end = now + 300 + cat.getRandom().nextInt(400);
		return true;
	}

	boolean tick(ServerLevel level, CabinRecord cabin, Cat cat, long now) {
		if (seat == null) return false;
		var person = level.getPlayerByUUID(guest);
		if (now >= end || person == null || !person.isAlive() || person.isSpectator()
			|| person.getVehicle() != seat || !seat.isAlive() || !seat.position().equals(anchor)
			|| person.distanceToSqr(anchor) > 1 || !cabin.isHousehold(guest)
			|| !HouseCats.ready(level.getServer(), cabin) || cat.isOrderedToSit()
			|| !HouseCats.inside(cabin, cat.blockPosition()) || cat.isOnFire() || cat.isInWater()) return false;
		var forward = seat.getDirection();
		var lap = anchor.add(forward.getStepX() * .32, .32, forward.getStepZ() * .32);
		if (!level.noCollision(cat, cat.getDimensions(cat.getPose()).makeBoundingBox(lap))) return false;
		if (!cat.isInSittingPose() && cat.distanceToSqr(lap) > 2.25) {
			if (!cat.getNavigation().isDone()) return true;
			var approach = seat.blockPosition().relative(forward);
			if (!HouseCats.inside(cabin, approach) || !HouseCats.safe(level, cat, approach)) return false;
			var path = cat.getNavigation().createPath(approach, 0);
			return path != null && path.canReach() && cat.getNavigation().moveTo(path, .9);
		}
		if (cat.distanceToSqr(lap) > 2.25 || !cat.hasLineOfSight(person)) return false;
		cat.getNavigation().stop();
		cat.setPos(lap);
		cat.resetFallDistance();
		cat.setDeltaMovement(Vec3.ZERO);
		cat.setInSittingPose(true);
		// Resume the resting part after strokes without replaying the climb.
		if (settled < 0) settled = level.getGameTime();
		var cue = CatSignal.get(cat);
		if (cue == null || cue.action() != CatMotion.Action.PET || level.getGameTime()-cue.start() >= cue.duration())
			CatSignal.lap(cat,settled);
		if (now % 30 == 0) cat.getLookControl().setLookAt(person);
		return true;
	}

	void leave(Cat cat, CabinRecord cabin) {
		if (seat == null) return;
		var origin = BlockPos.containing(anchor);
		seat = null;
		settled = -1;
		if (!cat.isInSittingPose()) return;
		cat.setInSittingPose(cat.isOrderedToSit());
		if (cabin == null || !(cat.level() instanceof ServerLevel level) || cat.distanceToSqr(anchor) > 2.25) return;
		// If all exits are obstructed the cat can stay safely on the cushion.
		for (var side : Direction.Plane.HORIZONTAL) {
			var feet = origin.relative(side);
			if (HouseCats.inside(cabin, feet) && HouseCats.safe(level, cat, feet)) {
				cat.setPos(Vec3.atBottomCenterOf(feet));
				break;
			}
		}
	}
}
