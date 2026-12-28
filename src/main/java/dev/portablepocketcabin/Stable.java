package dev.portablepocketcabin;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.*;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.equine.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.util.*;
import static dev.portablepocketcabin.StableState.*;

final class Stable {
	static boolean supported(Animal a){
		var t=a.getType();
		return t==EntityTypes.HORSE || t==EntityTypes.DONKEY || t==EntityTypes.MULE || t==EntityTypes.SKELETON_HORSE
			|| t==EntityTypes.CAMEL || t==EntityTypes.LLAMA || t==EntityTypes.NAUTILUS || t==EntityTypes.STRIDER;
	}
	static int group(Animal a){
		return a.getType()==EntityTypes.NAUTILUS?1:a.getType()==EntityTypes.STRIDER?2:a instanceof Llama?3:0;
	}
	static CabinRecord save(ServerLevel level,CabinRecord c,StableState s,CabinStorageState storage){
		var u=c.upgrades();
		return CabinRegistry.get(level.getServer()).updateUpgradeState(c.uuid(),u.withLivestock(u.livestock().stable(s)).withStorage(storage));
	}
	static BlockPos post(CabinExterior ext){return ExteriorCabin.local(ext,-2,0,1);}
	static boolean atPost(ServerPlayer p,CabinRecord c){
		return c!=null && c.lifecycle()==CabinLifecycle.DEPLOYED && c.isHousehold(p.getUUID()) && p.isAlive() && !p.isSpectator()
			&& c.exterior().filter(e->e.dimension()==p.level().dimension() && p.blockPosition().closerThan(post(e),7)).isPresent()
			&& CabinSimulation.shouldSimulate(c) && !CabinCorridors.hasPending(p.level().getServer(),c.uuid());
	}
	static Animal candidate(ServerPlayer p){
		if(p.getVehicle() instanceof Animal a && supported(a))return a;
		var list=p.level().getEntitiesOfClass(Animal.class,p.getBoundingBox().inflate(9),a->supported(a) && a.getLeashHolder()==p);
		return list.stream().min(Comparator.comparingDouble(p::distanceToSqr)).orElse(null);
	}
	static Animal loaded(ServerLevel pocket,Reservation r){
		if(r==null)return null;
		if(!r.away())return pocket.getEntity(r.id()) instanceof Animal a?a:null;
		for(var level:pocket.getServer().getAllLevels())if(level.getEntity(r.id()) instanceof Animal a)return a;
		return null;
	}
	static boolean warn(ServerPlayer p,String text){Livestock.tell(p,text);return false;}
	static boolean store(ServerPlayer p,CabinRecord c,Animal a){
		var level=p.level();
		if(!atPost(p,c) || a==null || a.level()!=level || !supported(a) || MountCargo.busy(a) || a.isPassenger() || !a.isAlive()
			|| a.distanceToSqr(p)>100 || a.getPassengers().stream().anyMatch(e->e!=p)
			|| a.getLeashHolder()!=null && a.getLeashHolder()!=p || a.getLeashHolder()!=p && p.getVehicle()!=a)
			return warn(p,"Ride or lead a mount to the post without other passengers.");
		if(a instanceof OwnableEntity pet && pet.getOwnerReference()!=null && !pet.getOwnerReference().getUUID().equals(p.getUUID()))
			return warn(p,"Only the mount's owner can stable it.");
		if(a instanceof AbstractHorse h && !h.isTamed() || a instanceof TamableAnimal t && !t.isTame())
			return warn(p,"Tame the mount first.");
		var registry=CabinRegistry.get(level.getServer());
		c=registry.find(c.uuid()).orElseThrow();
		var s=of(c);
		var old=s.find(a.getUUID());
		if(old!=null && !MountCare.owner(a,p))return warn(p,"This mount belongs to another rider.");
		for(var other:registry.cabins())if(!other.uuid().equals(c.uuid()) && of(other).find(a.getUUID())!=null)
			return warn(p,"Release this mount's other reservation first.");
		int slot=old==null?s.available(group(a)):old.slot();
		if(slot<0)return warn(p,"No free stall in "+StableRoom.NAMES[group(a)]+".");
		var pocket=level.getServer().getLevel(PocketDimension.LEVEL_KEY);
		var pos=StableRoom.stall(c,slot);
		if(pocket==null || !pocket.isLoaded(pos) || !safe(pocket,pos,a,true) || pocket.getEntity(a.getUUID())!=null)
			return warn(p,"The stall is blocked or still loading.");
		boolean riding=p.getVehicle()==a, lead=a.getLeashHolder()==p;
		if(riding)p.stopRiding();
		if(lead)a.removeLeash();
		var moved=Livestock.move(a,pocket,pos);
		if(moved==null){
			if(lead)a.setLeashedTo(p,true);
			if(riding)p.startRiding(a,true,true);
			return warn(p,"Could not move mount.");
		}
		if(lead)p.getInventory().placeItemBackInInventory(new ItemStack(Items.LEAD));
		moved.setPersistenceRequired();
		moved.resetLove();
		moved.getNavigation().stop();
		MountCare.registerMount(moved,p);
		var storage=MountCargo.unload(moved,c,level);
		save(level,c,s.replace(slot,new Reservation(slot,moved.getUUID(),moved.getName().getString(),false)),storage);
		Livestock.tell(p,"Stabled "+moved.getName().getString()+" in stall "+(slot+1));
		return true;
	}
	static boolean safe(ServerLevel level,BlockPos pos,Animal a,boolean inside){
		var box=a.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(pos));
		if(!level.isLoaded(pos) || !level.getWorldBorder().isWithinBounds(box) || !level.noCollision(a,box)
			|| !level.getEntities(a,box,e->e instanceof LivingEntity).isEmpty())return false;
		// The berth must fit the whole nautilus in water, just like an exterior landing.
		if(inside && group(a)!=1)return true;
		for(var cell:BlockPos.betweenClosed(net.minecraft.util.Mth.floor(box.minX),pos.getY(),net.minecraft.util.Mth.floor(box.minZ),
			net.minecraft.util.Mth.floor(box.maxX),net.minecraft.util.Mth.floor(box.maxY),net.minecraft.util.Mth.floor(box.maxZ))){
			var block=level.getBlockState(cell);
			if(group(a)==1){if(!block.getFluidState().is(FluidTags.WATER))return false;}
			else if(!block.getFluidState().isEmpty() || block.is(Blocks.FIRE) || block.is(Blocks.SOUL_FIRE) ||
				block.is(Blocks.POWDER_SNOW) || block.is(Blocks.SWEET_BERRY_BUSH) || block.is(Blocks.WITHER_ROSE))return false;
		}
		var ground=level.getBlockState(pos.below());
		return group(a)==1 || group(a)==2 && ground.getFluidState().is(FluidTags.LAVA)
			|| ground.isFaceSturdy(level,pos.below(),net.minecraft.core.Direction.UP) && !ground.is(Blocks.MAGMA_BLOCK)
			&& !ground.is(Blocks.CAMPFIRE) && !ground.is(Blocks.SOUL_CAMPFIRE) && !ground.is(Blocks.CACTUS);
	}
	static boolean retrieve(ServerPlayer p,CabinRecord c,int slot){
		var level=p.level();
		c=CabinRegistry.get(level.getServer()).find(c.uuid()).orElseThrow();
		if(!atPost(p,c))return false;
		var s=of(c);var r=s.at(slot);
		if(r==null || r.away())return warn(p,"This mount is already outside.");
		var a=loaded(level.getServer().getLevel(PocketDimension.LEVEL_KEY),r);
		if(a==null || !MountCare.owner(a,p) || !a.isAlive() || MountCargo.busy(a) || a.isVehicle() || a.isPassenger() || !StableRoom.inside(c,a.blockPosition()))
			return warn(p,"Wait for the stall to load.");
		var e=c.exterior().orElseThrow();
		for(int distance=3;distance<=10;distance++)for(int x=0;x<=16;x++)for(int y:new int[]{0,1,-1,2,-2}){
			var pos=ExteriorCabin.local(e,(x%2==0?1:-1)*((x+1)/2),-distance,y);
			if(!level.isLoaded(pos) || !safe(level,pos,a,false))continue;
			var moved=Livestock.move(a,level,pos);
			if(moved==null)break;
			save(level,c,s.replace(slot,new Reservation(slot,r.id(),r.name(),true)),c.upgrades().storage());
			Livestock.tell(p,r.name()+" is outside. Stall reserved.");
			return true;
		}
		return warn(p,group(a)==1?"Deploy near open water.":"Clear a safe landing in front of the cabin.");
	}
	private static CabinRecord interior(ServerLevel level,BlockPos pos){
		if(level.dimension()!=PocketDimension.LEVEL_KEY)return null;
		var c=CabinRegistry.get(level.getServer()).findByCell(PocketDimension.cellIndexAt(pos).orElse(-1)).orElse(null);
		return c!=null && StableRoom.inside(c,pos)?c:null;
	}
	static void register(){
		StableMenu.register();
		MountCare.register();
		MountCargo.register();
		UseBlockCallback.EVENT.register((user,world,hand,hit)->{
			if(!(user instanceof ServerPlayer p))return InteractionResult.PASS;
			var pos=hit.getBlockPos();
			var c=interior(p.level(),pos);
			if(c!=null){
				if(world.getBlockState(pos).is(ArboretumBlocks.STABLE_DOOR))return InteractionResult.PASS;
				for(int i=0;i<13;i++)if(StableRoom.stall(c,i).offset(4,1,0).equals(pos))
					return StableMenu.open(p,c.uuid(),false,i)?InteractionResult.SUCCESS_SERVER:InteractionResult.FAIL;
				return InteractionResult.FAIL;
			}
			for(var home:CabinRegistry.get(p.level().getServer()).cabins()){
				if(of(home).level()==0 || home.exterior().filter(e->e.dimension()==world.dimension() && post(e).equals(pos)).isEmpty())continue;
				return StableMenu.open(p,home.uuid(),true)?InteractionResult.SUCCESS_SERVER:InteractionResult.FAIL;
			}
			return InteractionResult.PASS;
		});
		UseEntityCallback.EVENT.register((user,world,hand,entity,hit)->{
			if(!(user instanceof ServerPlayer p) || !(entity instanceof Animal a) || !supported(a))return InteractionResult.PASS;
			var c=interior(p.level(),a.blockPosition());
			if(c!=null){
				var r=of(c).find(a.getUUID());
				if(r==null || !c.isHousehold(p.getUUID()) || !MountCare.owner(a,p) || p.isSpectator())return InteractionResult.FAIL;
				if(p.isShiftKeyDown() && a instanceof HasCustomInventoryScreen mount){
					mount.openCustomInventoryScreen(p);
					return InteractionResult.SUCCESS_SERVER;
				}
				return StableMenu.open(p,c.uuid(),false,r.slot())?InteractionResult.SUCCESS_SERVER:InteractionResult.FAIL;
			}
			return MountCargo.interact(p,a,hand);
		});
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity,source,amount)->!(entity instanceof Animal a && supported(a)
			&& a.level() instanceof ServerLevel level && interior(level,a.blockPosition())!=null));
		ServerLivingEntityEvents.AFTER_DEATH.register((entity,source)->{
			if(!(entity instanceof Animal a) || !supported(a) || !(a.level() instanceof ServerLevel level))return;
			MountCargo.drop(level,a);
			for(var c:CabinRegistry.get(level.getServer()).cabins()){
				var s=of(c);var r=s.find(a.getUUID());
				if(r!=null){save(level,c,s.replace(r.slot(),null),c.upgrades().storage());break;}
			}
		});
		ServerTickEvents.END_SERVER_TICK.register(server->{
			var level=server.getLevel(PocketDimension.LEVEL_KEY);
			if(level==null)return;
			MountCare.ride(server);
			if(server.getTickCount()%20!=0)return;
			for(var c:CabinRegistry.get(server).cabins()){
				var s=of(c);
				if(s.level()==0 || !CabinSimulation.shouldSimulate(c) || CabinCorridors.hasPending(server,c.uuid()))continue;
				if(server.getTickCount()%100==0)StableRoom.recover(level,c);
				// Indicate the hitching point without adding a block to the packed exterior.
				c.exterior().ifPresent(e->{
					var outside=server.getLevel(e.dimension());
					var post=post(e);
					if(outside!=null && outside.isLoaded(post)){
						var v=Vec3.atCenterOf(post.relative(e.facing()));
						outside.sendParticles(net.minecraft.core.particles.ParticleTypes.WAX_ON,v.x,v.y,v.z,2,.07,.2,.07,0);
					}
				});
				var storage=c.upgrades().storage();
				for(var r:s.stalls()){
					if(r.away())continue;
					var a=loaded(level,r);
					if(a==null || !a.isAlive())continue;
					var pos=StableRoom.stall(c,r.slot());
					if(Math.abs(a.getX()-pos.getX()-.5)>3 || Math.abs(a.getZ()-pos.getZ()-.5)>2.35 || Math.abs(a.getY()-pos.getY())>3)
						a.snapTo(Vec3.atBottomCenterOf(pos));
					storage=MountCare.rest(level,a,s,storage,CabinAutomation.ready(server,c));
				}
				if(storage!=c.upgrades().storage())save(level,c,s,storage);
			}
		});
	}
}
