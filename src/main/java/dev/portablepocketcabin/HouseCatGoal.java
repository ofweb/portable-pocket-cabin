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

/** A house cat keeps a short intention, changing energy and a small memory of its own home.
 * Decisions run on the server. Nothing drains, produces items or advances while a cabin is packed. */
final class HouseCatGoal extends Goal {
	enum Mood { WATCH, EXPLORE, NAP, GREET, PETS, FOOD, WATER, PLAY, ZOOM, SCRATCH, CUDDLE, GROOM }
	private static final CatSoundVariant.CatSoundSet SOUNDS = SoundEvents.CAT_SOUNDS.get(CatSoundVariants.SoundSet.CLASSIC).adultSounds();
	private final HouseCats data;
	private final ServerLevel level;
	final Cat cat;
	private final UUID address;
	private Mood mood = Mood.WATCH;
	private long until, returnBy, nextSocial, nextVisit, nextRequest, nextPet, nextMove, sleepyAt;
	private int energy = 50;
	private BlockPos target;
	private Vec3 previousPlayer;
	private UUID visiting, playmate;
	private long loungeUntil;
	private boolean batted;
	private boolean ownerHere;
	boolean carried;

	HouseCatGoal(HouseCats data,ServerLevel level,Cat cat,UUID address) {
		this.data = data;
		this.level = level;
		this.cat = cat;
		this.address = address;
		setFlags(EnumSet.allOf(Flag.class));
		nextVisit = Livestock.clock(level) + 600;
	}

	@Override public boolean canUse() { return data.homes.containsKey(address); }
	@Override public boolean requiresUpdateEveryTick() { return true; }

	String description() {
		return cat.getName().getString() + " • " + (carried ? "In your arms" : cat.isOrderedToSit() ? "Staying" :
			mood.name().toLowerCase(Locale.ROOT)) + " • " + cat.blockPosition().toShortString();
	}

	private int random(int n) { return cat.getRandom().nextInt(n); }

