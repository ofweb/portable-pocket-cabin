package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.animal.feline.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.portablepocketcabin.HouseCats.*;
import dev.portablepocketcabin.CatMotion.Action;

/** A house cat keeps a short intention, changing energy and a small memory of its own home.
 * Decisions run on the server. Nothing drains, produces items or advances while a cabin is packed. */
final class HouseCatGoal extends Goal {
	enum Mood { INSPECT, WATCH, EXPLORE, NAP, GREET, PETS, TREAT, FOOD, WATER, PLAY, ZOOM, SCRATCH, CUDDLE, GROOM, BEDSIDE }
	private static final CatSoundVariant.CatSoundSet SOUNDS = SoundEvents.CAT_SOUNDS.get(CatSoundVariants.SoundSet.CLASSIC).adultSounds();
	private final HouseCats data;
	private final CatRoutines.Observer routineObserver = new CatRoutines.Observer();
	private final ServerLevel level;
	final Cat cat;
	private final UUID address;
	private Mood mood = Mood.WATCH;
	private CatWindowWatch window;
	final CatCuriosity curiosity = new CatCuriosity();
	private CatRequest request;
	private CatGreenhouse greenhouse;
	private long until, returnBy, nextSocial, nextVisit, nextRequest, nextPet, nextMove, sleepyAt;
	private int energy = 50;
	final CatLap lap = new CatLap();
	private BlockPos target;
	private Vec3 previousPlayer;
	private UUID visiting;
	CatChase chase;
	private UUID watching;
	private int fishPool = -1;
	private CatKitchenWatch kitchen;
	CatBedtime bedtime;
	private long loungeUntil;
	private boolean batted;
	private BlockPos toySpot;
	private long started;
	private float circleYaw;
	private boolean ownerHere;
	private boolean returning;
	boolean carried;

	HouseCatGoal(HouseCats data,ServerLevel level,Cat cat,UUID address) {
		this.data = data;
		this.level = level;
		this.cat = cat;
		this.address = address;
		setFlags(EnumSet.allOf(Flag.class));
		nextVisit = Livestock.clock(level) + 600;
		nextRequest = Livestock.clock(level) + 400; // Settle in before asking for anything.
	}

	@Override public boolean canUse() { return data.homes.containsKey(address); }
	@Override public boolean requiresUpdateEveryTick() { return true; }

	String description() {
		return cat.getName().getString() + " • " + (carried ? "In your arms" : cat.isOrderedToSit() ? "Staying" :
			mood.name().toLowerCase(Locale.ROOT)) + " • " + cat.blockPosition().toShortString() + " • " + CatDiet.preference(cat);
	}

	private int random(int n) { return cat.getRandom().nextInt(n); }

	private void change(Mood m,long length) {
		if (mood == Mood.INSPECT) curiosity.finish();
		if (chase != null) chase.stop();
		if (lap.occupied()) lap.leave(cat,CabinRegistry.get(level.getServer()).find(address).orElse(null));
		mood = m;
		started = Livestock.clock(level);
		toySpot = null;
		CatSignal.show(cat,m == Mood.ZOOM ? Action.ZOOM : Action.IDLE,(int)length);
		window = null;
		request = null;
		greenhouse = null;
		watching = null;
		fishPool = -1;
		kitchen = null;
		bedtime = null;
		batted = false;
		until = Livestock.clock(level) + length;
		target = null;
		nextMove = 0;
		cat.getNavigation().stop();
		cat.setLying(false);
		cat.setInSittingPose(m == Mood.GROOM || cat.isOrderedToSit());
	}

	private void approach(BlockPos dest,double speed) {
		target = dest.immutable();
		cat.getNavigation().moveTo(dest.getX()+.5,dest.getY(),dest.getZ()+.5,speed);
	}

	private void jumpTo(BlockPos destination) {
		change(Mood.WATCH,50);
		cat.teleportTo(destination.getX()+.5,destination.getY(),destination.getZ()+.5);
		cat.setDeltaMovement(Vec3.ZERO);
		cat.resetFallDistance();
		carried = false;
	}

