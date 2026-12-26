package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.block.LiquidBlock;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.level.Level;
import dev.portablepocketcabin.CabinWindowState.Wall;

/** Read the live exterior on the server thread. Never transfer chunks or block entities. */
final class WindowScene {
	static final CabinWindowState.Identity REAR = new CabinWindowState.Identity(Wall.REAR, 0);
	static final Direction[] DIRECTIONS = Direction.values();
	static final int DEPTH = 20, HALF = 11;
	private static final TicketType VIEW = new TicketType(12, TicketType.FLAG_LOADING);

	record Opening(int id, BlockPos lower, int tier) {
		int wall() { return id/2; }
		Direction outward() { return switch (wall()) {
			case 0 -> Direction.WEST;
			case 1 -> Direction.NORTH;
			default -> Direction.EAST;
		}; }
		int width() { return CabinWindowLayout.dimensions(tier).width(); }
		int height() { return CabinWindowLayout.dimensions(tier).height(); }
		Vec3 center() {
			double shift=(width()-1)*.5;
			return Vec3.atCenterOf(lower).add(wall()==1 ? shift : 0,(height()-1)*.5,wall()==1 ? 0 : shift)
				.relative(outward().getOpposite(),.085);
		}
		boolean contains(BlockPos pos) {
			var v=Vec3.atCenterOf(pos).subtract(center());
			return Math.abs(v.y)<height()*.5 && Math.abs(wall()==1?v.z:v.x)<.5
				&& Math.abs(wall()==1?v.x:v.z)<width()*.5;
		}
	}
	record Draw(BlockState state, int x, int y, int z, int faces, int light) {
		int key() { return (x+32)<<12 | (y+32)<<6 | (z+32); }
	}
	record Animal(Vec3 position, WindowCreatures appearance, boolean baby, float body, float head, float pitch, float stride, float speed) {}
	record Scene(Direction forward, List<Draw> draws, List<Animal> animals, int sky, int chunks, int dimension, Weather weather) {}

	// Sampling every other lateral block on seven depth planes gives at most 84 columns.
	record Column(int u,int depth,int floor,boolean snow) {
		int packed() { return u+HALF | depth<<5 | (floor+7)<<10 | (snow?1<<15:0); }
		static Column unpack(int value) {
			return new Column((value&31)-HALF,(value>>5)&31,((value>>10)&31)-7,(value&32768)!=0);
		}
	}
	record Weather(CabinWindows.Profile profile,List<Column> columns) {
		static final Weather CLEAR=new Weather(CabinWindows.Profile.DAY,List.of());
		Weather { columns=List.copyOf(columns); }
	}
	static volatile long sampleCount, sampleTime;
	private static final int ALL = 63;

	static List<Opening> openings(CabinRecord c) {
		var layout=CabinWindowLayout.current(c.cellIndex(),c.progression().generalSize(),c.upgrades().windows());
		var result=new ArrayList<Opening>();
		for (var w:layout.windows()) {
			var lower=w.positions().stream().min(BlockPos::compareTo).orElseThrow();
			result.add(new Opening(w.identity().wall().ordinal()*2+w.identity().slot(),lower,w.tier()));
		}
		return List.copyOf(result);
	}

	static Direction facing(CabinExterior outer,int wall) {
		return switch (Wall.values()[wall]) {
			case LEFT -> outer.facing().getClockWise();
			case RIGHT -> outer.facing().getCounterClockWise();
			case REAR -> outer.facing().getOpposite();
		};
	}

