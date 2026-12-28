package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import static dev.portablepocketcabin.CabinCorridorSnapshot.FLAGS;
import static net.minecraft.world.level.block.Blocks.*;

/** Single set of pools, with the working deck above a dry cross-shaped viewing gallery. */
record AquacultureHall(ServerLevel level, CabinRecord cabin, BlockPos origin) {
	AquacultureHall(ServerLevel level, CabinRecord cabin) {
		this(level,cabin,AquacultureRoom.origin(cabin));
	}

	private void place(int x,int y,int z,Block block) {
		level.setBlock(origin.offset(x,y,z),block.defaultBlockState(),FLAGS);
	}

	private void lamp(int x,int z) {
		place(x,5,z,IRON_CHAIN);
		place(x,4,z,IRON_CHAIN);
		level.setBlock(origin.offset(x,3,z),LANTERN.defaultBlockState().setValue(LanternBlock.HANGING,true),FLAGS);
	}

	void build() {
		// Gallery walls and floor. Leave three blocks across for the stairs.
		for(int x=0;x<=22;x++) for(int z=0;z<=26;z++){
			boolean edge=x==0||x==22||z==0||z==26;
			boolean post=x==0||x==9||x==13||x==22;
			boolean beam=z==1||z==9||z==17||z==24;
			boolean glass=(x==9||x==13)&&(z>=2&&z<=6||z>=12&&z<=16)
				|| (z==7||z==11)&&(x>=2&&x<=8||x>=14&&x<=20);
			boolean dry=(x>=10&&x<=12&&z>=1&&z<=22)||(z>=8&&z<=10&&x>=1&&x<=21);
			boolean lane=x==11||z==9;
			place(x,-5,z,lane?STRIPPED_SPRUCE_LOG:DARK_PRISMARINE);
			for(int y=-4;y<0;y++){
				Block wall=glass&&y>=-3?GLASS:y==-4?DARK_PRISMARINE:PRISMARINE_BRICKS;
				place(x,y,z,dry?AIR:wall);
			}
			if(!(z>=19&&z<=22&&x>=10&&x<=12))
				place(x,-1,z,glass?GLASS:post||z==7||z==11||z==17?DARK_OAK_PLANKS:SPRUCE_PLANKS);
			if(edge) for(int y=0;y<7;y++) place(x,y,z,
				y==0||y==5||((x==0||x==22)?z%4==1:x%4==3)?STRIPPED_DARK_OAK_LOG:
				y==1?SPRUCE_PLANKS:OAK_PLANKS);
			place(x,7,z,post||beam||x%4==0||z%4==0?DARK_OAK_PLANKS:GLASS);
			if(post||beam)place(x,6,z,STRIPPED_SPRUCE_LOG);
			if(x>=10&&x<=12&&z>=8&&z<=10)place(x,-1,z,GLASS);
			if(dry&&floorLight(x,z))place(x,-5,z,SEA_LANTERN);
			if(x>=10&&x<=12&&z>=19&&z<=22)
				level.setBlock(origin.offset(x,z-23,z),SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH),FLAGS);
		}

		// Spruce posts, railings, lanterns and planting along the upper deck.
		for(int x:new int[]{9,13})for(int z:new int[]{1,17,23}){
			for(int y=0;y<6;y++)place(x,y,z,STRIPPED_DARK_OAK_LOG);
			place(x,0,z,STRIPPED_SPRUCE_LOG);
			place(x,4,z,SEA_LANTERN);
			for(int d:new int[]{-1,1})place(x+d,5,z,STRIPPED_SPRUCE_LOG);
		}
		for(int x:new int[]{9,13})for(int z=18;z<=22;z++)
			level.setBlock(origin.offset(x,0,z),SPRUCE_FENCE.defaultBlockState()
				.setValue(BlockStateProperties.NORTH,true).setValue(BlockStateProperties.SOUTH,true),FLAGS);
		for(int z:new int[]{1,9,17,24})for(int x:new int[]{4,18})lamp(x,z);
		lamp(11,9); lamp(11,17);
		for(int x:new int[]{1,21})for(int z:new int[]{1,5,9,13,17,21,25}){
			place(x,0,z,STRIPPED_SPRUCE_LOG); place(x,1,z,z%8==1?LANTERN:POTTED_FERN);
		}
		for(int x:new int[]{2,3,4,5,6,7,8,14,15,16,17,18,19,20}){
			place(x,0,25,x%3==0?STRIPPED_OAK_LOG:STRIPPED_SPRUCE_LOG);
			if(x%3==0)place(x,1,25,LANTERN);
			if(x%3==1)place(x,1,25,POTTED_AZALEA);
		}
		for(int x=9;x<=13;x++){
			place(x,0,1,STRIPPED_SPRUCE_LOG);place(x,1,1,x==11?LANTERN:POTTED_FERN);
		}

		// Light the gallery without blocking the glass or the stairs.
		for(int x:new int[]{9,13})for(int z:new int[]{1,7,11,17,19,21}){
			for(int y=-4;y<=-2;y++)place(x,y,z,y==-4?SEA_LANTERN:STRIPPED_DARK_OAK_LOG);
		}
		for(int x:new int[]{1,21})for(int z:new int[]{8,10}){
			place(x,-4,z,STRIPPED_SPRUCE_LOG);place(x,-3,z,LANTERN);
		}
		for(int x:new int[]{10,12}){
			place(x,-4,1,STRIPPED_SPRUCE_LOG);place(x,-3,1,POTTED_FERN);place(x,-2,1,STRIPPED_DARK_OAK_LOG);
		}
		for(int x:new int[]{1,21})for(int z:new int[]{3,7,11,15,19,23}){
			place(x,0,z,DARK_OAK_PLANKS);
			for(int y=1;y<=2;y++)level.setBlock(origin.offset(x,y,z),OAK_LEAVES.defaultBlockState()
				.setValue(BlockStateProperties.PERSISTENT,true),FLAGS);
			level.setBlock(origin.offset(x,3,z),FLOWERING_AZALEA_LEAVES.defaultBlockState()
				.setValue(BlockStateProperties.PERSISTENT,true),FLAGS);
		}

		for(int x:new int[]{1,21})
			level.setBlock(origin.offset(x,-4,9),CabinFurniture.BENCH.defaultBlockState()
				.setValue(FurnitureBlock.FACING,x==1?Direction.EAST:Direction.WEST),FLAGS);

		// Reserve an unobstructed panel on the east wall for a future specialist wing.
		place(21,0,21,AIR); place(21,1,21,AIR);
		for(int y=0;y<3;y++)place(22,y,21,y==2?SEA_LANTERN:DARK_PRISMARINE);
		for(int i=0;i<4;i++)pool(i);
	}

	private void pool(int index) {
		var corner=AquacultureRoom.pool(cabin,index);
		var substrate=switch(index) { case 0 -> GRAVEL; case 1 -> STONE; default -> SAND; };
		for(int x=0;x<7;x++)for(int z=0;z<5;z++){
			var floor=(x*17+z*13)%11==2?SEA_LANTERN:substrate;
			level.setBlock(corner.offset(x,-1,z),floor.defaultBlockState(),FLAGS);
			for(int y=0;y<3;y++)level.setBlock(corner.offset(x,y,z),WATER.defaultBlockState(),FLAGS);
		}
		level.setBlock(AquacultureRoom.control(cabin,index),CARTOGRAPHY_TABLE.defaultBlockState(),FLAGS);
	}

	private static boolean floorLight(int x,int z){return (x==10||x==12)&&z%5==4||(z==8||z==10)&&x%5==1;}
}