	// Use the existing goal so a visit never competes with a chase, lap or nap.
	void watchFish(CabinRecord c) {
		if (!availableForPlay() || visiting != null || chase != null || lap.occupied() || mood == Mood.NAP || cat.isInSittingPose()
			|| !inside(c,cat.blockPosition()) || cat.isPassenger() || random(3) != 0) return;
		var pools = c.upgrades().livestock().aquaculture().pools();
		int first = random(4);
		for (int n=0; n<4; n++) {
			int i = (first+n)%4;
			if (pools.get(i).count() == 0) continue;
			var spot = AquacultureRoom.origin(c).offset(11,-4,i<2 ? 4 : 14);
			if (!safe(level,cat,spot)) continue;
			jumpTo(spot);
			fishPool = i;
			float yaw = (i%2 == 0 ? Direction.WEST : Direction.EAST).toYRot();
			cat.setYRot(yaw);
			cat.setYHeadRot(yaw);
			cat.setYBodyRot(yaw);
			until = Livestock.clock(level) + 600 + random(600);
			cat.setInSittingPose(true);
			return;
		}
	}

	boolean place(CabinRecord c,BlockPos p) {
		if (!inside(c,p) || !safe(level,cat,p)) return false;
		jumpTo(p);
		return true;
	}

	boolean home(CabinRecord c) {
		var h = data.homes.get(address);
		var dest = landing(level,c,cat,h.bed());
		if (dest == null) return false;
		jumpTo(dest);
		CatVisits.get(level.getServer()).clear(cat.getUUID());
		returning = false;
		returnBy = 0;
		visiting = null;
		loungeUntil = 0;
		nextVisit = Livestock.clock(level) + 2400 + random(2400);
		return true;
	}

	private boolean open(CabinRecord c) {
		if (c == null || !c.progression().lounge() || !ready(level.getServer(),c)) return false;
		var h = data.homes.get(c.uuid());
		return h != null && h.visits();
	}

	private boolean connected(CabinRecord c,CabinRecord other) {
		var lounges = CabinLoungeData.get(level.getServer());
		int index = lounges.address(c.uuid());
		return index >= 0 && open(c) && open(other) && lounges.address(other.uuid()) == index;
	}

	boolean visit(CabinRecord c) {
		if (carried || cat.isOrderedToSit() || !inside(c,cat.blockPosition()) || !open(c)) return false;
		var lounges = CabinLoungeData.get(level.getServer());
		var hall = lounges.hall(lounges.address(address));
		if (hall == null) return false;
		var registry = CabinRegistry.get(level.getServer());
		int start = random(hall.members().size());
		for (int i = 0; i < hall.members().size(); i++) {
			var id = hall.members().get((start+i)%hall.members().size()).cabin();
			if (address.equals(id)) continue;
			var host = registry.find(id).orElse(null);
			if (!connected(c,host)) continue;
			var friend = data.active.get(data.homes.get(id).cat());
			if (friend == null || friend.carried || !inside(host,friend.cat.blockPosition())) continue;
			var pos = landing(level,host,cat,PocketDimension.cellCenter(host.cellIndex()).above());
			if (pos == null) continue;
			visiting = id;
			returnBy = Livestock.clock(level) + 900 + random(900);
			// Pause en route in a lounge with observers. Empty halls receive no chunk tickets.
			int index = lounges.address(address);
			var center = CabinLoungeRoom.center(index).above();
			if (level.players().stream().anyMatch(p -> CabinLoungeRoom.address(p.blockPosition()) == index)
				&& safe(level,cat,center)) {
				jumpTo(center);
				loungeUntil = Livestock.clock(level) + 130;
				var slot = hall.members().stream().filter(m -> m.cabin().equals(id)).findFirst().orElseThrow().slot();
				approach(CabinLoungeRoom.door(index,slot).relative(slot < 4 ? Direction.SOUTH : Direction.NORTH),.85);
			} else {
				jumpTo(pos);
				playWith(friend);
			}
			CatVisits.get(level.getServer()).track(cat);
			return true;
		}
		return false;
	}