	// No synchronous chunk loads. Level 33 loading tickets expire independently of client cleanup.
	static Scene extract(ServerLevel level, CabinExterior outer, int wall) {
		var forward=facing(outer,wall);
		var origin=ExteriorCabin.local(outer,0,2,2).relative(forward,2);
		var right = forward.getClockWise();
		var a = origin.relative(right,-HALF).relative(forward);
		var b = origin.relative(right,HALF).relative(forward,DEPTH);
		int minX=Math.min(a.getX(),b.getX())>>4, maxX=Math.max(a.getX(),b.getX())>>4;
		int minZ=Math.min(a.getZ(),b.getZ())>>4, maxZ=Math.max(a.getZ(),b.getZ())>>4;
		var source = level.getChunkSource();
		var chunks = new LevelChunk[maxX-minX+1][maxZ-minZ+1];
		int count = 0;
		for (int x=minX;x<=maxX;x++) for (int z=minZ;z<=maxZ;z++) {
			source.addTicketWithRadius(VIEW,new ChunkPos(x,z),0);
			var chunk = source.getChunkNow(x,z);
			chunks[x-minX][z-minZ] = chunk;
			if (chunk!=null) count++;
		}
		if (count < chunks.length*chunks[0].length) return null;
		var draws = new ArrayList<Draw>();
		var pos = new BlockPos.MutableBlockPos();
		int sky = level.getSkyDarken();
		var profile=CabinWindows.profile(level.dimension(),level.getOverworldClockTime(),level.isRaining(),
			level.isThundering(),CabinLifecycle.DEPLOYED);
		boolean wet=profile==CabinWindows.Profile.RAIN || profile==CabinWindows.Profile.THUNDER;
		var columns=new ArrayList<Column>();
		for (int d=1;d<=DEPTH;d++) for (int u=-HALF;u<=HALF;u++) {
			int x=origin.getX()+d*forward.getStepX()+u*right.getStepX();
			int z=origin.getZ()+d*forward.getStepZ()+u*right.getStepZ();
			var chunk = chunks[(x>>4)-minX][(z>>4)-minZ];
			if (wet && d%3==1 && (u+d)%2==0) {
				int floor=Math.max(-7,chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z)+1-origin.getY());
				if (floor<=9) {
					int y=origin.getY()+floor;
					var biome=chunk.getNoiseBiome(x>>2,y>>2,z>>2).value();
					var kind=biome.getPrecipitationAt(pos.set(x,y,z),level.getSeaLevel());
					if (kind!=Biome.Precipitation.NONE) columns.add(new Column(u,d,floor,kind==Biome.Precipitation.SNOW));
				}
			}
			for (int v=-7;v<=9;v++) {
				int y=origin.getY()+v;
				var state = chunk.getBlockState(pos.set(x,y,z));
				if (state.isAir()) continue;
				int mask=ALL;
				for (var dir:DIRECTIONS) {
					int nx=x+dir.getStepX(), nz=z+dir.getStepZ();
					int cx=(nx>>4)-minX, cz=(nz>>4)-minZ;
					if (cx<0 || cz<0 || cx>=chunks.length || cz>=chunks[0].length) continue;
					var neighbor=chunks[cx][cz].getBlockState(pos.set(nx,y+dir.getStepY(),nz));
					if (neighbor.isSolidRender() || state.getBlock() instanceof LiquidBlock &&
						state.getFluidState().getType().isSame(neighbor.getFluidState().getType()))
						mask &= ~(1<<dir.ordinal());
				}
				if (mask==0) continue;
				int light = Math.max(state.getLightEmission(),level.getRawBrightness(pos.set(x,y+1,z),sky));
				draws.add(new Draw(state,x-origin.getX(),v,z-origin.getZ(),mask,light));
				if (draws.size()>=2048) return null;
			}
		}
		var region=AABB.encapsulatingFullBlocks(a.below(7),b.above(9));
		var animals=new ArrayList<Animal>();
		for (var mob:level.getEntitiesOfClass(Mob.class,region)) {
			var appearance=WindowCreatures.appearance(mob);
			if (appearance==null) continue;
			var relative=mob.position().subtract(Vec3.atCenterOf(origin));
			var local=new Vec3(relative.x*right.getStepX()+relative.z*right.getStepZ(),relative.y,
				.5-relative.x*forward.getStepX()-relative.z*forward.getStepZ());
			animals.add(new Animal(local,appearance,mob.isBaby(),mob.yBodyRot-forward.toYRot()+180,
				mob.getYHeadRot()-mob.yBodyRot,mob.getXRot(),mob.walkAnimation.position(),mob.walkAnimation.speed()));
			if (animals.size()==8) break;
		}
		return new Scene(forward,List.copyOf(draws),List.copyOf(animals),sky,count,
			level.dimension()==Level.NETHER ? 1 : level.dimension()==Level.END ? 2 : 0,new Weather(profile,columns));
	}
}
