package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerConnection;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.Set;
import java.util.UUID;

final class WindowPrototypeTest {
	record World(TestServerContext getServer, TestServerConnection getConnection) {}
	private static void scenery(ServerLevel level) {
		for(int d=5;d<=24;d++) for(int x=-11;x<=11;x++) {
			for(int y=100;y<=109;y++) level.setBlock(new BlockPos(x,y,d),(y==100 ?
				(x==2 || x==3 ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK) : Blocks.AIR).defaultBlockState(),2);
			if ((x*x+3*d)%13==0) level.setBlock(new BlockPos(x,101,d),(d%2==0?Blocks.POPPY:Blocks.DANDELION).defaultBlockState(),2);
		}
		for (int[] loc:List.of(new int[]{3,12},new int[]{-3,13},new int[]{7,16},new int[]{-8,20},new int[]{2,23})) {
			var p=new BlockPos(loc[0],101,loc[1]);
			for(int i=0;i<5;i++) level.setBlock(p.above(i),Blocks.OAK_LOG.defaultBlockState(),2);
			for(int x=-2;x<=2;x++) for(int z=-2;z<=2;z++) for (int h=3;h<=6;h++) {
				if (x*x+z*z+(h-4)*(h-4)<=7 && (h>4 || x!=0 || z!=0))
					level.setBlock(p.offset(x,h,z),Blocks.OAK_LEAVES.defaultBlockState(),2);
			}
		}
		for(int i=-5;i<=5;i++) {
			level.setBlock(new BlockPos(i,101,17),Blocks.STONE_BRICKS.defaultBlockState(),2);
			level.setBlock(new BlockPos(i,102,17),Blocks.STONE_BRICKS.defaultBlockState(),2);
		}
		level.setBlock(new BlockPos(0,101,8),Blocks.GOLD_BLOCK.defaultBlockState(),2);
		level.setBlock(new BlockPos(0,102,8),Blocks.LANTERN.defaultBlockState(),2);
	}

