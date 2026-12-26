package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.feline.Cat;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.UUID;

/**
 * Short, supervised trips into the installed grove. Deployed cabins already keep their grove
 * and interior chunks ticking. The marked physical cat remains the only source of identity.
 * Reloads forget the outing and retry returning as soon as the home has a safe landing.
 */
final class CatGroveVisit {
	private final Map<UUID,Cat> guests = new HashMap<>();
	private final Map<UUID,Long> deadlines = new HashMap<>();

	void loaded(Cat cat) {
		guests.put(cat.getUUID(),cat);
		deadlines.remove(cat.getUUID());
	}

	void unloaded(Cat cat) {
		if (guests.remove(cat.getUUID(),cat)) deadlines.remove(cat.getUUID());
	}

	boolean visiting(UUID id) { return guests.containsKey(id); }

	static void follow(ServerPlayer owner,CabinRecord home) {
		var server = owner.level().getServer();
		if (!owner.getUUID().equals(home.owner()) || owner.isSpectator() || !owner.isAlive()
			|| !CabinArboretum.inGrove(owner,home) || !HouseCats.ready(server,home)) return;
		var data = HouseCats.get(server);
		var h = data.homes.get(home.uuid());
		if (h == null || CatVisits.get(server).pending(h.cat())) return;
		var goal = data.active.get(h.cat());
		if (goal == null || goal.carried || !HouseCats.inside(home,goal.cat.blockPosition())) return;
		var cat = goal.cat;
		if (cat.isLying() || cat.isOrderedToSit() || cat.isLeashed() || cat.isPassenger() || cat.isVehicle()) return;
		var grove = owner.level();
		var entrance = CabinArboretum.world(home,CabinArboretum.ARRIVAL);
		for (var p : BlockPos.withinManhattan(entrance.south(2),2,0,1)) {
			if (!clear(grove,home,cat,p)) continue;
			if (Livestock.move(cat,grove,p.immutable()) != null)
				data.grove.deadlines.put(h.cat(),Livestock.clock(grove) + 1200);
			return;
		}
	}

	private static boolean clear(ServerLevel grove,CabinRecord home,Cat cat,BlockPos p) {
		return CabinArboretum.inside(home.upgrades().arboretum().level(),CabinArboretum.relative(home,p))
			&& HouseCats.safe(grove,cat,p) && grove.isEmptyBlock(p) && !CabinArboretum.isSpot(home,p);
	}

	boolean recall(MinecraftServer server,HouseCats.Home h,CabinRecord home) {
		deadlines.remove(h.cat());
		var cat = guests.get(h.cat());
		var pocket = server.getLevel(PocketDimension.LEVEL_KEY);
		if (cat == null || pocket == null || !pocket.isLoaded(h.bed())) return false;
		var pos = HouseCats.landing(pocket,home,cat,h.bed());
		return pos != null && Livestock.move(cat,pocket,pos) != null;
	}

	void tick(MinecraftServer server,HouseCats data) {
		if (guests.isEmpty()) return;
		var grove = CabinArboretum.level(server);
		long now = Livestock.clock(grove);
		for (var cat : List.copyOf(guests.values())) {
			if (!cat.isAlive()) { unloaded(cat); continue; }
			if (cat.isLeashed()) cat.dropLeash();
			if (cat.isPassenger()) cat.stopRiding();
			var id = cat.getUUID();
			var h = data.homeForCat(id);
			if (h == null) continue;
			var home = CabinRegistry.get(server).find(h.cabin()).orElse(null);
			if (home == null) continue;
			var owner = grove.getPlayerByUUID(home.owner());
			var tier = home.upgrades().arboretum().level();
			if (now >= deadlines.getOrDefault(id,0L) || !HouseCats.ready(server,home)
				|| owner == null || !owner.isAlive() || owner.isSpectator() || tier == 0
				|| !CabinArboretum.inside(tier,CabinArboretum.relative(home,owner.blockPosition()))
				|| !CabinArboretum.inside(tier,CabinArboretum.relative(home,cat.blockPosition()))
				|| cat.isInWall() || cat.isInWater() || cat.isOnFire() || CatFurniture.hazard(grove.getBlockState(cat.blockPosition()))) {
				cat.getNavigation().stop();
				cat.clearFire();
				if (deadlines.containsKey(id) || now % 20 == 0) recall(server,h,home);
				continue;
			}
			if (now % 10 == 0) cat.getLookControl().setLookAt(owner);
			if (now % 60 != 0 || !cat.getNavigation().isDone()) continue;
			// Only consider nearby dirt paths within this grove. A winding route may not
			// stray through the open woodland, even when both endpoints are inside.
			for (int i=0;i<8;i++) {
				var p = cat.blockPosition().offset(cat.getRandom().nextInt(9)-4,0,cat.getRandom().nextInt(9)-4);
				if (!clear(grove,home,cat,p)) continue;
				var path = cat.getNavigation().createPath(p,0);
				if (path == null || !path.canReach()) continue;
				boolean valid = true;
				for (int n=0;n<path.getNodeCount();n++) {
					var step = path.getNodePos(n);
					if (!clear(grove,home,cat,step)) { valid = false; break; }
				}
				if (valid) { cat.getNavigation().moveTo(path,.85); break; }
			}
		}
	}
}