	private void change(Mood m,long length) {
		mood = m;
		playmate = null;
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
			return true;
		}
		return false;
	}

	void checkVisit() {
		if (visiting == null || !cat.isAlive()) return;
		var registry = CabinRegistry.get(level.getServer());
		var home = registry.find(address).orElse(null);
		var host = registry.find(visiting).orElse(null);
		long now = Livestock.clock(level);
		if (home == null) return;
		if (host == null || now >= returnBy || !connected(home,host)) {
			home(home);
		} else if (loungeUntil > 0) {
			int index = CabinLoungeData.get(level.getServer()).address(address);
			if (now < loungeUntil && level.players().stream().anyMatch(p -> CabinLoungeRoom.address(p.blockPosition()) == index)) return;
			loungeUntil = 0;
			var friend = data.active.get(data.homes.get(visiting).cat());
			var pos = landing(level,host,cat,PocketDimension.cellCenter(host.cellIndex()).above());
			if (pos == null || friend == null) home(home);
			else {
				jumpTo(pos);
				playWith(friend);
			}
		}
	}

	private void playWith(HouseCatGoal other) {
		if (other.cat.isOrderedToSit() || other.cat.isLying() || other.carried) return;
		change(Mood.PLAY,150);
		other.change(Mood.ZOOM,130);
		playmate = other.cat.getUUID();
		approach(other.cat.blockPosition(),1.25);
		Livestock.particles(level,cat,true);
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
				Livestock.tell(player,"Use an empty hand on a clear surface to set your cat down.");
			}
			return InteractionResult.SUCCESS_SERVER;
		}
		if (carried || now < nextPet) return InteractionResult.FAIL;
		if (held.is(CatFurniture.WAND) || held.is(CookingPlants.CATNIP)) {
			if (held.is(CookingPlants.CATNIP)) held.consume(1,player);
			energy = 95;
			change(held.is(CatFurniture.WAND) ? Mood.PLAY : Mood.ZOOM,200);
			cat.getLookControl().setLookAt(player);
		} else if (CatFurniture.food(held)) {
			held.consume(1,player);
			cat.playSound(SOUNDS.eatSound().value(),.8f,1);
			nextRequest = now + 2400;
			change(Mood.GROOM,360);
		} else if (held.isEmpty()) {
			cat.playSound(SOUNDS.purrSound().value(),.8f,1);
			change(Mood.CUDDLE,100 + random(100));
			cat.getLookControl().setLookAt(player);
			nextRequest = now + 1200;
		} else return InteractionResult.FAIL;
		nextPet = now + 24;
		Livestock.particles(level,cat,true);
		return InteractionResult.SUCCESS_SERVER;
	}

	@Override public void tick() {
		long now = Livestock.clock(level);
		if (loungeUntil > 0 || !carried && now % 10 != 0) return;
		var registry = CabinRegistry.get(level.getServer());
		var c = registry.find(address).orElse(null);
		if (c == null) return;
		if (cat.isLeashed()) cat.dropLeash();
		if (cat.isPassenger()) cat.stopRiding();
		var owner = level.getPlayerByUUID(c.owner());
		if (carried) {
			if (owner == null || !owner.isAlive() || owner.isSpectator() || !inside(c,owner.blockPosition())
				|| c.lifecycle() != CabinLifecycle.DEPLOYED || now >= until) { home(c); return; }
			var forward = Vec3.directionFromRotation(0,owner.getYRot()).scale(.72);
			var pos = owner.position().add(forward).add(0,owner.getEyeHeight()*.6,0);
			if (!inside(c,BlockPos.containing(pos)) || !level.noCollision(cat,cat.getDimensions(cat.getPose()).makeBoundingBox(pos))) return;
			cat.setPos(pos);
			cat.setDeltaMovement(Vec3.ZERO);
			cat.resetFallDistance();
			return;
		}
		boolean atHome = inside(c,cat.blockPosition());
		var here = atHome ? c : registry.findByCell(PocketDimension.cellIndexAt(cat.blockPosition()).orElse(-1)).orElse(null);
		if (!atHome && (now >= returnBy || !connected(c,here) || !inside(here,cat.blockPosition()))
			|| cat.isInWall() || cat.isInWater() || cat.isOnFire() || CatFurniture.hazard(level.getBlockState(cat.blockPosition()))) {
			cat.clearFire();
			home(c);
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
		if (mood == Mood.NAP && target != null && cat.getNavigation().isDone()
			&& cat.position().distanceToSqr(Vec3.atBottomCenterOf(target)) >= 1.5) {
			// A chair was moved or a closed door blocked the path. Settle somewhere reachable.
			target = cat.blockPosition();
			sleepyAt = 0;
		}
		if (mood == Mood.NAP && target != null && cat.position().distanceToSqr(Vec3.atBottomCenterOf(target)) < 1.5) {
			if (sleepyAt == 0) sleepyAt = now + 120;
			if (now >= sleepyAt && !cat.isLying()) {
				cat.getNavigation().stop();
				cat.setLying(true);
				if (atHome) data.save(new Home(address,h.cat(),h.bed(),h.visits(),Optional.of(target),data.homes.get(address).lastSeen()));
			}
		}
		if (mood == Mood.ZOOM && now >= nextMove) {
			nextMove = now + 30;
			wander(here,1.35);
		}
		if (playmate != null && mood == Mood.PLAY && now >= nextMove) {
			nextMove = now + 20;
			var other = data.active.get(playmate);
			if (other != null && inside(here,other.cat.blockPosition()) && !other.carried && !other.cat.isLying()) {
				cat.getLookControl().setLookAt(other.cat);
				approach(other.cat.blockPosition(),1.2);
			}
		}
		if (mood == Mood.SCRATCH && target != null && !batted && cat.position().distanceToSqr(Vec3.atCenterOf(target)) < 3) {
			batted = true;
			cat.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
			cat.getLookControl().setLookAt(Vec3.atCenterOf(target));
			var toy = level.getBlockState(target);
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
		if (playmate == null && ownerHere && atHome && (mood == Mood.GREET || mood == Mood.PLAY || mood == Mood.CUDDLE || mood == Mood.PETS)) {
			cat.getLookControl().setLookAt(owner);
			if (now >= nextMove && cat.distanceToSqr(owner)>3) {
				nextMove = now + 30;
				approach(owner.blockPosition(),1.1);
			}
		}
		if ((mood == Mood.FOOD || mood == Mood.WATER) && target != null &&
			cat.position().distanceToSqr(Vec3.atCenterOf(target)) < 3) {
			var bowl = level.getBlockState(target);
			if (bowl.is(CatFurniture.BOWL) && bowl.getValue(CatFurniture.CONTENTS) > 0) {
				level.setBlockAndUpdate(target,bowl.setValue(CatFurniture.CONTENTS,0));
				cat.playSound(SOUNDS.eatSound().value(),.7f,1);
				change(Mood.GROOM,360);
			} else if (present) cat.getLookControl().setLookAt(owner);
		}
		if (mood == Mood.WATCH && ownerHere && atHome && cat.distanceToSqr(owner) < 36)
			cat.getLookControl().setLookAt(owner);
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
				if (other != null && other != this) { playWith(other); if (mood == Mood.PLAY) return; }
			}
		}
		var person = present && atHome ? owner : level.players().stream().filter(p -> p.isAlive() && !p.isSpectator()
			&& inside(here,p.blockPosition()) && p.distanceToSqr(cat)<100).findFirst().orElse(null);
		boolean quiet = person == null || previousPlayer != null && previousPlayer.distanceToSqr(person.position()) < 2;
		previousPlayer = person == null ? null : person.position();
		choose(here,person instanceof ServerPlayer p ? p : null,quiet,now);
	}

	private void choose(CabinRecord c,ServerPlayer p,boolean quiet,long now) {
		int roll = random(100);
		if (energy <= 10 || energy < 55 && roll < 28) {
			var favourite = data.homes.get(address).favourite().orElse(null);
			var spot = favourite != null && inside(c,favourite) && safe(level,cat,favourite) && random(3)>0
				? favourite : find(c,Mood.NAP);
			change(Mood.NAP,650+random(850));
			sleepyAt = 0;
			approach(spot == null ? cat.blockPosition() : spot,.75);
		} else if (p != null && (p.containerMenu != p.inventoryMenu || p.isUsingItem()) && roll < 78) {
			change(Mood.WATCH,180);
			approach(p.blockPosition(),.9);
			cat.getLookControl().setLookAt(p);
		} else if (p != null && now > nextRequest && roll < 32 && c.uuid().equals(address)) {
			nextRequest = now+1000+random(1800);
			var bowl = find(c,Mood.FOOD);
			var request = Mood.PETS;
			if (bowl != null) {
				int contents = level.getBlockState(bowl).getValue(CatFurniture.CONTENTS);
				request = contents == 1 || contents == 0 && random(2)==0 ? Mood.WATER : Mood.FOOD;
			}
			change(request,220);
			cat.playSound(SOUNDS.begForFoodSound().value(),.7f,1);
			approach(bowl == null ? p.blockPosition() : bowl,.9);
		} else if (quiet && energy > 60 && roll < 62) {
			change(Mood.ZOOM,160);
		} else if (roll < 42) {
			change(Mood.GROOM,360 + random(180));
		} else if (roll < 72) {
			var spot = find(c,Mood.PLAY);
			change(Mood.SCRATCH,160);
			if (spot != null) approach(safe(level,cat,spot.above()) ? spot.above() : spot,1.05);
			else wander(c,1);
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
		var center = PocketDimension.cellCenter(c.cellIndex());
		for (int i=0;i<16;i++) {
			if (space.maximum().getX() - space.minimum().getX() < 2 || space.maximum().getZ() - space.minimum().getZ() < 2) continue;
			int x = space.minimum().getX()+1+random(space.maximum().getX()-space.minimum().getX()-1);
			int z = space.minimum().getZ()+1+random(space.maximum().getZ()-space.minimum().getZ()-1);
			var p = center.offset(x,1,z);
			if (CabinKitchen.contains(c,p) && safe(level,cat,p.above())) p = p.above();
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
			if (purpose == Mood.FOOD) {
				if (s.is(CatFurniture.BOWL) && inside(c,pos)) return pos.immutable();
				continue;
			}
			if (purpose == Mood.PLAY) {
				if ((s.is(CatFurniture.POST) || s.is(CatFurniture.YARN) || s.is(CatFurniture.TREE)
					|| s.is(CatFurniture.PERCH) || s.is(Blocks.CRAFTING_TABLE)) && inside(c,pos)) return pos.immutable();
				continue;
			}
			boolean warm = (s.is(CatFurniture.HEAT) || s.getBlock() instanceof AbstractFurnaceBlock || s.is(Blocks.CAMPFIRE))
				&& s.getValueOrElse(BlockStateProperties.LIT,true);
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
			if (!inside(c,p) || !safe(level,cat,p) && !(soft && inside(c,pos) && level.getBlockState(p).isAir())) continue;
			int value = (soft ? 10 : 8) + random(6);
			if (value > score) { score = value; best = p.immutable(); }
		}
		return best;
	}
}
