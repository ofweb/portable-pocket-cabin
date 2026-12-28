package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.state.BlockState;
import static dev.portablepocketcabin.CabinCorridorSnapshot.FLAGS;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import java.util.*;

public final class StableGameTest {
	@GameTest
	public void expansionAndRepairPreserveExistingStalls(GameTestHelper h){
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),9701,CabinLifecycle.PACKED);
		var mount=new StableState.Reservation(0,UUID.randomUUID(),"Thistle",false);
		var one=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withLivestock(
			LivestockState.EMPTY.stable(new StableState(1,0,false,List.of(mount)))));
		var two=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withLivestock(
			LivestockState.EMPTY.stable(new StableState(2,0,false,List.of(mount)))));
		var base=StableRoom.origin(one,0);
		var door=StableRoom.door(one,0);
		var before=new HashMap<BlockPos,BlockState>();
		for(var pos:BlockPos.betweenClosed(base.below(),base.offset(12,5,12)))
			before.put(pos.immutable(),level.getBlockState(pos));
		for(int y=0;y<3;y++)before.put(door.above(y),level.getBlockState(door.above(y)));
		try {
			for(var pos:before.keySet())level.setBlock(pos,Blocks.AIR.defaultBlockState(),FLAGS);
			StableRoom.build(level,one,0,0);
			h.assertTrue(StableRoom.endWallIntact(level,base,6),"Initial protected end wall");
			var wall=base.offset(10,0,6);
			level.setBlock(wall,Blocks.STONE.defaultBlockState(),FLAGS);
			h.assertTrue(!StableRoom.endWallIntact(level,base,6),"Block changed end wall before payment");
			level.setBlock(wall,Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),FLAGS);
			var storage=base.offset(2,0,2);
			level.setBlock(storage,Blocks.BARREL.defaultBlockState(),FLAGS);
			var barrel=(Container)level.getBlockEntity(storage);
			barrel.setItem(0,new ItemStack(Items.DIAMOND,3));
			StableRoom.build(level,two,0,6);
			h.assertTrue(level.getBlockEntity(storage)==barrel,"Expansion leaves the first stall intact");
			for(var pos:BlockPos.betweenClosed(base.offset(9,0,1),base.offset(11,2,11)))
				h.assertTrue(level.getBlockState(pos).isAir(),"Clear 3x3 aisle at "+pos);
			for(var pos:BlockPos.betweenClosed(base.offset(1,0,7),base.offset(7,2,11)))
				h.assertTrue(level.getBlockState(pos).isAir(),"Clear 5x7 stall at "+pos);
			// Simulate the old wall chunk surviving a save but the far wall being complete.
			level.setBlock(wall,Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState(),FLAGS);
			level.setBlock(door.above(),Blocks.AIR.defaultBlockState(),FLAGS);
			StableRoom.recover(level,two);
			StableRoom.recover(level,two);
			h.assertTrue(level.getBlockState(wall).isAir(),"Recovered aisle stays open");
			h.assertTrue(level.getBlockState(door.above()).is(ArboretumBlocks.STABLE_DOOR),"Upper door repaired");
			h.assertTrue(level.getBlockEntity(storage)==barrel && barrel.getItem(0).getCount()==3,
				"Recovery preserves existing inventory");
			barrel.clearContent();
		} finally {
			before.forEach((pos,state)->level.setBlock(pos,state,FLAGS));
		}
		h.succeed();
	}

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
