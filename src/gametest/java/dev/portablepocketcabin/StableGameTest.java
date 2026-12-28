package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import java.util.*;

public final class StableGameTest {
	@GameTest
	public void reservationsSurvivePackingAndFarmChanges(GameTestHelper h){
		var codec=LivestockState.CODEC;
		var old=codec.encodeStart(NbtOps.INSTANCE,LivestockState.EMPTY).getOrThrow();
		h.assertTrue(codec.parse(NbtOps.INSTANCE,old).getOrThrow().stable().equals(StableState.EMPTY),"Old cabins need no migration");
		var s=new StableState(5,7,true,List.of());
		for(int i=0;i<13;i++){
			h.assertTrue(s.available(StableState.wing(i))==i,"Correct stall "+i);
			s=s.replace(i,new StableState.Reservation(i,UUID.randomUUID(),"Mount "+i,i%2==0));
		}
		for(int w=0;w<4;w++)h.assertTrue(s.available(w)==-1,"Away stalls reserved");
		var farm=LivestockState.EMPTY.stable(s).silo(20).apiary(Apiary.EMPTY).aquaculture(AquacultureState.built(42));
		var tag=codec.encodeStart(NbtOps.INSTANCE,farm).getOrThrow();
		h.assertTrue(codec.parse(NbtOps.INSTANCE,tag).getOrThrow().stable().equals(s),"Stalls survive farm updates");
		h.assertTrue(s.replace(3,null).available(0)==3,"Only released stall available");
		h.succeed();
	}

	@GameTest
	public void trainingAndFeedNeverStackOrRewriteGenetics(GameTestHelper h){
		var player=h.makeMockServerPlayerInLevel();
		for(var type:List.of(EntityTypes.HORSE,EntityTypes.DONKEY,EntityTypes.MULE,EntityTypes.SKELETON_HORSE,
			EntityTypes.CAMEL,EntityTypes.STRIDER,EntityTypes.LLAMA,EntityTypes.NAUTILUS)){
			var a=(Animal)type.create(h.getLevel(),EntitySpawnReason.COMMAND);
			h.assertTrue(Stable.supported(a),"Supported "+type);
			MountCare.registerMount(a,player);
			var speed=a.getAttributeValue(Attributes.MOVEMENT_SPEED);
			var base=a.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
			var d=MountCare.data(a).copy();d.putInt("distance",20000);a.setAttached(MountCare.DATA,d);
			MountCare.apply(a,player);
			var trained=a.getAttributeValue(Attributes.MOVEMENT_SPEED);
			h.assertTrue(trained>speed,"Training works "+type);
			MountCare.feed(a,MountCare.skeleton(a)?6:1);
			h.assertTrue(MountCare.points(a,"time")== (type==EntityTypes.MULE?3600:1800),"Duration "+type);
			MountCare.apply(a,player);
			var racing=a.getAttributeValue(Attributes.MOVEMENT_SPEED);
			MountCare.apply(a,player);
			h.assertTrue(racing>trained && racing==a.getAttributeValue(Attributes.MOVEMENT_SPEED),"Single bonus "+type);
			MountCare.apply(a,null);
			h.assertTrue(a.getAttributeValue(Attributes.MOVEMENT_SPEED)==trained && base==a.getAttributeBaseValue(Attributes.MOVEMENT_SPEED),"Genetics intact");
		}
		h.succeed();
	}
}
