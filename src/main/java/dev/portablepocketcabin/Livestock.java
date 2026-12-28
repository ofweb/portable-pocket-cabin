package dev.portablepocketcabin;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.item.*;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

/** Server-authoritative transfers, affection and timed husbandry. */
final class Livestock {
	static void register() {
		LivestockFeed.register();
		LivestockMenu.register();
		net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
			if(!(entity.level() instanceof ServerLevel level) || level.dimension()!=PocketDimension.LEVEL_KEY || !(entity instanceof Animal)) return;
			var registry=CabinRegistry.get(level.getServer());
			var c=registry.findByCell(PocketDimension.cellIndexAt(entity.blockPosition()).orElse(-1)).orElse(null);
			var k=Kind.of(entity.getType());
			if(c==null || k==null) return;
			var farm=c.upgrades().livestock();
			if(farm.pen(k).residents().containsKey(entity.getUUID()))
				registry.updateUpgradeState(c.uuid(),c.upgrades().withLivestock(farm.pen(k,farm.pen(k).update(entity.getUUID(),null))));
		});
		UseEntityCallback.EVENT.register((player,world,hand,entity,hit)-> {
			if(!(player instanceof ServerPlayer actor) || !(entity instanceof Animal animal)
				|| world.dimension()!=PocketDimension.LEVEL_KEY) return InteractionResult.PASS;
			var registry=CabinRegistry.get(actor.level().getServer());
			var c=registry.findByCell(PocketDimension.cellIndexAt(entity.blockPosition()).orElse(-1)).orElse(null);
			if(c==null) return InteractionResult.PASS;
			var k=LivestockRoom.inside(c,entity.blockPosition());
			if(k==null) return InteractionResult.PASS;
			if(!allowed(actor,c) || actor.isSpectator()) return InteractionResult.FAIL;
			var held=player.getItemInHand(hand);
			if(held.is(Items.LEAD) || held.is(Items.NAME_TAG)) return InteractionResult.PASS;
			var farm=c.upgrades().livestock();
			var p=farm.pen(k);
			var care=p.residents().get(animal.getUUID());
			if(care==null) return InteractionResult.FAIL;
			long now=clock(actor.level());
			int food=LivestockFeed.quality(k,held.getItem());
			if(actor.isShiftKeyDown() && held.isEmpty() && actor.getUUID().equals(c.owner())) {
				care=care.protect();
				tell(actor,care.protectedAnimal()?"Protected from automatic slaughter":"Individual protection off");
			} else if(held.isEmpty() || food>0) {
				if(food>0 && care.fedUntil()<=now) {
					if(!ItemStack.isSameItemSameComponents(held,new ItemStack(held.getItem()))) return InteractionResult.FAIL;
					held.consume(1,actor);
					care=care.feed(food,now);
				}
				var updated=care.pet(actor.getUUID(),now);
				if(updated!=care) particles(actor.level(),animal,true);
				care=updated;
				tell(actor,animal.getName().getString()+" • "+care.mood()+"% happy • "+(care.fedUntil()>now?"Fed":"Hungry")
					+(care.protectedAnimal() || animal.hasCustomName()?" • Protected":""));
			} else return InteractionResult.FAIL;
			registry.updateUpgradeState(c.uuid(),c.upgrades().withLivestock(farm.pen(k,p.update(animal.getUUID(),care))));
			return InteractionResult.SUCCESS_SERVER;
		});
		ServerTickEvents.END_SERVER_TICK.register(server->{
			if(server.getTickCount()%20!=0) return;
			var level=server.getLevel(PocketDimension.LEVEL_KEY);
			if(level==null) return;
			var registry=CabinRegistry.get(server);
			for(var c:registry.cabins()) {
				var farm=c.upgrades().livestock();
				if(farm.pens().isEmpty() && c.upgrades().greenhouse().level()==0) continue;
				if(!CabinSimulation.shouldSimulate(c) || CabinCorridors.hasPending(server,c.uuid()) || CabinGreenhouseGrowth.hasPending(server,c.uuid())) continue;
				boolean ready=CabinAutomation.ready(server,c);
				var storage=c.upgrades().storage();
				long now=clock(level);
				for(var k:Kind.values()) {
					var p=farm.pen(k);
					if(p.tier()==0 || !level.isLoaded(LivestockRoom.center(c,k))) continue;
					if(!level.getBlockState(LivestockRoom.exit(c,k,p)).is(ArboretumBlocks.PEN_DOOR)
						|| !level.getBlockState(LivestockRoom.door(c,k)).is(ArboretumBlocks.PEN_DOOR)) LivestockRoom.build(level,c,k,p);
					if(p.residents().isEmpty()) continue;
					var job=new Work(level,k,p,storage);
					job.animate(now);
					if(!ready || !level.isPositionEntityTicking(LivestockRoom.center(c,k)) || p.cursor()+MINUTE>now) continue;
					job.advance(now,CabinKitchen.installed(c));
					if(!job.pen.equals(p)) farm=farm.pen(k,job.pen);
					storage=job.storage;
				}
				if(!ready) {
					if(c.upgrades().greenhouse().level()>0) Apiary.display(level,c,farm.apiary());
					continue;
				}
				var next=Apiary.advance(level,c,farm,storage,now);
				if(!next.farm().equals(c.upgrades().livestock()) || next.storage()!=c.upgrades().storage())
					registry.updateUpgradeState(c.uuid(),c.upgrades().withStorage(next.storage()).withLivestock(next.farm()));
			}
		});
	}
	static boolean allowed(ServerPlayer player,CabinRecord c) {
		return AutomationMenu.valid(player,c) && player.level().dimension()==PocketDimension.LEVEL_KEY
			&& CabinAutomation.ready(player.level().getServer(),c);
	}
	static long clock(ServerLevel level) { return level.getServer().overworld().getGameTime(); }
	static void tell(ServerPlayer user,String message) { user.sendSystemMessage(Component.literal(message),true); }
	static void particles(ServerLevel level,Animal a,boolean positive) {
		level.sendParticles(positive?ParticleTypes.HEART:ParticleTypes.ANGRY_VILLAGER,a.getX(),a.getEyeY()+.4,a.getZ(),2,.15,.1,.15,.01);
	}
	/** Detach before player dimension travel so vanilla cannot also drop the same lead. */
	static List<Animal> arrivals(ServerPlayer user,CabinRecord c) {
		if(!c.isHousehold(user.getUUID()) || user.isSpectator()) return List.of();
		var moving=new ArrayList<Animal>();
		for(var a:user.level().getEntitiesOfClass(Animal.class,user.getBoundingBox().inflate(12),a->a.getLeashHolder()==user)) {
			var k=Kind.of(a.getType());
			if(k==null && a.getType()!=EntityTypes.BEE) continue;
			if(a.isVehicle() || a.isPassenger()) continue;
			a.removeLeash();
			moving.add(a);
		}
		return moving;
	}
	static Animal move(Animal a,ServerLevel level,BlockPos pos) {
		if(!a.isAlive() || a.isPassenger() || a.isVehicle() || level.getEntity(a.getUUID())!=null) return null;
		var feet=Vec3.atBottomCenterOf(pos);
		if(!level.noCollision(a,a.getDimensions(a.getPose()).makeBoundingBox(feet))) return null;
		return (Animal)a.teleport(new TeleportTransition(level,feet,Vec3.ZERO,0,0,TeleportTransition.DO_NOTHING));
	}
	static void receive(ServerPlayer user,CabinRecord c,List<Animal> animals) {
		if(animals.isEmpty()) return;
		var farm=c.upgrades().livestock();
		var level=user.level();
		for(var a:animals) {
			if(!a.isAlive()) continue;
			user.getInventory().placeItemBackInInventory(new ItemStack(Items.LEAD));
			var k=Kind.of(a.getType());
			if(k==null) {
				var next=farm.apiary().admit(level,c,a);
				if(next==null) tell(user,"Bee left outside. Check greenhouse hives and capacity.");
				else farm=farm.apiary(next);
				continue;
			}
			var p=farm.pen(k);
			if(p.tier()==0 || p.residents().size()>=p.cap()) {
				tell(user,k.title+" unavailable or full. Animal left outside.");
				continue;
			}
			var origin=LivestockRoom.center(c,k).above();
			level.getChunkAt(origin);
			var resident=move(a,level,origin);
			if(resident==null) { tell(user,"No safe landing in "+k.title+". Animal left outside."); continue; }
			resident.resetLove();
			if(resident instanceof Chicken hen) hen.eggTime=12000;
			if(p.residents().isEmpty()) p=new Pen(p.tier(),p.improvements(),p.modes(),p.target(),p.keep(),clock(level),Map.of());
			farm=farm.pen(k,p.update(resident.getUUID(),Care.fresh(resident.getAge())));
			tell(user,resident.getName().getString()+" moved to "+k.title);
		}
		CabinRegistry.get(level.getServer()).updateUpgradeState(c.uuid(),c.upgrades().withLivestock(farm));
	}
	static boolean release(ServerPlayer user,CabinRecord c,Kind k) {
		if(!allowed(user,c)) return false;
		var level=user.level();
		var farm=c.upgrades().livestock();
		var p=farm.pen(k);
		boolean handled=false;
		for(var id:p.residents().keySet()) {
			if(!(level.getEntity(id) instanceof Animal a) || a.getLeashHolder()!=user) continue;
			handled=true;
			var dest=SafeDestinationResolver.resolveForCabin(user,c).orElse(null);
			if(dest==null || c.exterior().isEmpty() || dest.level().dimension()!=c.exterior().get().dimension()) {
				tell(user,"No safe exterior landing."); break;
			}
			a.removeLeash();
			var released=move(a,dest.level(),dest.feet());
			if(released==null) { a.setLeashedTo(user,true); tell(user,"No safe landing for that animal."); continue; }
			if(released instanceof Chicken hen) hen.eggTime=6000;
			user.getInventory().placeItemBackInInventory(new ItemStack(Items.LEAD));
			p=p.update(id,null);
			tell(user,"Animal returned to the exterior.");
		}
		if(handled) CabinRegistry.get(level.getServer()).updateUpgradeState(c.uuid(),c.upgrades().withLivestock(farm.pen(k,p)));
		return handled;
	}
	static final class Work {
		final ServerLevel level;
		final Kind k;
		Pen pen;
		CabinStorageState storage;
		Work(ServerLevel level,Kind k,Pen p,CabinStorageState storage) {
			this.level=level; this.k=k; this.pen=p; this.storage=storage;
		}
		Animal animal(UUID id) {
			return level.getEntity(id) instanceof Animal a && a.isAlive() && k.type==a.getType()?a:null;
		}
		boolean automatic(Action a) { return pen.enabled(a) && storage.automation().unlocked().contains(a.book()); }
		void animate(long now) {
			for(var entry:pen.residents().entrySet()) {
				var a=animal(entry.getKey());
				if(a==null) continue;
				if(a instanceof Chicken hen && hen.eggTime<100) hen.eggTime=12000;
				var care=entry.getValue();
				if(care.age()<0 && care.fedUntil()<=now) a.setAge(care.age());
				if(a instanceof Sheep sheep && care.product()>=500 && sheep.isSheared()) sheep.setSheared(false);
				if(care.mood()<25 && level.getRandom().nextInt(60)==0) particles(level,a,false);
				if(care.mood()<70 || care.friend().isEmpty()) continue;
				var friend=level.getPlayerByUUID(care.friend().get());
				if(friend==null || friend.distanceToSqr(a)>64 || friend.distanceToSqr(a)<4) continue;
				if(level.getRandom().nextInt(6)==0) a.getNavigation().moveTo(friend,1);
				if(level.getRandom().nextInt(35)==0) particles(level,a,true);
			}
		}
		void advance(long now) { advance(now,false); }
		void advance(long now,boolean kitchen) {
			// Limit catch-up to twelve minutes per pass. Charge each elapsed meal before granting progress.
			for(int n=0;n<12 && pen.cursor()+MINUTE<=now;n++) {
				long time=pen.cursor()+MINUTE;
				var rows=new HashMap<UUID,Care>();
				for(var entry:pen.residents().entrySet()) {
					var a=animal(entry.getKey());
					var care=entry.getValue();
					if(a==null) { rows.put(entry.getKey(),care); continue; }
					if(automatic(Action.FEEDING) && care.fedUntil()<=time) care=feed(care,time);
					care=care.step(time,pen.comfort(),k.collects());
					a.setAge(care.age());
					if(automatic(Action.COLLECTION) && care.product()>=500 && collect(a)) care=care.collect();
					rows.put(entry.getKey(),care);
				}
				pen=new Pen(pen.tier(),pen.improvements(),pen.modes(),pen.target(),pen.keep(),time,rows);
				if(automatic(Action.BREEDING) && pen.residents().size()<pen.target()) breed(time);
				if(kitchen && automatic(Action.SURPLUS) && pen.residents().size()>pen.keep()) slaughter();
			}
		}
		Care feed(Care care,long now) {
			if(care.fedUntil()>now) return care;
			var meal=LivestockFeed.take(storage,k);
			if(meal==null) return care;
			storage=meal.storage();
			return care.feed(meal.quality(),now);
		}
		CabinStorageState collectionOutput(Animal a) {
			if(a.isBaby()) return null;
			var after=storage;
			if(k.milk()) {
				var milk=new ItemStack(Items.MILK_BUCKET);
				after=LiquidStorage.change(storage,LiquidStorage.find(milk),1,true);
				if(after==null && CabinAutomation.available(storage,new ItemStack(Items.BUCKET))>0)
					after=RoomJobs.put(storage.withdraw(new ItemStack(Items.BUCKET),1).state(),milk);
			} else if(a instanceof Sheep sheep) {
				after=KitchenTools.use(storage,Items.SHEARS,1);
				var wool=BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(sheep.getColor().getName()+"_wool"));
				after=RoomJobs.put(after,new ItemStack(wool,2));
			} else if(k.eggs()) after=RoomJobs.put(storage,new ItemStack(Items.EGG));
			else return null;
			return after;
		}
		boolean collect(Animal a) {
			var after=collectionOutput(a);
			if(after==null) return false;
			if(a instanceof Sheep sheep) sheep.setSheared(true);
			storage=after;
			return true;
		}
		boolean breed(long time) {
			if(pen.residents().size()>=pen.cap()) return false;
			var parents=pen.residents().entrySet().stream().filter(e->e.getValue().happy(time))
				.map(e->animal(e.getKey())).filter(a->a!=null && !a.isBaby()).limit(2).toList();
			if(parents.size()<2) return false;
			var first=parents.getFirst();
			var child=first.getBreedOffspring(level,parents.getLast());
			if(child==null || child.getType()!=k.type) return false;
			child.setBaby(true);
			child.snapTo(first.position());
			if(!level.addFreshEntity(child)) return false;
			for(var parent:parents) {
				var id=parent.getUUID();
				pen=pen.update(id,pen.residents().get(id).parent());
				parent.setAge(5*MINUTE);
				particles(level,parent,true);
			}
			pen=pen.update(child.getUUID(),Care.fresh(child.getAge()));
			return true;
		}
		List<Animal> adults() {
			return pen.residents().keySet().stream().map(this::animal).filter(a->a!=null && !a.isBaby()).toList();
		}
		boolean protectedFromSlaughter(Animal a) {
			return a.hasCustomName() || a.isLeashed() || a.isPassenger() || a.isVehicle()
				|| !a.getItemBySlot(EquipmentSlot.SADDLE).isEmpty() || pen.residents().get(a.getUUID()).protectedAnimal();
		}
		CabinStorageState slaughterOutput(Animal a) {
			var carcass=new ItemStack(Butchery.CARCASSES.get(k.id()));
			if(a instanceof Sheep s && !s.isSheared()) carcass.set(Butchery.CARCASS,new Butchery.CarcassState(false,false,Optional.of(s.getColor())));
			return RoomJobs.put(KitchenTools.use(storage,Butchery.CLEAVER,1),carcass);
		}
		// All inventory probes return new states. Never charge for opening the board.
		String status(Action action,long now,boolean kitchen) {
			if(!storage.automation().unlocked().contains(action.book())) return "Install the automation book";
			if(!pen.enabled(action)) return "Disabled";
			if(pen.residents().isEmpty()) return "No animals";
			if(pen.cursor()+MINUTE<=now) return "Catching up on animal care";
			if(action==Action.FEEDING) {
				if(pen.residents().values().stream().noneMatch(c->c.fedUntil()<=now)) return "All animals fed";
				if(LivestockFeed.take(storage,k)==null) return "Needs unreserved feed";
			} else if(action==Action.BREEDING) {
				if(pen.residents().size()>=pen.target()) return "Breeding target reached";
				if(adults().stream().filter(a->pen.residents().get(a.getUUID()).happy(now)).count()<2)
					return "Needs two happy, fed adults";
			} else if(action==Action.COLLECTION) {
				var ready=adults().stream().filter(a->pen.residents().get(a.getUUID()).product()>=500).toList();
				if(ready.isEmpty()) return "Waiting for products";
				if(ready.stream().noneMatch(a->collectionOutput(a)!=null)) {
					if(k.milk() && CabinAutomation.available(storage,new ItemStack(Items.BUCKET))==0)
						return "Needs tank space or a free bucket";
					if(k==Kind.SHEEP && KitchenTools.use(storage,Items.SHEARS,0)==null) return "Needs unreserved shears";
					return "Needs free storage space";
				}
			} else {
				if(!kitchen) return "Needs a kitchen";
				var adults=adults();
				if(adults.size()<=Math.max(2,pen.keep())) return "Adult retention limit reached";
				var candidate=adults.stream().filter(a->!protectedFromSlaughter(a)).findFirst().orElse(null);
				if(candidate==null) return "All adults protected";
				if(KitchenTools.use(storage,Butchery.CLEAVER,0)==null) return "Needs an unreserved cleaver";
				if(slaughterOutput(candidate)==null) return "Needs free storage space";
			}
			return "Ready for next care cycle";
		}
		void slaughter() {
			var adults=adults();
			if(adults.size()<=Math.max(2,pen.keep())) return;
			for(var a:adults) {
				if(protectedFromSlaughter(a)) continue;
				var next=slaughterOutput(a);
				if(next==null) return;
				a.discard();
				pen=pen.update(a.getUUID(),null);
				storage=next;
				break;
			}
		}
	}
}
