package dev.portablepocketcabin;

import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

/** A portal occupies one protected wall panel in the existing west wing.
 * Each reserved pen fits inside a single chunk in the cabin's own cell.
 * Only corridor doors move with main-room expansion. */
final class LivestockRoom {
	static BlockPos center(CabinRecord c,Kind k) {
		return PocketDimension.cellCenter(c.cellIndex()).offset(72+16*(k.ordinal()%4),0,72+16*(k.ordinal()/4));
	}
	static Direction inward(Kind k) { return k==Kind.GOAT?Direction.SOUTH:k.ordinal()%2==0?Direction.EAST:Direction.WEST; }
	static BlockPos door(CabinRecord c,Kind k) {
		return PocketDimension.cellCenter(c.cellIndex()).offset(-c.progression().generalSize()/2-36,1,
			k==Kind.GOAT?-29:-6-8*(k.ordinal()/2)).relative(inward(k).getOpposite(),2);
	}
	static BlockPos exit(CabinRecord c,Kind k,Pen p) { return center(c,k).south(p.radius()+1).above(); }
	static void chunks(CabinRecord c,Set<ChunkPos> chunks) {
		for(var k:Kind.values()) if(c.upgrades().livestock().pen(k).tier()>0) {
			var pos=center(c,k);
			chunks.add(new ChunkPos(pos.getX()>>4,pos.getZ()>>4));
		}
	}
	static Kind inside(CabinRecord c,BlockPos pos) {
		if(c.upgrades().livestock().pens().isEmpty()) return null;
		for(var k:Kind.values()) {
			int tier=c.upgrades().livestock().pen(k).tier();
			if(tier==0) continue;
			var delta=pos.subtract(center(c,k));
			if(Math.abs(delta.getX())<=tier+2 && Math.abs(delta.getZ())<=tier+2 && delta.getY()>=0 && delta.getY()<=tier+4) return k;
		}
		return null;
	}
	static boolean protectedBlock(CabinRecord c,BlockPos pos) {
		return inside(c,pos)!=null || Apiary.fixture(c,pos);
	}
	private static void portal(ServerLevel level,BlockPos pos,Direction inward) {
		var lower=ArboretumBlocks.PEN_DOOR.defaultBlockState().setValue(DoorBlock.FACING,inward.getOpposite());
		level.setBlock(pos,lower,CabinCorridorSnapshot.FLAGS);
		level.setBlock(pos.above(),lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),CabinCorridorSnapshot.FLAGS);
	}
	static void build(ServerLevel level,CabinRecord c,Kind k,Pen pen) {
		var origin=center(c,k);
		int r=pen.radius()+1,h=pen.tier()+4;
		// Improvements can fill former walking space. Keep the herd clear of construction.
		for(var id:pen.residents().keySet()) {
			var animal=level.getEntity(id);
			if(animal!=null && inside(c,animal.blockPosition())==k)
				animal.teleportTo(origin.getX()+.5,origin.getY()+1,origin.getZ()+.5);
		}
		for(var player:level.players()) if(inside(c,player.blockPosition())==k)
			player.teleportTo(level,origin.getX()+.5,origin.getY()+1,origin.getZ()+r-.5,Set.of(),180,0,false);
		CabinCorridors.applyWorldEffect(()->{
			for(int x=-r;x<=r;x++) for(int z=-r;z<=r;z++) for(int y=0;y<=h;y++) {
				var b=block(c,k,pen,x,y,z,r,h);
				var state=b.defaultBlockState();
				if(b instanceof LeavesBlock) state=state.setValue(LeavesBlock.PERSISTENT,true);
				if(b instanceof LanternBlock) state=state.setValue(LanternBlock.HANGING,true);
				level.setBlock(origin.offset(x,y,z),state,CabinCorridorSnapshot.FLAGS);
			}
			portal(level,exit(c,k,pen),Direction.NORTH);
			portal(level,door(c,k),inward(k));
			level.setBlock(door(c,k).above(2),sign(k).defaultBlockState(),CabinCorridorSnapshot.FLAGS);
		});
	}
	static Block sign(Kind k) {
		return switch(k) {
			case COW -> Blocks.HAY_BLOCK; case GOAT -> Blocks.CALCITE; case SHEEP -> Blocks.WOOL.white();
			case DUCK -> Blocks.DYED_TERRACOTTA.cyan(); case CHICKEN -> Blocks.BAMBOO_MOSAIC;
			case RABBIT -> Blocks.MOSS_BLOCK; case PIG -> Blocks.DYED_TERRACOTTA.pink();
		};
	}
	private static Block block(CabinRecord c,Kind k,Pen p,int x,int y,int z,int r,int h) {
		int ax=Math.abs(x),az=Math.abs(z);
		boolean edge=ax==r || az==r;
		if(y==h) return ax==r-2 && az==r-2 || x==0 && z==0 ? Blocks.SHROOMLIGHT
			: x%4==0 || z%4==0 ? Blocks.STRIPPED_SPRUCE_LOG : c.palette().roof().planksBlock();
		if(edge) {
			if(z==r && x==1 && y==1) return Blocks.HAY_BLOCK;
			if(ax==r && az==r || y==0 || y==h-1 || z==r && ax==1
				|| (ax+az-r)%4==2) return Blocks.SPRUCE_LOG;
			if(y==3 && (ax+az-r)%4==0) return Blocks.SHROOMLIGHT;
			if(y==2 && (ax+az-r)%4==0) return Blocks.STRIPPED_SPRUCE_LOG;
			if(y==1) return k==Kind.GOAT?Blocks.MOSSY_COBBLESTONE:Blocks.STONE_BRICKS;
			return c.palette().walls().planksBlock();
		}
		if(y==h-1 && (ax==r-1 || az==r-1)) {
			if(k==Kind.GOAT) return Blocks.MOSSY_COBBLESTONE;
			if(k==Kind.CHICKEN || k==Kind.PIG) return Blocks.SPRUCE_LOG;
			return (x+z)%3==0?Blocks.FLOWERING_AZALEA_LEAVES:Blocks.AZALEA_LEAVES;
		}
		if(y==h-2 && ax==r-1 && az==r-1) return Blocks.LANTERN;
		boolean left=x<=-r+2 && z<=-r+2, right=x>=r-2 && z<=-r+2;
		if(y==0) {
			if(z==r-1 && ax<=1) return Blocks.SPRUCE_PLANKS;
			if(left && p.improvements()>0) return switch(k) {
				case PIG -> Blocks.MUD; case DUCK -> Blocks.WATER; case SHEEP -> Blocks.MOSS_BLOCK;
				case CHICKEN -> Blocks.HAY_BLOCK; case RABBIT -> Blocks.COARSE_DIRT; default -> k.floor;
			};
			if(right && p.improvements()>1) return switch(k) {
				case PIG -> Blocks.PODZOL; case SHEEP -> Blocks.WOOL.white(); case RABBIT -> Blocks.MOSS_BLOCK;
				case GOAT -> Blocks.MOSSY_COBBLESTONE; default -> Blocks.HAY_BLOCK;
			};
			return (x*7+z*11)%5==0 && x!=0 ? Blocks.MOSS_BLOCK:k.floor;
		}
		if(left && p.improvements()>0) {
			if(k==Kind.COW && x==1-r && z==1-r && y<=2) return Blocks.STRIPPED_OAK_LOG;
			if(k==Kind.GOAT && y<=(x==1-r?2:1)) return Blocks.ANDESITE;
			if(k==Kind.SHEEP && y==1) return Blocks.SHORT_GRASS;
			if(k==Kind.RABBIT && y==2) return Blocks.ROOTED_DIRT;
			if(k==Kind.CHICKEN && y==1 && z==1-r) return Blocks.OAK_TRAPDOOR;
		}
		if(right && p.improvements()>1 && y==1) {
			if(k==Kind.GOAT && x==r-1) return Blocks.TUFF;
			if(k==Kind.COW || k==Kind.DUCK) return z==1-r?Blocks.HAY_BLOCK:Blocks.AIR;
			if(k==Kind.CHICKEN && z==1-r) return Blocks.OAK_FENCE;
			if(k==Kind.RABBIT && x==r-1) return Blocks.AZALEA;
		}
		if(y==1 && z==1-r && ax<=1 && k.floor==Blocks.GRASS_BLOCK && !(left || right))
			return x==-1?Blocks.POPPY:x==0?Blocks.OXEYE_DAISY:Blocks.DANDELION;
		if(y==1 && z==0 && ax==r-1 && k==Kind.DUCK) return Blocks.FERN;
		if(y==1 && ax==r-1 && z==1 && k.floor==Blocks.GRASS_BLOCK) return Blocks.SHORT_GRASS;
		return Blocks.AIR;
	}
	static InteractionResult use(ServerPlayer user,BlockPos pos) {
		var level=user.level();
		if(!level.dimension().equals(PocketDimension.LEVEL_KEY)) return InteractionResult.PASS;
		var c=CabinRegistry.get(level.getServer()).findByCell(PocketDimension.cellIndexAt(pos).orElse(-1)).orElse(null);
		if(c==null || !CabinSimulation.shouldSimulate(c) || CabinCorridors.hasPending(level.getServer(),c.uuid())) return InteractionResult.PASS;
		if(Apiary.fixture(c,pos)) return Apiary.use(user,c,pos);
		for(var k:Kind.values()) {
			var p=c.upgrades().livestock().pen(k);
			if(p.tier()==0) continue;
			var from=door(c,k);
			var to=exit(c,k,p);
			boolean entering=pos.equals(from);
			boolean board=pos.equals(to.east()) || pos.equals(from.above(2));
			if(!entering && !board && !pos.equals(to)) continue;
			if(board || user.isShiftKeyDown()) {
				return LivestockMenu.open(user,c.uuid(),k.ordinal())?InteractionResult.SUCCESS_SERVER:InteractionResult.FAIL;
			}
			if(!entering && Livestock.release(user,c,k)) return InteractionResult.SUCCESS_SERVER;
			var dest=entering?to.north():from.relative(inward(k));
			if(!level.getBlockState(dest).isAir() || !level.getBlockState(dest.above()).isAir() || user.isPassenger()) {
				user.sendSystemMessage(Component.literal("Clear the livestock doorway before travelling."));
				return InteractionResult.FAIL;
			}
			return user.teleportTo(level,dest.getX()+.5,dest.getY(),dest.getZ()+.5,Set.of(),
				(entering?Direction.NORTH:inward(k)).toYRot(),0,false)?InteractionResult.SUCCESS_SERVER:InteractionResult.FAIL;
		}
		return InteractionResult.PASS;
	}
}