	private static void look(World world, double dx, float yaw) {
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			var pos=LiveCabinWindow.panes.get(2).opening.center();
			p.teleportTo(p.level(),pos.x+dx,pos.y-1,pos.z+2.25,Set.of(),yaw,8,false);
		});
		world.getConnection().waitForClientboundPackets();
	}

	private static void capture(ClientGameTestContext ctx,String name) {
		ctx.waitTicks(8);
		ctx.takeScreenshot(TestScreenshotOptions.of("window-"+name).disableCounterPrefix());
	}

	private static void measure(ClientGameTestContext ctx,String state) {
		ctx.waitTicks(10);
		long[] start=new long[9];
		ctx.runOnClient(mc->{
			start[7]=LiveCabinWindow.packets;
			start[8]=LiveCabinWindow.updates;
			start[5]=WindowScene.sampleCount;
			start[6]=WindowScene.sampleTime;
			start[0]=LiveCabinWindow.frames;
			start[1]=LiveCabinWindow.nanos;
			start[2]=LiveCabinWindow.views;
			start[3]=System.nanoTime();
			start[4]=LiveCabinWindow.passes;
		});
		if (state.startsWith("moving")) {
			for (int i=0;i<5;i++) {
				ctx.getInput().holdKeyFor(o->o.keyRight,4);
				ctx.getInput().holdKeyFor(o->o.keyLeft,4);
			}
		} else ctx.waitTicks(40);
		ctx.runOnClient(mc->{
			var scene=LiveCabinWindow.scenes[1];
			long count=WindowScene.sampleCount-start[5];
			long frames=LiveCabinWindow.frames-start[0], views=LiveCabinWindow.views-start[2];
			long passes=(LiveCabinWindow.passes)-start[4];
			PortablePocketCabin.LOGGER.info("WINDOW {} frames={} views={} passes={} elapsed_us/frame={} hook_us/frame={} server_samples={} avg_server_us={} chunks={} draws={} packets={} changed={}",
				state,frames,views,passes,(System.nanoTime()-start[3])/1000/Math.max(1,frames),
				(LiveCabinWindow.nanos-start[1])/1000/Math.max(1,frames),
				count,(WindowScene.sampleTime-start[6])/1000/Math.max(1,count), scene==null ? 0 : scene.chunks(),scene==null ? 0 : scene.draws().size(),LiveCabinWindow.packets-start[7],LiveCabinWindow.updates-start[8]);
			boolean visible=state.equals("rain") || state.equals("visible") || state.equals("moving") || state.equals("moving-pair") || state.equals("pair") || state.equals("wide") || state.equals("moving-wide");
			if (state.equals("pair") && (views<frames*1.9 || count>12))
				throw new AssertionError("Two visible panes should reuse one wall");
			if (state.equals("rain") && passes==0) throw new AssertionError("Rain did not animate");
			if (passes>frames) throw new AssertionError("Only one exterior redraw allowed per frame");
			if (state.equals("moving-pair") && (count>12 || views<frames*1.9))
				throw new AssertionError("Paired panes must share the same render pass");
			if (frames==0 || visible!=(views>0) || visible!=(scene!=null) || visible!=(count>0)
				|| (state.equals("moving") && passes<15))
				throw new AssertionError(state+" expected window activity");
		});
	}

	static void run(ClientGameTestContext ctx, World world, UUID id) {
		ctx.runOnClient(mc->LiveCabinWindow.disabled=true);
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			var registry=CabinRegistry.get(server);
			var c=registry.find(id).orElseThrow();
			var rear=WindowScene.REAR;
			PocketDimension.applyGeneralSpaceExpansion(p.level(),c,5);
			c=registry.expandGeneralSpace(id,c.owner(),3,5,21);
			new CabinWindowWorld(server,p.level()).applyInstall(c,rear,1);
			registry.updateUpgradeState(id,c.upgrades().withWindows(c.upgrades().windows().install(rear,0,List.of(new ItemStack(Items.GLASS)))));
			ExteriorCabin.place(server.overworld(),c.exterior().get(),c.palette());
			scenery(server.overworld());
			p.closeContainer();
		});
		ctx.waitFor(mc->LiveCabinWindow.panes.containsKey(2));
		look(world,0,180);
		world.getConnection().waitForChunksRender();
		capture(ctx,"baseline");
		measure(ctx,"baseline");
		ctx.runOnClient(mc->LiveCabinWindow.disabled=false);
		ctx.waitTicks(34);
		capture(ctx,"front");
		measure(ctx,"visible");
		look(world,.58,165);
		capture(ctx,"side");
		look(world,0,180);
		world.getServer().runOnServer(server->server.overworld().setBlockAndUpdate(new BlockPos(0,101,8),Blocks.DIAMOND_BLOCK.defaultBlockState()));
		ctx.waitFor(mc->LiveCabinWindow.scenes[1]!=null && LiveCabinWindow.scenes[1].draws().stream().anyMatch(d->d.state().is(Blocks.DIAMOND_BLOCK)));
		capture(ctx,"changed");
		// Warm up moving geometry before comparing interleaved two-second runs.
		measure(ctx,"moving");
		look(world,0,180);
		measure(ctx,"moving");
		ctx.runOnClient(mc->LiveCabinWindow.disabled=true);
		look(world,0,180);
		measure(ctx,"moving-baseline");
		look(world,0,180);
		measure(ctx,"moving-baseline");
		ctx.runOnClient(mc->LiveCabinWindow.disabled=false);
		look(world,0,180);
		measure(ctx,"moving");
		ctx.runOnClient(mc->LiveCabinWindow.disabled=false);
		look(world,0,180);
		ctx.waitTicks(18);
		var animal=world.getServer().computeOnServer(server->{
			var level=server.overworld();
			level.setBlockAndUpdate(new BlockPos(0,102,8),Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(new BlockPos(0,101,8),Blocks.AIR.defaultBlockState());
			var cow=new Cow(EntityTypes.COW,level);
			cow.setNoAi(true);
			cow.setPos(.5,101,8.5);
			cow.setYRot(145);
			cow.setYBodyRot(145);
			cow.setYHeadRot(145);
			if (!level.addFreshEntity(cow)) throw new AssertionError("spawn outside");
			return cow.getUUID();
		});
		ctx.waitFor(mc->LiveCabinWindow.scenes[1]!=null && !LiveCabinWindow.scenes[1].animals().isEmpty());
		capture(ctx,"cow");
		var first=LiveCabinWindow.scenes[1].animals().getFirst().position();
		world.getServer().runOnServer(server->server.overworld().getEntity(animal).setPos(1,101,10));
		ctx.waitFor(mc->LiveCabinWindow.scenes[1]!=null && !LiveCabinWindow.scenes[1].animals().isEmpty() && !LiveCabinWindow.scenes[1].animals().getFirst().position().equals(first));
		capture(ctx,"moved");
		ctx.getInput().holdShift();
		ctx.waitTicks(2);
		ctx.getInput().pressMouse(1);
		ctx.waitTicks(2);
		ctx.getInput().releaseShift();
		ctx.waitFor(mc->LiveCabinWindow.panes.get(2).closed);
		capture(ctx,"curtain");
		measure(ctx,"closed");
		ctx.runOnClient(mc->LiveCabinWindow.panes.get(2).closed=false);
		world.getServer().runOnServer(server->{
			var level=world.getConnection().getServerPlayer().level();
			level.setBlockAndUpdate(LiveCabinWindow.panes.get(2).opening.lower().south(),Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(LiveCabinWindow.panes.get(2).opening.lower().above().south(),Blocks.STONE.defaultBlockState());
		});
		measure(ctx,"obscured");
		world.getServer().runOnServer(server->{
			var level=world.getConnection().getServerPlayer().level();
			level.setBlockAndUpdate(LiveCabinWindow.panes.get(2).opening.lower().south(),Blocks.AIR.defaultBlockState());
			level.setBlockAndUpdate(LiveCabinWindow.panes.get(2).opening.lower().above().south(),Blocks.AIR.defaultBlockState());
		});
		look(world,0,0);
		measure(ctx,"offscreen");
		sixPanes(ctx,world,id);
	}

	private static void weatherAndMobs(ClientGameTestContext ctx,World world,UUID id) {
		world.getServer().runCommand("difficulty normal");
		world.getServer().runCommand("fillbiome -12 92 4 11 112 24 minecraft:plains");
		world.getServer().runOnServer(server->{
			var level=server.overworld();
			var p=world.getConnection().getServerPlayer();
			var center=PocketDimension.cellCenter(CabinRegistry.get(server).find(id).orElseThrow().cellIndex());
			// Stand above the sill so the two pools are visible in the captured view.
			p.level().setBlockAndUpdate(center.offset(0,3,-3),Blocks.STONE.defaultBlockState());
			p.teleportTo(p.level(),center.getX()+.5,center.getY()+4,center.getZ()-2.5,Set.of(),180,14,false);
			for (int x=-6;x<=6;x++) for (int z=5;z<=8;z++) if (Math.abs(x)>1) {
				level.setBlock(new BlockPos(x,99,z),Blocks.STONE.defaultBlockState(),2);
				level.setBlock(new BlockPos(x,100,z),(x<0?Blocks.WATER:Blocks.LAVA).defaultBlockState(),2);
				level.setBlock(new BlockPos(x,101,z),Blocks.AIR.defaultBlockState(),2);
			}
			int x=-7;
			for (var type:List.of(EntityTypes.PIG,EntityTypes.CHICKEN,EntityTypes.SHEEP,EntityTypes.CREEPER,
				EntityTypes.SPIDER,EntityTypes.SKELETON,EntityTypes.ZOMBIE)) {
				var mob=type.create(level,net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				mob.setNoAi(true);
				mob.setInvulnerable(true);
				mob.setPersistenceRequired();
				mob.setPos(x+.5,101,10.5);
				mob.setYBodyRot(180);
				mob.setYHeadRot(180);
				if (!level.addFreshEntity(mob)) throw new AssertionError("spawn "+type);
				x+=2;
			}
		});
		ctx.waitFor(mc->{
			var s=LiveCabinWindow.scenes[1];
			return s!=null && s.animals().size()==8 && s.draws().stream().anyMatch(d->d.state().is(Blocks.WATER))
				&& s.draws().stream().anyMatch(d->d.state().is(Blocks.LAVA));
		});
		capture(ctx,"pond");
		world.getServer().runOnServer(server->{
			var level=server.overworld();
			var weather=level.getWeatherData();
			weather.setClearWeatherTime(0);
			weather.setRainTime(5000);
			weather.setRaining(true);
			level.setRainLevel(1);
		});
		ctx.waitFor(mc->LiveCabinWindow.scenes[1].weather().columns().stream().anyMatch(c->!c.snow()));
		capture(ctx,"rain");
		measure(ctx,"rain");
		world.getServer().runCommand("fillbiome -12 92 4 11 112 24 minecraft:snowy_plains");
		ctx.waitFor(mc->LiveCabinWindow.scenes[1].weather().columns().stream().anyMatch(WindowScene.Column::snow));
		capture(ctx,"snow");
		world.getServer().runCommand("fillbiome -16 92 0 15 112 27 minecraft:desert");
		ctx.waitFor(mc->LiveCabinWindow.scenes[1].weather().columns().isEmpty());
		world.getServer().runOnServer(server->{
			server.overworld().getWeatherData().setRaining(false);
			server.overworld().setRainLevel(0);
		});
		ctx.waitFor(mc->LiveCabinWindow.scenes[1].weather().columns().isEmpty());
	}

	private static void sixPanes(ClientGameTestContext ctx,World world,UUID id) {
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			var registry=CabinRegistry.get(server);
			var c=registry.find(id).orElseThrow();
			var center=PocketDimension.cellCenter(c.cellIndex());
			p.teleportTo(p.level(),center.getX()+.5,center.getY()+1,center.getZ()+.5,Set.of(),180,-10,false);
			for (int n=7;n<=21;n+=2) {
				PocketDimension.applyGeneralSpaceExpansion(p.level(),c,n);
				c=registry.expandGeneralSpace(id,c.owner(),n-2,n,21);
			}
			var windows=c.upgrades().windows();
			for (var wall:CabinWindowState.Wall.values()) for (int slot=0;slot<2;slot++) {
				var key=new CabinWindowState.Identity(wall,slot);
				while (windows.tier(key)<6) windows=windows.install(key,windows.tier(key),List.of(new ItemStack(Items.GLASS)));
			}
			c=registry.updateUpgradeState(id,c.upgrades().withWindows(windows));
			new CabinWindowWorld(server,p.level()).applyRelayout(c,21);
			for (int x=-22;x<=22;x++) for (int z=-8;z<=12;z++) if (Math.abs(x)>2)
				server.overworld().setBlock(new BlockPos(x,100,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
			server.overworld().setBlockAndUpdate(new BlockPos(7,101,2),Blocks.EMERALD_BLOCK.defaultBlockState());
			server.overworld().setBlockAndUpdate(new BlockPos(-7,101,2),Blocks.REDSTONE_BLOCK.defaultBlockState());
		});
		ctx.waitFor(mc->LiveCabinWindow.panes.size()==6 && LiveCabinWindow.scenes[1]!=null);
		world.getConnection().waitForChunksRender();
		capture(ctx,"wide");
		measure(ctx,"wide");
		measure(ctx,"moving-wide");
		ctx.runOnClient(mc->LiveCabinWindow.disabled=true);
		measure(ctx,"moving-wide-baseline");
		ctx.runOnClient(mc->LiveCabinWindow.disabled=false);
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			p.teleportTo(p.level(),p.getX(),p.getY(),p.getZ()-5,Set.of(),180,-10,false);
		});
		ctx.waitFor(mc->LiveCabinWindow.scenes[0]==null && LiveCabinWindow.scenes[2]==null);
		capture(ctx,"pair");
		measure(ctx,"pair");
		measure(ctx,"moving-pair");
		weatherAndMobs(ctx,world,id);
		ctx.runOnClient(mc->LiveCabinWindow.panes.get(2).closed=true);
		capture(ctx,"half-closed");
		ctx.runOnClient(mc->{
			if (LiveCabinWindow.scenes[1]==null || LiveCabinWindow.panes.get(3).closed) throw new AssertionError("Independent curtains");
		});
		for (int wall:new int[]{0,2}) {
			world.getServer().runOnServer(server->{
				var p=world.getConnection().getServerPlayer();
				p.teleportTo(p.level(),p.getX(),p.getY(),PocketDimension.cellCenter(CabinRegistry.get(server).find(id).orElseThrow().cellIndex()).getZ()+.5,Set.of(),wall==0?90:-90,-10,false);
			});
			ctx.waitFor(mc->LiveCabinWindow.scenes[wall]!=null && LiveCabinWindow.scenes[wall].draws().stream()
				.anyMatch(d->d.state().is(wall==0?Blocks.EMERALD_BLOCK:Blocks.REDSTONE_BLOCK)));
			capture(ctx,"wall-"+wall);
		}
		world.getServer().runOnServer(server->{
			var p=world.getConnection().getServerPlayer();
			p.teleportTo(server.overworld(),0,105,0,Set.of(),0,0,false);
		});
		ctx.waitFor(mc->LiveCabinWindow.panes.isEmpty() && java.util.Arrays.stream(LiveCabinWindow.scenes).allMatch(java.util.Objects::isNull));
	}
}
