package dev.portablepocketcabin;

import net.minecraft.core.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.*;
import static dev.portablepocketcabin.CabinCorridorSnapshot.FLAGS;
import static net.minecraft.world.level.block.Blocks.*;
import static dev.portablepocketcabin.StableState.*;

final class StableRoom {
	static final String[] NAMES={"Stable","Aquatic berth","Heated stalls","Caravan paddock"};
	static BlockPos origin(CabinRecord c,int wing){
		return PocketDimension.cellCenter(c.cellIndex()).offset(160+16*wing,1,32);
	}
	static BlockPos stall(CabinRecord c,int slot){
		int w=wing(slot);
		return origin(c,w).offset(4,0,3+6*(slot-first(w)));
	}
	static BlockPos door(CabinRecord c,int w){
		return w==0?PocketDimension.cellCenter(c.cellIndex()).offset(-c.progression().generalSize()/2-15,1,-2)
			:origin(c,0).offset(12,0,w+1);
	}
	static BlockPos exit(CabinRecord c,int w){return origin(c,w).offset(10,0,0);}
	static boolean inside(CabinRecord c,BlockPos pos){
		var s=of(c);
		if(s.level()==0)return false;
		var d=pos.subtract(origin(c,0));
		int w=d.getX()>>4;
		return w>=0 && w<4 && d.getX()%16<=12 && d.getY()>=-1 && d.getY()<=5 &&
			d.getZ()>=0 && s.capacity(w)>0 && d.getZ()<=6*s.capacity(w);
	}
	static void chunks(CabinRecord c,Set<ChunkPos> chunks){
		for(int w=0;w<4;w++)for(int z=0;z<=of(c).capacity(w)*6 && of(c).capacity(w)>0;z++)
			for(int x:new int[]{0,12})chunks.add(ChunkPos.containing(origin(c,w).offset(x,0,z)));
	}
	static boolean buy(ServerPlayer player,CabinRecord c,int w){
		if(!Livestock.allowed(player,c) || !player.getUUID().equals(c.owner()) || w<0 || w>3)return false;
		var s=of(c);
		var st=c.upgrades().storage();
		if(!st.automation().unlocked().contains("STABLE") || c.progression().generalSize()<5 ||
			(w==0?s.level()>=5:s.level()==0 || s.capacity(w)>0))return false;
		var next=new StableState(s.level()+(w==0?1:0),w==0?s.wings():s.wings()|1<<(w-1),s.care(),s.stalls());
		var paid=AlchemicalGarden.pay(st,List.of(new AlchemicalGarden.Cost(Items.OAK_PLANKS,32),
			new AlchemicalGarden.Cost(Items.IRON_INGOT,8),new AlchemicalGarden.Cost(
			switch(w){case 1->Items.PRISMARINE;case 2->Items.MAGMA_BLOCK;default->Items.HAY_BLOCK;},8)));
		if(paid==null)return false;
		if(w==2){
			paid=LiquidStorage.change(paid,LiquidStorage.find(new net.minecraft.world.item.ItemStack(Items.LAVA_BUCKET)),-1,true);
			if(paid==null)return false;
		}
		var level=player.level();
		int previousDepth=6*s.capacity(w);
		if(previousDepth>0 && !endWallIntact(level,origin(c,w),previousDepth))
			return Stable.warn(player,"Restore the stable end wall before expanding.");
		var start=origin(c,w).offset(0,-1,previousDepth>0?previousDepth+1:0);
		var end=origin(c,w).offset(12,5,6*next.capacity(w));
		if(!level.getWorldBorder().isWithinBounds(start) || !level.getWorldBorder().isWithinBounds(end))return false;
		for(var pos:BlockPos.betweenClosed(start,end))if(!level.getBlockState(pos).isAir())return false;
		if(s.level()==0 && c.progression().corridors().contains(CabinCorridor.WEST)){
			var shell=CabinCorridorLayout.blocks(c.cellIndex(),c.progression().generalSize(),c.palette(),CabinCorridor.WEST);
			for(int y=0;y<3;y++){
				var pos=door(c,0).above(y);
				if(!level.getBlockState(pos).equals(shell.get(pos)))return false;
			}
		}
		if(!CabinCorridors.installForRoom(level,c.uuid(),c.owner(),CabinCorridor.WEST).success())return false;
		var registry=CabinRegistry.get(level.getServer());
		var live=registry.find(c.uuid()).orElseThrow();
		var built=Stable.save(level,live,next,paid);
		CabinRegistry.flush(level.getServer());
		build(level,built,w,previousDepth);
		CabinSimulation.sync(level.getServer());
		Livestock.tell(player,NAMES[w]+" built. Use the west wing door under the lantern.");
		return true;
	}
	// Only the inner face of the old back wall becomes a stall partition and open aisle.
	static boolean endWallIntact(ServerLevel level,BlockPos origin,int depth){
		for(int x=1;x<=11;x++)for(int y=0;y<=4;y++)
			if(!level.getBlockState(origin.offset(x,y,depth)).is(STRIPPED_SPRUCE_LOG))return false;
		return true;
	}
	private static void portal(ServerLevel level,BlockPos p,Direction facing){
		var lower=ArboretumBlocks.STABLE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,facing);
		level.setBlock(p,lower,FLAGS);
		level.setBlock(p.above(),lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),FLAGS);
		level.setBlock(p.above(2),SHROOMLIGHT.defaultBlockState(),FLAGS);
	}
	static void recover(ServerLevel level,CabinRecord c){
		for(int w=0;w<4;w++){
			int size=of(c).capacity(w);
			if(size==0 || !level.isLoaded(door(c,w)) || !level.isLoaded(exit(c,w)))continue;
			// A crash can save the new end of the wing before the chunk with the old wall.
			var base=origin(c,w);
			int depth=size*6;
			int from=0;
			while(from<depth && level.getBlockState(base.offset(12,5,from+6)).is(STRIPPED_SPRUCE_LOG)){
				from+=6;
				if(from<depth && level.getBlockState(base.offset(10,0,from)).is(STRIPPED_SPRUCE_LOG))break;
			}
			if(from<depth)build(level,c,w,from);
			if(!completePortal(level,door(c,w)) || !completePortal(level,exit(c,w))){
				int wing=w;
				CabinCorridors.applyWorldEffect(()->{
					portal(level,exit(c,wing),Direction.SOUTH);
					portal(level,door(c,wing),wing==0?Direction.SOUTH:Direction.WEST);
				});
			}
		}
	}
	private static boolean completePortal(ServerLevel level,BlockPos pos){
		return level.getBlockState(pos).is(ArboretumBlocks.STABLE_DOOR)
			&& level.getBlockState(pos.above()).is(ArboretumBlocks.STABLE_DOOR)
			&& level.getBlockState(pos.above(2)).is(SHROOMLIGHT);
	}
	static void build(ServerLevel level,CabinRecord c,int w,int from){
		CabinCorridors.applyWorldEffect(()->{
			int depth=of(c).capacity(w)*6;
			var base=origin(c,w);
			for(int z=from;z<=depth;z++)for(int x=0;x<=12;x++)for(int y=-1;y<=5;y++){
				var pos=base.offset(x,y,z);
				var existing=level.getBlockState(pos);
				boolean oldWall=z>0 && z<depth && z%6==0 && x>0 && x<12 && y>=0 && y<=4
					&& existing.is(STRIPPED_SPRUCE_LOG);
				if(!existing.isAir() && !oldWall)continue;
				int r=z%6;
				Block b;
				if(y==-1)b=x>=9?SPRUCE_PLANKS:w==1?PRISMARINE:w==2?WARPED_NYLIUM:
					x<=7 && (x+r)%3==0?HAY_BLOCK:DIRT_PATH;
				else if(y==5)b=r==0?STRIPPED_SPRUCE_LOG:DARK_OAK_PLANKS;
				else if(x==0 || x==12 || z==0 || z==depth)b=r==0 || x==0 && r==3?STRIPPED_SPRUCE_LOG:OAK_PLANKS;
				else if(y==4 && r==0)b=STRIPPED_DARK_OAK_LOG;
				else if(y==4 && r==3 && x==4)b=SHROOMLIGHT;
				else if(y==4 && r==3 && x==10)b=IRON_CHAIN;
				else if(y==3 && r==3 && x==10)b=LANTERN;
				else if(x==8 && r==0)b=STRIPPED_DARK_OAK_LOG;
				else if(x>=9)b=AIR;
				else if(r==0 || x==8)b=y>2?AIR:w==1?GLASS:y==0?SPRUCE_PLANKS:y==1?SPRUCE_FENCE:AIR;
				else if(w==1)b=y<3?WATER:AIR;
				else if(w!=0 && x==1 && r==1 && y==0)b=w==2?SHROOMLIGHT:HAY_BLOCK;
				else if(w!=0 && x==1 && r==5 && y==0)b=CAULDRON;
				else b=AIR;
				if(x==8 && r==3 && y==1)b=SMITHING_TABLE;
				var state=b.defaultBlockState();
				if(b==SPRUCE_FENCE)state=x==8?state.setValue(FenceBlock.NORTH,true).setValue(FenceBlock.SOUTH,true)
					:state.setValue(FenceBlock.EAST,true).setValue(FenceBlock.WEST,true);
				if(b==LANTERN && y==3)state=state.setValue(LanternBlock.HANGING,true);
				if(!existing.equals(state))level.setBlock(pos,state,FLAGS);
			}
			if(from==0){
				portal(level,exit(c,w),Direction.SOUTH);
				portal(level,door(c,w),w==0?Direction.SOUTH:Direction.WEST);
			}
		});
	}
	static InteractionResult use(ServerPlayer user,BlockPos pos){
		var level=user.level();
		if(level.dimension()!=PocketDimension.LEVEL_KEY || user.isPassenger() || !user.blockPosition().closerThan(pos,8))return InteractionResult.FAIL;
		var c=CabinRegistry.get(level.getServer()).findByCell(PocketDimension.cellIndexAt(pos).orElse(-1)).orElse(null);
		if(c==null || !CabinSimulation.shouldSimulate(c) || CabinCorridors.hasPending(level.getServer(),c.uuid()))return InteractionResult.FAIL;
		for(int w=0;w<4;w++){
			if(of(c).capacity(w)==0)continue;
			boolean enter=pos.equals(door(c,w));
			if(!enter && !pos.equals(exit(c,w)))continue;
			var p=enter?exit(c,w).south(2):w==0?door(c,0).south():door(c,w).west(2);
			if(SafeDestinationResolver.resolveExact(level,p,user).filter(d->d.feet().equals(p) && d.teleport(user,0)).isPresent())
				return InteractionResult.SUCCESS_SERVER;
		}
		return InteractionResult.FAIL;
	}
}
