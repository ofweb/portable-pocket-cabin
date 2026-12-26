package dev.portablepocketcabin;

import net.minecraft.server.level.ServerLevel;

/** Runs with the two live cats immediately after the first consented visit. */
final class CatChaseTest {
	private static void check(boolean ok,String message) {
		if (!ok) throw new AssertionError(message);
	}

	static void run(ServerLevel level, HouseCats data, HouseCatGoal visitor, HouseCatGoal host) {
		long now = Livestock.clock(level);
		var session = visitor.chase;
		check(session != null && session == host.chase && session.pursuing(visitor), "Visitor pursues first");
		var start = visitor.cat.position();
		visitor.cat.setPos(host.cat.position().add(.2,0,0));
		session.tick(now + CatChase.TURN - 10);
		HouseCatClientTest.expectAction(visitor.cat,CatMotion.Action.WRESTLE);
		HouseCatClientTest.expectAction(host.cat,CatMotion.Action.WRESTLE);
		visitor.cat.setPos(start);
		session.tick(now + CatChase.TURN);
		check(visitor.chase == host.chase && host.chase == session && session.pursuing(host), "Host takes its turn");
		host.cat.setOrderedToSit(true);
		session.tick(now + CatChase.TURN + 10);
		check(visitor.chase == null && host.chase == null, "Sitting ends both turns");
		host.cat.setOrderedToSit(false);
		host.playWith(visitor);
		check(host.chase != null, "Host can start a game too");
		visitor.carried = true;
		host.chase.tick(now);
		visitor.carried = false;
		check(visitor.chase == null && host.chase == null, "Carrying ends the chase");
		visitor.playWith(host);
		host.cat.setLying(true);
		visitor.chase.tick(now);
		visitor.playWith(host);
		check(host.cat.isLying() && host.chase == null && visitor.chase == null, "Never wake a sleeping playmate");
		host.cat.setLying(false);
		visitor.playWith(host);
		var home = data.homes.values().stream().filter(h -> h.cat().equals(host.cat.getUUID())).findFirst().orElseThrow();
		data.save(new HouseCats.Home(home.cabin(),home.cat(),home.bed(),false,home.favourite(),home.lastSeen()));
		visitor.chase.tick(now);
		check(visitor.chase == null && host.chase == null && visitor.cat.getNavigation().isDone()
			&& host.cat.getNavigation().isDone(), "Permission withdrawal ends both paths");
		data.save(home);
	}
}