	void checkVisit() {
		if (!cat.isAlive()) return;
		var visits = CatVisits.get(level.getServer());
		if (visiting == null && !visits.pending(cat.getUUID())) return;
		visits.track(cat);
		var registry = CabinRegistry.get(level.getServer());
		var home = registry.find(address).orElse(null);
		var host = visiting == null ? null : registry.find(visiting).orElse(null);
		long now = Livestock.clock(level);
		if (home == null) return;
		if (visiting == null && inside(home,cat.blockPosition())) {
			visits.clear(cat.getUUID());
			returning = false;
			return;
		}
		if (returning || host == null || now >= returnBy || !connected(home,host)) {
			// A reloaded visitor has no valid play session. Wait safely if its home is obstructed.
			if (!returning || now % 20 == 0) {
				returning = true;
				if (chase != null) chase.stop();
				cat.getNavigation().stop();
				if (level.isLoaded(data.homes.get(address).bed())) home(home);
			}
		} else if (loungeUntil > 0) {
			int index = CabinLoungeData.get(level.getServer()).address(address);
			if (now < loungeUntil && level.players().stream().anyMatch(p -> CabinLoungeRoom.address(p.blockPosition()) == index)) return;
			loungeUntil = 0;
			var friend = data.active.get(data.homes.get(visiting).cat());
			var pos = landing(level,host,cat,PocketDimension.cellCenter(host.cellIndex()).above());
			if (pos == null || friend == null) { returning = true; home(home); }
			else {
				jumpTo(pos);
				visits.track(cat);
				playWith(friend);
			}
		}
	}

	void playWith(HouseCatGoal other) {
		if (other.address.equals(visiting)) CatChase.start(this,other,level);
		else if (address.equals(other.visiting)) CatChase.start(other,this,level);
	}

	private boolean availableForPlay() {
		return !carried && !returning && loungeUntil == 0 && cat.isAlive() && !cat.isOrderedToSit()
			&& !cat.isLying() && data.active.get(cat.getUUID()) == this;
	}

	CabinRecord playRoom(HouseCatGoal host) {
		if (!host.address.equals(visiting) || host.visiting != null || !availableForPlay() || !host.availableForPlay())
			return null;
		var registry = CabinRegistry.get(level.getServer());
		var home = registry.find(address).orElse(null);
		var room = registry.find(visiting).orElse(null);
		return home != null && connected(home,room) && inside(room,cat.blockPosition())
			&& inside(room,host.cat.blockPosition()) ? room : null;
	}

	void beginChase(CatChase session,int duration) {
		change(Mood.PLAY,duration);
		chase = session;
		nextSocial = until + 480;
	}

	void endChase(CatChase session) {
		if (chase != session) return;
		chase = null;
		cat.getNavigation().stop();
		mood = Mood.WATCH;
		until = Livestock.clock(level) + 60;
	}

