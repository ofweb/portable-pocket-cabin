package dev.portablepocketcabin;

import dev.portablepocketcabin.HouseCatGoal.Mood;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.feline.CatSoundVariant;
import net.minecraft.world.entity.animal.feline.CatSoundVariants;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** A short invitation. No hunger debt, saved state or inventory access. */
final class CatRequest {
	static final int DURATION = 240;
	enum Result { WAITING, FINISHED, ATE }
	private static final CatSoundVariant.CatSoundSet SOUNDS =
		SoundEvents.CAT_SOUNDS.get(CatSoundVariants.SoundSet.CLASSIC).adultSounds();

	final Mood mood;
	final BlockPos bowl;
	private final UUID listener;
	private final long start;
	private long lookBackAt = -1;
	private boolean called;
	private boolean checkedBack;
	private boolean finished;

	private CatRequest(Mood mood, BlockPos bowl, UUID listener, long start) {
		this.mood = mood;
		this.bowl = bowl;
		this.listener = listener;
		this.start = start;
	}

	// Choose the need first. A full bowl of the other kind must never decide the request.
	static CatRequest plan(ServerLevel level, CabinRecord cabin, Cat cat, ServerPlayer person, long now, Mood mood) {
		BlockPos bowl = null;
		if (mood == Mood.WATER || mood == Mood.FOOD) {
			int best = 0, favourite = CatDiet.favourite(cat);
			for (var p : BlockPos.withinManhattan(cat.blockPosition(),5,2,5)) {
				if (!level.isLoaded(p)) continue;
				var state = level.getBlockState(p);
				if (!state.is(CatFurniture.BOWL) || !HouseCats.inside(cabin,p) || CabinCorridors.isPaused(level,p)) continue;
				int contents = state.getValue(CatFurniture.CONTENTS);
				int rank = CatDiet.rank(contents,mood == Mood.WATER,favourite);
				if (rank > best) {
					bowl = p.immutable();
					best = rank;
				}
			}
			// Fish can also be given by hand. Water requires a bowl.
			if (mood == Mood.WATER && bowl == null) mood = Mood.PETS;
		}
		return new CatRequest(mood,bowl,person.getUUID(),now);
	}

	private boolean waitingForFill(int contents) {
		return contents == CatDiet.EMPTY || mood == Mood.WATER && contents == CatDiet.STALE;
	}

	boolean accepts(ItemStack held) {
		return switch (mood) {
			case TREAT -> held.is(CatFurniture.TREAT);
			case FOOD -> CatFurniture.food(held) && !held.is(CatFurniture.TREAT);
			case PETS -> held.isEmpty();
			default -> false;
		};
	}

	private void call(Cat cat) {
		switch (mood) {
			case TREAT -> cat.playSound(SOUNDS.purreowSound().value(),.8f,1.3f);
			case FOOD -> cat.playSound(SOUNDS.begForFoodSound().value(),.7f,1);
			case WATER -> cat.playSound(SOUNDS.ambientSound().value(),.7f,.85f);
			case PETS -> cat.playSound(SOUNDS.purrSound().value(),.9f,1);
			default -> throw new IllegalStateException("Unexpected request " + mood);
		}
	}

	Result tick(ServerLevel level, CabinRecord cabin, Cat cat, long now) {
		var person = level.getPlayerByUUID(listener);
		long age = now - start;
		if (finished || age >= DURATION || person == null || !person.isAlive() || person.isSpectator()
			|| !cabin.isHousehold(listener) || !HouseCats.inside(cabin,person.blockPosition())) return finish();
		var nav = cat.getNavigation();
		var look = cat.getLookControl();

		// First get the resident's attention. A treat gets an expectant sit, pets a standing purr.
		if (lookBackAt < 0) {
			look.setLookAt(person);
			if (cat.distanceToSqr(person) > 3) {
				cat.setInSittingPose(false);
				if (nav.isDone() || age % 30 == 0) nav.moveTo(person,1.05);
				return Result.WAITING;
			}
			nav.stop();
			if (!called) {
				call(cat);
				if (person instanceof ServerPlayer resident && (mood == Mood.FOOD || mood == Mood.WATER)
					&& (bowl == null || level.isLoaded(bowl) && level.getBlockState(bowl).is(CatFurniture.BOWL)
						&& waitingForFill(level.getBlockState(bowl).getValue(CatFurniture.CONTENTS)))) {
					String need = mood == Mood.WATER ? "fresh water" : CatDiet.favourite(cat) == CatDiet.EMPTY
						? "fish or cooked meat" : CatDiet.name(CatDiet.favourite(cat));
					Livestock.tell(resident,cat.getName().getString() + " would like " + need + ".");
				}
				CatSignal.show(cat,mood == Mood.PETS ? CatMotion.Action.ROLL : CatMotion.Action.BEG, mood == Mood.PETS ? 52 : 32);
				called = true;
			}
			if (bowl == null) {
				cat.setInSittingPose(mood == Mood.TREAT);
				return Result.WAITING;
			}
			lookBackAt = now + 30;
		}
		if (!level.isLoaded(bowl) || !HouseCats.inside(cabin,bowl) || CabinCorridors.isPaused(level,bowl)) return finish();
		var state = level.getBlockState(bowl);
		if (!state.is(CatFurniture.BOWL)) return finish();
		int contents = state.getValue(CatFurniture.CONTENTS);
		if (CatDiet.rank(contents,mood == Mood.WATER,CatDiet.EMPTY) == 0) return finish();

		var center = Vec3.atCenterOf(bowl);
		boolean nearby = cat.position().distanceToSqr(center) < 2.25;
		if (nearby) {
			var sight = level.clip(new ClipContext(cat.getEyePosition(),center,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,cat));
			nearby = sight.getType() == HitResult.Type.MISS || sight.getBlockPos().equals(bowl);
		}
		if (!checkedBack && (nearby || now >= lookBackAt)) {
			checkedBack = true;
			nav.stop();
			look.setLookAt(person,75,35);
			if (mood == Mood.WATER && nearby) cat.swing(InteractionHand.MAIN_HAND);
			return Result.WAITING;
		}
		if (!nearby) {
			if (nav.isDone()) nav.moveTo(center.x,bowl.getY(),center.z,.9);
			return Result.WAITING;
		}
		nav.stop();
		if (waitingForFill(contents)) {
			cat.setInSittingPose(mood == Mood.FOOD);
			if (age % 60 < 30) look.setLookAt(person);
			else look.setLookAt(center);
			if (mood == Mood.WATER && age % 60 == 30) cat.swing(InteractionHand.MAIN_HAND);
			return Result.WAITING;
		}
		// Re-read at the point of use and retire the request before any block update callbacks.
		finished = true;
		if (level.getBlockState(bowl) != state || !level.setBlockAndUpdate(bowl,state.setValue(CatFurniture.CONTENTS,0)))
			return Result.FINISHED;
		CatDiet.ate(cat,contents);
		CatSignal.face(cat,bowl);
		cat.playSound(mood == Mood.WATER ? SoundEvents.GENERIC_DRINK.value() : SOUNDS.eatSound().value(),.7f,1);
		return Result.ATE;
	}

	private Result finish() {
		finished = true;
		return Result.FINISHED;
	}
}
