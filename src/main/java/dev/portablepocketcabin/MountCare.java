package dev.portablepocketcabin;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.*;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.phys.Vec3;
import java.util.*;

import static net.minecraft.world.entity.ai.attributes.Attributes.*;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.*;

/** Training lives on the physical mount. Transient modifiers leave inherited base values intact. */
public final class MountCare {
	static final String[] MEALS={"Trail mix","Racing mash","Jumper blend","Expedition feed","Recovery mash","Breeder blend","Spectral feed"};
	static final String[] EFFECTS={"+10% speed","+20% speed","+20% jump height","+4 hearts","Regeneration","Improved foal potential","Night gallop • +15% speed"};
	static final List<Item> FOOD=Arrays.stream(MEALS).map(name->Butchery.item(name.toLowerCase(Locale.ROOT).replace(' ','_'),new Item.Properties())).toList();
	static final AttachmentType<CompoundTag> DATA=AttachmentRegistry.createPersistent(PortablePocketCabin.id("mount_care"),CompoundTag.CODEC);
	private static final AttachmentType<Integer> SKILL=AttachmentRegistry.<Integer>builder()
		.syncWith(ByteBufCodecs.VAR_INT,AttachmentSyncPredicate.all()).buildAndRegister(PortablePocketCabin.id("mount_skill"));
	private static final Map<UUID,Animal> active=new HashMap<>();
	static void register(){
		net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(s->active.clear());
	}
	public static void jump(AbstractHorse a){
		if(a.level().isClientSide() || !registered(a) || !a.onGround() || !a.isVehicle())return;
		var d=data(a).copy();long now=a.level().getGameTime();
		if(now-d.getLongOr("lastJump",-20)<20)return;
		d.putInt("jumps",Math.min(150,points(a,"jumps")+1));
		d.putLong("lastJump",now);a.setAttached(DATA,d);
	}
	public static boolean registered(Animal a){return a.getAttached(DATA)!=null;}
	public static int skill(Entity a){return a.getAttachedOrElse(SKILL,0);}
	static CompoundTag data(Animal a){return a.getAttachedOrElse(DATA,new CompoundTag());}
	static int points(Animal a,String field){return data(a).getIntOr(field,0);}
	static boolean flag(Animal a,String field){return data(a).getBooleanOr(field,false);}
	static boolean owner(Animal a,ServerPlayer p){return data(a).getStringOr("keeper","").equals(p.getStringUUID());}
	static void registerMount(Animal a,ServerPlayer p){
		var d=data(a).copy();
		if(!owner(a,p)){d.putString("keeper",p.getStringUUID());d.putInt("trust",0);}
		d.putBoolean("trained",true);
		a.setAttached(DATA,d);
		apply(a,null);
	}
	static int bond(Animal a){return 1+Math.min(4,points(a,"trust")/100);}
	static int mood(Animal a){return Math.min(100,30+(points(a,"rest")>0?40:0)+bond(a)*5+(points(a,"brush")>0?20:0));}
	static int meal(Animal a){return points(a,"time")>0?points(a,"meal"):-1;}
	static boolean skeleton(Animal a){return a.getType()==EntityTypes.SKELETON_HORSE;}
	static void trust(CompoundTag d,int n){d.putInt("trust",Math.min(400,d.getIntOr("trust",0)+n));}
	static boolean groom(Animal a){
		if(points(a,"brush")>0)return false;
		var d=data(a).copy();d.putInt("brush",300);trust(d,12);a.setAttached(DATA,d);return true;
	}
	static void feed(Animal a,int meal){
		var d=data(a).copy();
		if(meal>=0){
			d.putInt("meal",meal);
			d.putInt("time",(a instanceof Mule?3600:1800)*(bond(a)>=2?5:4)/4);
		}
		d.putInt("rest",1200);trust(d,8);
		a.setAttached(DATA,d);
		a.heal(4);
		apply(a,null);
	}
	static CabinStorageState rest(ServerLevel level,Animal a,StableState s,CabinStorageState storage,boolean ready){
		if(points(a,"rest")==0 && ready && s.care() && s.level()==5 && !skeleton(a)){
			var food=new ItemStack(a instanceof AbstractNautilus?Items.PUFFERFISH:a instanceof Strider?Items.WARPED_FUNGUS:Items.WHEAT);
			if(CabinAutomation.available(storage,food)>0){storage=storage.withdraw(food,1).state();feed(a,-1);}
		}
		var d=data(a).copy();
		if(skeleton(a))d.putInt("rest",1200);
		if(a instanceof Strider strider)strider.setSuffocating(false);
		for(String key:List.of("brush","rest"))if(d.getIntOr(key,0)>0)d.putInt(key,d.getIntOr(key,0)-1);
		if(level.getGameTime()% (s.level()>=3?100:200)==0 && a.getHealth()<a.getMaxHealth())a.heal(1);
		if(level.getGameTime()%1200==0 && mood(a)>=70)d.putInt("care",Math.min(100,d.getIntOr("care",0)+1));
		a.setAttached(DATA,d);
		apply(a,null);
		return storage;
	}
	static boolean breed(ServerPlayer p,CabinRecord c,int first,int second){
		var s=StableState.of(c);
		var level=p.level();
		var x=s.at(first);var y=s.at(second);
		if(s.level()<2 || first==second || x==null || y==null || x.away() || y.away() || !Livestock.allowed(p,c))return false;
		var a=Stable.loaded(level,x);var b=Stable.loaded(level,y);
		if(a==null || b==null || !owner(a,p) || !owner(b,p) || mood(a)<70 || mood(b)<70 ||
			a.getAge()!=0 || b.getAge()!=0 || skeleton(a) || skeleton(b) || a instanceof Mule || b instanceof Mule)return false;
		int slot=s.available(Stable.group(a));
		if(slot<0)return Stable.warn(p,"Reserve a free stall for the baby first.");
		var cost=AlchemicalGarden.pay(c.upgrades().storage(),List.of(new AlchemicalGarden.Cost(Items.GOLDEN_CARROT,2)));
		if(cost==null)return false;
		a.setInLoveTime(20);b.setInLoveTime(20);
		boolean compatible=a.canMate(b);
		a.resetLove();b.resetLove();
		if(!compatible || !(a.getBreedOffspring(level,b) instanceof Animal child))return false;
		child.setBaby(true);
		var pos=StableRoom.stall(c,slot);
		if(!Stable.safe(level,pos,child,true))return false;
		child.snapTo(pos,0,0);
		child.setPersistenceRequired();
		if(child instanceof AbstractHorse h){h.setOwner(p);h.setTamed(true);}
		if(child instanceof TamableAnimal t)t.tame(p);
		registerMount(child,p);
		if(meal(a)==5 || meal(b)==5){
			var d=data(child).copy();d.putInt("distance",1000);child.setAttached(DATA,d);
		}
		if(!level.addFreshEntity(child))return false;
		a.finalizeSpawnChildFromBreeding(level,b,child);
		for(var parent:List.of(a,b))if(meal(parent)==5){
			var d=data(parent).copy();d.putInt("time",0);parent.setAttached(DATA,d);
		}
		var r=new StableState.Reservation(slot,child.getUUID(),child.getName().getString(),false);
		Stable.save(level,c,s.replace(slot,r),cost);
		return true;
	}
	private static void modifier(Animal a,Holder<Attribute> attr,String name,double value,AttributeModifier.Operation op){
		var instance=a.getAttribute(attr);if(instance==null)return;
		var id=PortablePocketCabin.id("stable_"+name);
		var old=instance.getModifier(id);
		if(value==0){if(old!=null)instance.removeModifier(id);}
		else if(old==null || old.amount()!=value)instance.addOrUpdateTransientModifier(new AttributeModifier(id,value,op));
	}
	static void apply(Animal a,ServerPlayer rider){
		int meal=meal(a),bond=bond(a);
		boolean loyal=bond>=4, max=bond==5,horse=a instanceof Horse;
		double train=Math.min(1,points(a,"distance")/20000.0);
		double speed=train*(horse?.25:.2)+(max?.03:0);
		var saddle=a.getItemBySlot(EquipmentSlot.SADDLE);
		boolean trail=saddle.is(MountCargo.TRAIL);
		if(saddle.is(MountCargo.RACING))speed+=.08;
		if(rider!=null){
			var floor=a.level().getBlockState(a.blockPosition().below());
			speed+=switch(meal){case 0->.1;case 1->.2;case 6->.15;default->0;};
			if(horse && points(a,"gallop")>15)speed+=.3;
			if(a instanceof Camel && floor.is(BlockTags.SAND))speed+=.25;
			if(a instanceof Strider && a.isInLava())speed+=.3;
			if(a instanceof Donkey || a instanceof Mule && max || a instanceof Strider && max)
				if(floor.is(Blocks.SOUL_SAND) || floor.is(Blocks.MUD) || floor.is(BlockTags.SNOW))speed+=.35;
		}
		modifier(a,MOVEMENT_SPEED,"speed",speed,ADD_MULTIPLIED_BASE);
		modifier(a,JUMP_STRENGTH,"jump",Math.min(1,points(a,"jumps")/150.0)*(horse?.25:.18)+(meal==2 && rider!=null?.095:0),ADD_MULTIPLIED_BASE);
		modifier(a,MAX_HEALTH,"health",points(a,"care")*.0025,ADD_MULTIPLIED_BASE);
		modifier(a,MAX_HEALTH,"meal",meal==3?8:0,ADD_VALUE);
		modifier(a,FALL_DAMAGE_MULTIPLIER,"landing",-(loyal?.25:0)-(horse || a instanceof Mule && max?train*.3:0)-(trail?.15:0),ADD_MULTIPLIED_BASE);
		double height=a instanceof Llama || a instanceof Mule && train>=.5?2.05:horse && max?1.55:a instanceof Donkey?1.25:0;
		modifier(a,STEP_HEIGHT,"step",rider==null?0:Math.max(0,height-a.getAttributeBaseValue(STEP_HEIGHT)),ADD_VALUE);
		if(a.getHealth()>a.getMaxHealth())a.setHealth(a.getMaxHealth());
		int skill=a instanceof Llama?bond>=3?1:0:(int)(train*10);
		if(skill(a)!=skill)a.setAttached(SKILL,skill);
	}
	static void ride(MinecraftServer server){
		int tick=server.getTickCount();
		if(tick%20!=0)return;
		var seen=new HashSet<UUID>();
		for(var p:server.getPlayerList().getPlayers()){
			if(!(p.getVehicle() instanceof Animal a) || !Stable.supported(a) || a.getFirstPassenger()!=p || !flag(a,"trained"))continue;
			seen.add(a.getUUID());
			var old=active.put(a.getUUID(),a);
			var d=data(a).copy();
			double walked=old==a?a.position().distanceTo(new Vec3(d.getDoubleOr("x",0),d.getDoubleOr("y",0),d.getDoubleOr("z",0))):0;
			d.putDouble("x",a.getX());d.putDouble("y",a.getY());d.putDouble("z",a.getZ());

			if(walked>=1 && walked<=40){
				int prev=points(a,"distance");
				d.putInt("distance",Math.min(20000,prev+(int)walked));
				if(owner(a,p)){
					int travel=points(a,"travel")+(int)walked;
					trust(d,travel/60);d.putInt("travel",travel%60);
				}
				var biome=p.level().getBiome(a.blockPosition()).unwrapKey().map(k->k.identifier().toString()).orElse("");
				if(!biome.isEmpty() && !d.contains(biome) && points(a,"biomes")<20){
					d.putBoolean(biome,true);d.putInt("biomes",points(a,"biomes")+1);
				}
			}
			int burst=points(a,"gallop");
			d.putInt("gallop",burst>0?burst-1:p.getLastClientInput().sprint()?20+points(a,"biomes")/4:0);
			if(points(a,"time")>0)d.putInt("time",points(a,"time")-1);
			a.setAttached(DATA,d);
			apply(a,p);
			if(a instanceof Donkey && flag(a,"pickup"))MountCargo.collect(p,a);
			if(a instanceof Llama llama)defend(p,llama);
			if(a instanceof AbstractNautilus && tick%200==0)sonar(p,a);
			if(meal(a)==4 && a.getHealth()<a.getMaxHealth())a.heal(1);
			for(var passenger:a.getPassengers())if(passenger instanceof ServerPlayer user){
				if(skeleton(a) || a instanceof AbstractNautilus)effect(user,MobEffects.NIGHT_VISION,300);
				if(skeleton(a) && bond(a)==5)effect(user,MobEffects.WATER_BREATHING,60);
				if(a instanceof Strider && bond(a)==5)effect(user,MobEffects.FIRE_RESISTANCE,120);
				if(a instanceof Camel && bond(a)==5){
					if(meal(a)==3)effect(user,MobEffects.RESISTANCE,45);
					if(meal(a)==4 && tick%100==0)user.heal(1);
				}
			}
		}
		active.entrySet().removeIf(entry->{
			if(seen.contains(entry.getKey()))return false;
			var a=entry.getValue();
			if(a.isAlive())apply(a,null);
			return true;
		});
	}
	private static void effect(ServerPlayer p,Holder<MobEffect> effect,int time){
		p.addEffect(new MobEffectInstance(effect,time,0,true,false,false));
	}
	private static void defend(ServerPlayer p,Llama leader){
		if(!owner(leader,p))return;
		var team=new ArrayList<Llama>();team.add(leader);
		Llama ahead=leader;
		for(var other:p.level().getEntitiesOfClass(Llama.class,leader.getBoundingBox().inflate(18))){
			if(other==leader || !owner(other,p) || other.isVehicle() || other.getLeashHolder()!=null)continue;
			if(flag(other,"caravan")){
				if(other.distanceToSqr(ahead)>12)other.getNavigation().moveTo(ahead,1.3);
				ahead=other;
			}
			if(bond(leader)==5 && (other.inCaravan() || flag(other,"caravan")))team.add(other);
		}
		if(p.level().getServer().getTickCount()%60!=0)return;
		for(var enemy:p.level().getEntitiesOfClass(Monster.class,leader.getBoundingBox().inflate(12))){
			if(enemy.getTarget()!=p && !team.contains(enemy.getTarget()))continue;
			for(var guard:team)if(guard.hasLineOfSight(enemy))guard.performRangedAttack(enemy,1);
			break;
		}
	}
	// Inspect only already loaded starts. No structure location calls that might generate distant chunks.
	private static void sonar(ServerPlayer p,Animal a){
		var level=p.level();var center=a.chunkPosition();
		var registry=level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
		Vec3 best=null;
		for(int x=-4;x<=4;x++)for(int z=-4;z<=4;z++){
			var chunk=level.getChunkSource().getChunkNow(center.x()+x,center.z()+z);
			if(chunk==null)continue;
			for(var start:chunk.getAllStarts().values()){
				if(!start.isValid())continue;
				var key=registry.getResourceKey(start.getStructure()).orElse(null);
				if(key!=BuiltinStructures.BURIED_TREASURE && (bond(a)<5 || key!=BuiltinStructures.SHIPWRECK &&
					key!=BuiltinStructures.OCEAN_RUIN_COLD && key!=BuiltinStructures.OCEAN_RUIN_WARM))continue;
				var v=Vec3.atCenterOf(start.getBoundingBox().getCenter()).subtract(p.getEyePosition());
				if(best==null || v.lengthSqr()<best.lengthSqr())best=v;
			}
		}
		if(best!=null)for(int i=1;i<=8;i++){
			var v=p.getEyePosition().add(best.normalize().scale(.45*i));
			level.sendParticles(ParticleTypes.END_ROD,v.x,v.y,v.z,1,0,0,0,0);
		}
	}
}
