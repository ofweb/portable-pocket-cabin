package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.List;

/** Habits belong to the household. Only remembered observations and actual attempts change confidence. */
final class CatRoutines {
	private static final int DAY = 24_000, TOLERANCE = 900, LIMIT = 6;
	record Habit(boolean cooking, BlockPos place, long seen, int confidence, long attempted) {
		static final Codec<Habit> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.BOOL.fieldOf("cooking").forGetter(Habit::cooking),
			BlockPos.CODEC.fieldOf("place").forGetter(Habit::place),
			Codec.LONG.fieldOf("seen").forGetter(Habit::seen),
			Codec.intRange(1,4).fieldOf("confidence").forGetter(Habit::confidence),
			Codec.LONG.fieldOf("attempted").forGetter(Habit::attempted)
		).apply(i,Habit::new));

		int lead(long now) { return Math.floorMod(seen-now,DAY); }

		boolean expected(long now) {
			return confidence >= 3 && now-seen > DAY/2 && now-attempted > DAY/2
				&& lead(now) > 0 && lead(now) <= 500;
		}
	}

	private static final AttachmentType<List<Habit>> HABITS = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("cat_routines"), Habit.CODEC.listOf(0,LIMIT));

	record Plan(BlockPos destination, int waitTicks) {}

	private CatRoutines() {}
	static void register() {}

	static List<Habit> history(Cat cat) { return cat.getAttachedOrElse(HABITS,List.of()); }

	static void observe(Cat cat, boolean cooking, BlockPos place, long clock) {
		var habits = history(cat);
		Habit previous = null;
		for (var h : habits) {
			if (h.cooking != cooking || h.place.distSqr(place) > (cooking ? 0 : 4)) continue;
			int delta = h.lead(clock);
			if (Math.min(delta,DAY-delta) > TOLERANCE) continue;
			// A second serving or the same session across midnight is one observation.
			if (clock-h.seen < DAY/2) return;
			previous = h;
			break;
		}
		var next = new ArrayList<>(habits);
		if (previous != null) next.remove(previous);
		if (next.size() == LIMIT) next.removeFirst();
		next.add(new Habit(cooking,place.immutable(),clock,previous == null ? 1 : Math.min(4,previous.confidence+1),clock));
		cat.setAttached(HABITS,List.copyOf(next));
	}

	static void rememberMeal(ServerLevel level, CabinRecord cabin, Cat cat) {
		if (HouseCats.inside(cabin,cat.blockPosition()))
			observe(cat,false,cat.blockPosition(),level.getOverworldClockTime());
	}

	// One observation per visible cooking session. Never keep a reference to the player or their inventory.
	static final class Observer {
		private java.util.UUID cook;
		private int menuId;

		void look(ServerLevel level, CabinRecord cabin, Cat cat) {
			for (var p : level.players()) {
				if (!(p.containerMenu instanceof CookingMenu menu) || p.isSpectator() || !p.isAlive()
					|| p.distanceToSqr(cat) > 36 || !cabin.isHousehold(p.getUUID())
					|| !CabinKitchen.contains(cabin,menu.pos()) || !cat.hasLineOfSight(p)) continue;
				if (menuId == menu.containerId && p.getUUID().equals(cook)) return;
				cook = p.getUUID();
				menuId = menu.containerId;
				observe(cat,true,menu.pos(),level.getOverworldClockTime());
				return;
			}
			cook = null;
		}
	}

	static void attempted(Cat cat, Habit h, long clock) {
		var next = new ArrayList<>(history(cat));
		int index = next.indexOf(h);
		if (index < 0 || !h.expected(clock)) return;
		// If dinner happens as expected, the next observation restores this vote.
		// Nothing decays for absences, skipped nights or packed time.
		next.set(index,new Habit(h.cooking,h.place,h.seen,h.confidence-1,clock));
		cat.setAttached(HABITS,List.copyOf(next));
	}

	static Plan anticipate(ServerLevel level, CabinRecord home, Cat cat) {
		long clock = level.getOverworldClockTime();
		for (var h : history(cat).reversed()) {
			if (!h.expected(clock) || !HouseCats.inside(home,h.place) || !level.isLoaded(h.place)
				|| !cat.blockPosition().closerThan(h.place,16)) continue;
			if (h.cooking && !(level.getBlockEntity(h.place) instanceof CookingStationBlockEntity)) continue;
			// Leave room for the player at the station or feeding spot.
			for (var side : Direction.Plane.HORIZONTAL) {
				var p = h.place.relative(side);
				if (!HouseCats.inside(home,p) || !HouseCats.safe(level,cat,p) || !level.getBlockState(p).is(Blocks.AIR)) continue;
				if (!p.equals(cat.blockPosition())) {
					var path = cat.getNavigation().createPath(p,0);
					if (path == null || !path.canReach()) continue;
				}
				attempted(cat,h,clock);
				return new Plan(p,h.lead(clock)+100);
			}
		}
		return null;
	}
}
