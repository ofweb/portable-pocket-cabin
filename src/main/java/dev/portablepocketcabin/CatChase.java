package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import static dev.portablepocketcabin.HouseCats.inside;
import static dev.portablepocketcabin.HouseCats.safe;

/** One transient session drives both cats, with a pause to turn around between runs. */
final class CatChase {
	static final int TURN = 60;
	private static final int DURATION = 3 * TURN;
	private final HouseCatGoal visitor, host;
	private final ServerLevel level;
	private final long start;
	private long nextMove;
	private int turn = -1;

	private CatChase(HouseCatGoal visitor, HouseCatGoal host, ServerLevel level) {
		this.visitor = visitor;
		this.host = host;
		this.level = level;
		start = Livestock.clock(level);
	}

	static void start(HouseCatGoal visitor, HouseCatGoal host, ServerLevel level) {
		if (visitor.chase != null || host.chase != null) return;
		var session = new CatChase(visitor, host, level);
		var room = visitor.playRoom(host);
		if (room == null) return;
		visitor.beginChase(session, DURATION);
		host.beginChase(session, DURATION);
		session.move(room, session.start);
		Livestock.particles(level, visitor.cat, true);
	}

	void stop() {
		visitor.endChase(this);
		host.endChase(this);
	}

	boolean pursuing(HouseCatGoal goal) {
		return (turn % 2 == 0 ? visitor : host) == goal;
	}

	void tick(long now) {
		var room = visitor.playRoom(host);
		if (room == null || now - start >= DURATION) stop();
		else if (now >= nextMove) move(room, now);
	}

	private void move(CabinRecord room, long now) {
		nextMove = now + 10;
		int nextTurn = (int)((now - start) / TURN);
		if (nextTurn != turn) {
			turn = nextTurn;
			visitor.cat.getNavigation().stop();
			host.cat.getNavigation().stop();
		}
		var chaser = pursuing(visitor) ? visitor.cat : host.cat;
		var runner = pursuing(visitor) ? host.cat : visitor.cat;
		chaser.getLookControl().setLookAt(runner);
		// Pause near the end of each run, giving the other cat a chance to catch up.
		if ((now - start) % TURN >= TURN - 10) {
			runner.getNavigation().stop();
			runner.getLookControl().setLookAt(chaser);
			if (runner.distanceToSqr(chaser) < 2.25 && runner.hasLineOfSight(chaser)) {
				chaser.getNavigation().stop();
				CatSignal.show(chaser,CatMotion.Action.WRESTLE,16);
				CatSignal.show(runner,CatMotion.Action.WRESTLE,16);
			}
			return;
		}
		if (runner.getNavigation().isDone()) {
			BlockPos best = null;
			double bestScore = 0;
			for (int i = 0; i < 16; i++) {
				var pos = runner.blockPosition().offset(runner.getRandom().nextInt(9)-4,0,runner.getRandom().nextInt(9)-4);
				if (pos.equals(runner.blockPosition()) || !inside(room,pos) || !safe(level,runner,pos)) continue;
				double score = chaser.blockPosition().distSqr(pos);
				if (score > bestScore) { best = pos; bestScore = score; }
			}
			if (best != null) runner.getNavigation().moveTo(best.getX()+.5,best.getY(),best.getZ()+.5,1.15);
		}
		if (chaser.distanceToSqr(runner) > 1) chaser.getNavigation().moveTo(runner,1.25);
		else chaser.getNavigation().stop();
	}
}