	InteractionResult interact(ServerPlayer player,ItemStack held) {
		var c = CabinRegistry.get(level.getServer()).find(address).orElse(null);
		if (!ready(level.getServer(),c) || !c.isHousehold(player.getUUID())) return InteractionResult.FAIL;
		long now = Livestock.clock(level);
		if (held.isEmpty() && player.isShiftKeyDown()) {
			if (!c.owner().equals(player.getUUID()) || !inside(c,player.blockPosition()) || !inside(c,cat.blockPosition()))
				return InteractionResult.FAIL;
			if (carried) home(c);
			else {
				cat.setOrderedToSit(false);
				change(Mood.CUDDLE,300);
				carried = true;
				CatSignal.show(cat,Action.HELD,260);
				Livestock.tell(player,"Use an empty hand on a clear surface to set your cat down.");
			}
			return InteractionResult.SUCCESS_SERVER;
		}
		if (carried) return InteractionResult.FAIL;
		if (held.isEmpty() && lap.continuing(player,now)) {
			lap.stroke(player,cat,now);
			CatSignal.show(cat,Action.PET,20);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (now < nextPet) return InteractionResult.FAIL;
		if (held.is(CatFurniture.WAND) || held.is(CookingPlants.CATNIP)) {
			if (held.is(CookingPlants.CATNIP)) held.consume(1,player);
			energy = 95;
			change(held.is(CatFurniture.WAND) ? Mood.PLAY : Mood.ZOOM,200);
			watching = player.getUUID();
			cat.getLookControl().setLookAt(player);
		} else if (CatFurniture.food(held)) {
			if (request != null && !request.accepts(held)) return InteractionResult.FAIL;
			CatDiet.ate(cat,CatDiet.serving(held));
			held.consume(1,player);
			CatCareMemory.remember(cat,c,player.getUUID());
			CatRoutines.rememberMeal(level,c,cat);
			cat.playSound(SOUNDS.eatSound().value(),.8f,1);
			nextRequest = now + 2400;
			change(Mood.GROOM,360);
			CatSignal.show(cat,Action.EAT,30);
		} else if (held.isEmpty()) {
			CatCareMemory.remember(cat,c,player.getUUID());
			lap.stroke(player,cat,now);
			if (!lap.occupied() && !cat.isOrderedToSit()) {
				change(Mood.CUDDLE,100 + random(100));
				watching = player.getUUID();
			}
			cat.getLookControl().setLookAt(player);
			CatSignal.show(cat,Action.PET,20);
			nextRequest = now + 1200;
		} else return InteractionResult.FAIL;
		nextPet = now + 24;
		Livestock.particles(level,cat,true);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override public void tick() {
		long now = Livestock.clock(level);
		if (mood == Mood.NAP && sleepyAt >= now && sleepyAt - now <= 32 && !cat.isOrderedToSit()) {
			float yaw = circleYaw + (32 - (sleepyAt - now)) * 11.25f;
			cat.setYRot(yaw);
			cat.setYBodyRot(yaw);
			cat.setYHeadRot(yaw);
		}
		if (returning || loungeUntil > 0 || !carried && !lap.occupied() && now % 10 != 0) return;
		var registry = CabinRegistry.get(level.getServer());
		var c = registry.find(address).orElse(null);
		if (c == null) return;
		if (cat.isLeashed()) cat.dropLeash();
		if (cat.isPassenger()) cat.stopRiding();
		var owner = level.getPlayerByUUID(c.owner());
		if (carried) {
			if (owner == null || !owner.isAlive() || owner.isSpectator() || !inside(c,owner.blockPosition())
				|| c.lifecycle() != CabinLifecycle.DEPLOYED || now >= until) { home(c); return; }
			if (until - now <= 40) CatSignal.show(cat,Action.WRIGGLE,40);
			cat.setYBodyRot(owner.getYRot()+90);
			cat.setYRot(owner.getYRot()+90);
			cat.setYHeadRot(owner.getYRot()+90);
			var forward = Vec3.directionFromRotation(0,owner.getYRot()).scale(.72);
			var pos = owner.position().add(forward).add(0,owner.getEyeHeight()*.6,0);
			if (!inside(c,BlockPos.containing(pos)) || !level.noCollision(cat,cat.getDimensions(cat.getPose()).makeBoundingBox(pos))) return;
			cat.setPos(pos);
			cat.setDeltaMovement(Vec3.ZERO);
			cat.resetFallDistance();
			return;
		}
		if (lap.occupied()) {
			if (lap.tick(level,c,cat,now)) return;
			change(Mood.WATCH,50);
		}
		boolean atHome = inside(c,cat.blockPosition());
		var here = atHome ? c : registry.findByCell(PocketDimension.cellIndexAt(cat.blockPosition()).orElse(-1)).orElse(null);
		if (!atHome && (now >= returnBy || !connected(c,here) || !inside(here,cat.blockPosition()))
			|| cat.isInWall() || cat.isInWater() || cat.isOnFire() || CatFurniture.hazard(level.getBlockState(cat.blockPosition()))) {
			cat.clearFire();
			home(c);
			return;
		}
		if (AquacultureRoom.inside(c,cat.blockPosition()) && !cat.isOrderedToSit()) {
			if (fishPool < 0 || now >= until || owner == null || !owner.isAlive() || owner.isSpectator()
				|| !AquacultureRoom.inside(c,owner.blockPosition())
				|| c.upgrades().livestock().aquaculture().pools().get(fishPool).count() == 0) {
				if (ready(level.getServer(),c) && level.isLoaded(data.homes.get(address).bed())) home(c);
			} else {
				var fish = AquacultureRoom.pool(c,fishPool).offset(fishPool%2==0 ? 5 : 1,1,2);
				cat.getLookControl().setLookAt(Vec3.atCenterOf(fish));
				if (now%100 == 0 && random(4) == 0) CatSignal.show(cat,Action.CHATTER,30);
			}
			return;
		}
		if (chase != null) {
			chase.tick(now);
			return;
		}
		if (c.lifecycle() != CabinLifecycle.DEPLOYED || c.upgrades().operationInProgress() || cat.isOrderedToSit()) {
			cat.getNavigation().stop();
			return;
		}
		if (now % 20 == 0) energy = Math.clamp(energy + (cat.isLying() ? 3 : mood == Mood.ZOOM ? -4 : -1),0,100);
		var h = data.homes.get(address);
		boolean present = owner != null && owner.isAlive() && !owner.isSpectator() && inside(c,owner.blockPosition());
		if (present && (!ownerHere || now - h.lastSeen() >= 100)) {
			if (!ownerHere && atHome && now - h.lastSeen() > 400 && (!cat.isLying() || random(3)>0)) {
				change(Mood.GREET,120);
				cat.playSound(SOUNDS.purreowSound().value(),.8f,1);
				approach(owner.blockPosition(),1.2);
			}
			data.save(new Home(address,h.cat(),h.bed(),h.visits(),h.favourite(),now));
		}
		ownerHere = present;
		if (bedtime != null) {
			if (present && atHome && bedtime.tick(level,cat,owner)) return;
			change(Mood.WATCH,70);
			return;
		}
		if (present && atHome && owner.isSleeping() && owner.getSleepingPos().isPresent() && now % 20 == 0) {
			change(Mood.BEDSIDE,20);
			bedtime = CatBedtime.join(level,c,cat,owner.getSleepingPos().get());
			if (bedtime != null) bedtime.tick(level,cat,owner);
			return;
		}
		if (mood == Mood.INSPECT) {
			if (atHome && now < until && curiosity.inspect(level,cat,target,now)) return;
			change(Mood.WATCH,30);
			return;
		}
		if (atHome && energy > 15 && (mood == Mood.WATCH && watching == null && window == null
			|| mood == Mood.EXPLORE && greenhouse == null || now >= until && !cat.isLying())) {
			var beside = curiosity.approach(level,c,cat,now);
			if (beside != null) {
				change(Mood.INSPECT,160);
				approach(beside,.85);
				return;
			}
		}
		if (atHome && !cat.isLying() && now % 40 == 0) routineObserver.look(level,c,cat);
		if (mood == Mood.NAP && target != null && cat.getNavigation().isDone()
			&& cat.position().distanceToSqr(Vec3.atBottomCenterOf(target)) >= 1.5) {
			// A chair was moved or a closed door blocked the path. Settle somewhere reachable.
			target = cat.blockPosition();
			sleepyAt = 0;
		}
		if (mood == Mood.NAP && target != null && cat.position().distanceToSqr(Vec3.atBottomCenterOf(target)) < 1.5) {
			if (sleepyAt == 0) sleepyAt = now + 120;
			if (sleepyAt - now == 40) {
				cat.getNavigation().stop();
				circleYaw = cat.getYRot();
				CatSignal.show(cat,Action.CIRCLE,40);
			}
			if (now >= sleepyAt && !cat.isLying()) {
				CatSignal.show(cat,random(2) == 0 ? Action.CURL : Action.SIDE,1600);
				cat.getNavigation().stop();
				cat.setLying(true);
			} else if (atHome && cat.isLying() && sleepyAt > 0 && now >= sleepyAt + 40) {
				// Credit the surface under the paws only after two uninterrupted seconds asleep.
				sleepyAt = -1;
				var actual = BlockPos.containing(cat.getX(),cat.getY() - .02,cat.getZ()).above();
				if (inside(c,actual) && CatPlaces.comfortable(level,cat,actual)) {
					CatPlaces.remember(cat,h.favourite(),actual);
					data.save(new Home(address,h.cat(),h.bed(),h.visits(),Optional.of(actual),data.homes.get(address).lastSeen()));
				}
			}
		}
		if (greenhouse != null && !greenhouse.watch(level,cat)) {
			greenhouse = null;
			until = now;
		}
		if (mood == Mood.ZOOM && now >= nextMove) {
			nextMove = now + 30;
			wander(here,1.35);
			if (cat.onGround() && random(3) == 0) cat.getJumpControl().jump();
		}
		if (mood == Mood.SCRATCH && toySpot != null && !batted && cat.position().distanceToSqr(Vec3.atCenterOf(toySpot)) < 2.25
			&& cat.position().distanceToSqr(Vec3.atBottomCenterOf(target)) < .64) {
			var target = toySpot;
			cat.getNavigation().stop();
			batted = true;
			cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
			CatSignal.face(cat,target);
			var toy = level.getBlockState(target);
			if (toy.is(CatFurniture.POST) || toy.is(CatFurniture.TREE)) CatSignal.show(cat,Action.SCRATCH,66);
			else if (toy.is(CatFurniture.YARN)) CatSignal.show(cat,Action.BAT,20);
			else CatSignal.show(cat,Action.SNIFF,35);
			if (atHome && toy.is(CatFurniture.YARN) && !CabinProtection.isProtected(level,target)
				&& !CabinCorridors.isPaused(level,target)) {
				// Only the dedicated toy can be knocked off a table. Keep it as a block.
				var to = target.relative(Direction.Plane.HORIZONTAL.getRandomDirection(cat.getRandom()));
				for (int i=0;i<2 && inside(c,to) && level.getBlockState(to).isAir();i++,to=to.below()) {
					if (!safe(level,cat,to) || CabinProtection.isProtected(level,to) || CabinCorridors.isPaused(level,to)) continue;
					if (level.setBlockAndUpdate(to,toy) && !level.removeBlock(target,false)) level.removeBlock(to,false);
					break;
				}
			}
		}
		if (atHome && (mood == Mood.GREET || mood == Mood.PLAY || mood == Mood.CUDDLE)) {
			var partner = watching == null ? owner : level.getPlayerByUUID(watching);
			if (partner == null || !partner.isAlive() || partner.isSpectator() || !c.isHousehold(partner.getUUID())
				|| !inside(c,partner.blockPosition())) {
				change(Mood.WATCH,30);
				return;
			}
			cat.getLookControl().setLookAt(partner);
			if (mood == Mood.GREET && cat.distanceToSqr(partner) < 1.65 && !batted) {
				batted = true;
				CatSignal.show(cat,Action.GREET,36);
			}
			if (mood == Mood.PLAY && cat.distanceToSqr(partner) < 16 && cat.hasLineOfSight(partner)) {
				long phase = (now-started)%80;
				if (phase < 20) {
					if (cat.distanceToSqr(partner) > 3) cat.getNavigation().moveTo(partner,.65);
					CatSignal.show(cat,Action.STALK,20);
				} else if (phase < 40) {
					cat.getNavigation().stop();
					CatSignal.show(cat,Action.WIGGLE,20);
				} else if (phase < 50) {
					if (cat.onGround()) cat.getJumpControl().jump();
					cat.getNavigation().moveTo(partner,1.25);
					CatSignal.show(cat,Action.POUNCE,16);
				} else if (phase >= 60 && cat.distanceToSqr(partner) < 3) CatSignal.show(cat,Action.BAT,20);
				nextMove = now + 10;
			}
			if (now >= nextMove && cat.distanceToSqr(partner) > (mood == Mood.GREET ? 1 : 3)) {
				nextMove = now + 30;
				approach(partner.blockPosition(),1.1);
			}
		}
		if (request != null) {
			switch (request.tick(level,c,cat,now)) {
				case WAITING -> { return; }
				case FINISHED -> change(Mood.WATCH,50);
				case ATE -> {
					var action = mood == Mood.WATER ? Action.DRINK : Action.EAT;
					change(Mood.GROOM,360);
					cat.setInSittingPose(false);
					CatSignal.show(cat,action,44);
				}
			}
			return;
		}
		if (kitchen != null) {
			var cook = level.getPlayerByUUID(watching);
			if (now < until && atHome && cook instanceof ServerPlayer chef && cook.isAlive() && !cook.isSpectator()
				&& c.isHousehold(watching) && kitchen.tick(level,cat,chef,now)) return;
			var previous = kitchen;
			change(Mood.WATCH,30);
			previous.stepDown(level,c,cat);
			return;
		}
		if (window != null) {
			if (atHome && now < until && window.tick(level,c,cat)) return;
			change(Mood.WATCH,20);
			return;
		}
		if (mood == Mood.WATCH && atHome) {
			var person = watching == null ? owner : level.getPlayerByUUID(watching);
			if (person != null && person.isAlive() && !person.isSpectator() && c.isHousehold(person.getUUID())
				&& inside(c,person.blockPosition()) && cat.distanceToSqr(person) < 36)
				cat.getLookControl().setLookAt(person);
		}
		if (mood == Mood.GROOM && now - started >= 44) cat.setInSittingPose(true);
		if (now < until) return;
		if (cat.isLying()) { change(Mood.WATCH,70); return; } // allow the wake-up stretch
		if (atHome && now >= nextVisit) {
			nextVisit = now + 1600 + random(2000);
			if (h.visits() && random(2)==0 && visit(c)) return;
		}
		if (now >= nextSocial) {
			nextSocial = now + 480;
			for (var nearby : level.getEntitiesOfClass(Cat.class,cat.getBoundingBox().inflate(6))) {
				var other = data.active.get(nearby.getUUID());
				if (other != null && other != this) { playWith(other); if (chase != null) return; }
			}
		}
		var person = atHome ? CatCareMemory.choose(cat,c,level.players().stream()
			.filter(p -> (p == owner || p.distanceToSqr(cat) < 100) && inside(c,p.blockPosition())).toList(), this::random) : null;
		if (person != null && energy > 25 && person.containerMenu == person.inventoryMenu && !person.isUsingItem()) {
			var plan = CatRoutines.anticipate(level,c,cat);
			if (plan != null) {
				change(Mood.WATCH,plan.waitTicks());
				watching = person.getUUID();
				if (!cat.blockPosition().equals(plan.destination())) approach(plan.destination(),.9);
				return;
			}
		}
		boolean quiet = person == null || previousPlayer != null && previousPlayer.distanceToSqr(person.position()) < 2;
		previousPlayer = person == null ? null : person.position();
		choose(here,person,quiet,now);
	}

	private void choose(CabinRecord c,ServerPlayer p,boolean quiet,long now) {
		int roll = random(100);
		if (energy <= 10 || energy < 55 && roll < 28) {
			var spot = address.equals(c.uuid()) ? CatPlaces.choose(level,cat,data.homes.get(address).favourite(),
				pos -> inside(c,pos),this::random) : null;
			if (spot == null) spot = find(c,Mood.NAP);
			change(Mood.NAP,650+random(850));
			sleepyAt = 0;
			approach(spot == null ? cat.blockPosition() : spot,.75);
		} else if (p != null && c.uuid().equals(address) && p.getVehicle() instanceof FurnitureSeat && roll < 65) {
			change(Mood.CUDDLE,80);
			if (!lap.invite(cat,c,p,now)) until = now + 30;
		} else if (p != null && (p.containerMenu != p.inventoryMenu || p.isUsingItem()) && roll < 78) {
			change(Mood.WATCH,180);
			watching = p.getUUID();
			kitchen = CatKitchenWatch.start(level,c,cat,p);
			if (kitchen == null && !(p.containerMenu instanceof CookingMenu)) approach(p.blockPosition(),.9);
			cat.getLookControl().setLookAt(p);
		} else if (p != null && now > nextRequest && roll < 32 && c.uuid().equals(address) && c.isHousehold(p.getUUID())) {
			nextRequest = now+1000+random(1800);
			var want = switch (random(4)) {
				case 0 -> Mood.PETS;
				case 1 -> Mood.TREAT;
				case 2 -> Mood.WATER;
				default -> Mood.FOOD;
			};
			var invitation = CatRequest.plan(level,c,cat,p,now,want);
			change(invitation.mood,CatRequest.DURATION);
			request = invitation;
		} else if (quiet && energy > 60 && roll < 62) {
			change(Mood.ZOOM,160);
		} else if (roll < 42) {
			change(Mood.GROOM,360 + random(180));
		} else if (roll >= 72 && roll < 83 && c.uuid().equals(address) && !c.upgrades().windows().windows().isEmpty()) {
			change(Mood.WATCH,180+random(160));
			window = CatWindowWatch.start(level,c,cat);
			if (window == null) {
				change(Mood.EXPLORE,300);
				explore(c);
			}
		} else if (roll < 72) {
			var spot = find(c,Mood.PLAY);
			change(Mood.SCRATCH,160);
			if (spot != null) {
				for (var side : Direction.Plane.HORIZONTAL) {
					var feet = spot.relative(side);
					if (!inside(c,feet) || !safe(level,cat,feet)) continue;
					var path = cat.getNavigation().createPath(feet,0);
					if (!cat.blockPosition().equals(feet) && (path == null || !path.canReach())) continue;
					toySpot = spot;
					approach(feet,1.05);
					return;
				}
			}
			wander(c,1);
		} else {
			change(Mood.EXPLORE,300+random(260));
			explore(c);
		}
	}

	private void explore(CabinRecord c) {
		if (LivestockRoom.inside(c,cat.blockPosition())!=null) {
			var main = landing(level,c,cat,PocketDimension.cellCenter(c.cellIndex()).above());
			if (main != null) jumpTo(main);
			return;
		}
		if (c.uuid().equals(address) && !c.upgrades().livestock().pens().isEmpty() && random(5)==0) {
			var pens = Arrays.stream(LivestockState.Kind.values()).filter(k -> c.upgrades().livestock().pen(k).tier()>0).toList();
			if (pens.isEmpty()) return;
			var k = pens.get(random(pens.size()));
			var dest = LivestockRoom.exit(c,k,c.upgrades().livestock().pen(k)).north();
			if (safe(level,cat,dest)) { jumpTo(dest); return; }
		}
		var rooms = c.progression().rooms().stream().flatMap(r -> r.space().stream()).toList();
		if (rooms.isEmpty() || random(4)==0) {
			approach(PocketDimension.cellCenter(c.cellIndex()).above(),.85);
			return;
		}
		var space = rooms.get(random(rooms.size()));
		greenhouse = CatGreenhouse.plan(level,c,cat,space);
		if (greenhouse != null) {
			approach(greenhouse.aisle(),greenhouse.bee() == null ? .85 : .6);
			return;
		}
		var center = PocketDimension.cellCenter(c.cellIndex());
		for (int i=0;i<16;i++) {
			if (space.maximum().getX() - space.minimum().getX() < 2 || space.maximum().getZ() - space.minimum().getZ() < 2) continue;
			int x = space.minimum().getX()+1+random(space.maximum().getX()-space.minimum().getX()-1);
			int z = space.minimum().getZ()+1+random(space.maximum().getZ()-space.minimum().getZ()-1);
			var p = center.offset(x,1,z);
			if (CabinKitchen.contains(c,p) && CatKitchenWatch.available(level,cat,p,null)) p = p.above();
			if (safe(level,cat,p)) { approach(p,.9); return; }
		}
		wander(c,.9);
	}

	private void wander(CabinRecord c,double speed) {
		for (int i=0;i<12;i++) {
			var p = cat.blockPosition().offset(random(13)-6,0,random(13)-6);
			if (inside(c,p) && safe(level,cat,p)) { approach(p,speed); return; }
		}
	}

	// Inspect only a small local volume at decision time. Never ask an unloaded chunk for a state.
	BlockPos find(CabinRecord c,Mood purpose) {
		BlockPos best = null;
		int score = 0;
		for (var pos : BlockPos.withinManhattan(cat.blockPosition(),5,2,5)) {
			if (!level.isLoaded(pos)) continue;
			var s = level.getBlockState(pos);
			if (s.isAir()) continue;
			if (purpose == Mood.PLAY) {
				if ((s.is(CatFurniture.POST) || s.is(CatFurniture.YARN) || s.is(CatFurniture.TREE)
					|| s.is(CatFurniture.PERCH) || s.is(Blocks.CRAFTING_TABLE)) && inside(c,pos)) return pos.immutable();
				continue;
			}
			boolean warm = CatPlaces.warm(s);
			boolean soft = CatFurniture.soft(s);
			if (!warm && !soft) continue;
			var p = pos.above();
			if (warm) {
				var front = s.getValueOrElse(BlockStateProperties.HORIZONTAL_FACING,Direction.NORTH);
				p = pos.relative(front);
				for (int side=0; side<3 && !(inside(c,p) && safe(level,cat,p)); side++) {
					front = front.getClockWise();
					p = pos.relative(front);
				}
			}
			if (!inside(c,p) || !safe(level,cat,p) && !(soft && inside(c,pos) && CatPlaces.softLanding(level,p))) continue;
			int value = (soft ? 10 : 8) + random(6);
			if (value > score) { score = value; best = p.immutable(); }
		}
		return best;
	}
}
