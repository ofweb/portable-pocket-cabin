package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import java.util.*;

final class LiveCabinWindow {
	private static final Identifier CURTAIN=Identifier.withDefaultNamespace("textures/block/red_wool.png");
	static boolean disabled=!Boolean.parseBoolean(System.getProperty("ppc.liveWindow","true"));
	static long frames, nanos, views, passes, packets, updates;
	static final WindowScene.Scene[] scenes=new WindowScene.Scene[3];
	static final Map<Integer,Pane> panes=new LinkedHashMap<>();
	private static int session,desired,sent,heartbeat;
	private static long lastRender;
	private static int firstWall;

	// One off-axis projection and one terrain upload for both panes, including the wall gap.
	private static final Wall[] walls=new Wall[3];
	private static final class Wall {
		final Vec3 center;
		final int width,height;
		WindowPass pass;
		Wall(List<WindowScene.Opening> openings) {
			var base=openings.getFirst();
			var right=base.outward().getClockWise();
			double lo=-base.width()*.5,hi=-lo;
			int h=base.height();
			for (var o:openings) {
				var delta=o.center().subtract(base.center());
				double x=delta.x*right.getStepX()+delta.z*right.getStepZ();
				lo=Math.min(lo,x-o.width()*.5);
				hi=Math.max(hi,x+o.width()*.5);
				h=Math.max(h,o.height());
			}
			width=(int)Math.round(hi-lo);
			height=h;
			center=base.center().relative(right,(hi+lo)/2).add(0,(height-base.height())*.5,0);
		}
	}

	static final class Pane {
		final WindowScene.Opening opening;
		final Vec3 center;
		final AABB bounds;
		final Wall wall;
		final float u0,uSize,vSize;
		boolean closed,unobstructed;
		Vec3 testedEye;
		long nextProbe;

		Pane(WindowScene.Opening opening,Wall wall) {
			this.opening=opening;
			center=opening.center();
			boolean rear=opening.wall()==1;
			bounds=AABB.ofSize(center,rear?opening.width():.03,opening.height(),rear?.03:opening.width());
			this.wall=wall;
			var right=opening.outward().getClockWise();
			var delta=center.subtract(wall.center);
			uSize=(float)opening.width()/wall.width;
			vSize=(float)opening.height()/wall.height;
			u0=(1-uSize)/2+(float)(delta.x*right.getStepX()+delta.z*right.getStepZ())/wall.width;
		}
		boolean visible(Minecraft mc,Vec3 eye,long now) {
			if (testedEye==null || now>=nextProbe || eye.distanceToSqr(testedEye)>.0025) {
				testedEye=eye;
				nextProbe=now+100_000_000L;
				unobstructed=false;
				for (int i=0;i<5;i++) {
					var point=i==0 ? center : center.relative(opening.outward().getClockWise(),
						(i<3?-.46:.46)*opening.width()).add(0,(i%2==0?-.46:.46)*opening.height(),0);
					var hit=mc.level.clip(new ClipContext(eye,point,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,mc.player));
					if (hit.getType()==HitResult.Type.MISS || opening.contains(hit.getBlockPos())) {
						unobstructed=true;
						break;
					}
				}
			}
			return unobstructed;
		}
	}
	private static void reset(Minecraft mc) {
		for (var wall:walls) if (wall!=null && wall.pass!=null) mc.getTextureManager().release(wall.pass.id);
		Arrays.fill(walls,null);
		panes.clear();
		Arrays.fill(scenes,null);
		session=desired=sent=heartbeat=0;
	}

	static void register() {
		ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->reset(mc));
		ClientPlayNetworking.registerGlobalReceiver(WindowNetwork.Layout.TYPE,(layout,ctx)->{
			reset(ctx.client());
			session=layout.session();
			for (var o:layout.openings()) {
				if (walls[o.wall()]==null) walls[o.wall()]=new Wall(layout.openings().stream()
					.filter(other->other.wall()==o.wall()).toList());
				panes.put(o.id(),new Pane(o,walls[o.wall()]));
			}
		});
		ClientPlayNetworking.registerGlobalReceiver(WindowNetwork.Frame.TYPE,(frame,ctx)->{
			if (frame.session()!=session) return;
			scenes[frame.wall()]=frame.apply(scenes[frame.wall()]);
			packets++;
			updates+=frame.changed().size();
		});
		LevelRenderEvents.COLLECT_SUBMITS.register(LiveCabinWindow::submit);
		ClientTickEvents.END_CLIENT_TICK.register(mc->{
			if (panes.isEmpty()) return;
			if (mc.level==null || mc.level.dimension()!=PocketDimension.LEVEL_KEY || disabled ||
				System.nanoTime()-lastRender>500_000_000L) desired=0;
			if (desired!=sent || desired!=0 && --heartbeat<=0) {
				ClientPlayNetworking.send(new WindowNetwork.Watch(session,desired));
				sent=desired;
				heartbeat=6;
			}
		});
		UseBlockCallback.EVENT.register((player,level,hand,hit)->{
			if (!disabled && level.isClientSide() && level.dimension()==PocketDimension.LEVEL_KEY &&
				hand==InteractionHand.MAIN_HAND && player.getMainHandItem().isEmpty() && player.isShiftKeyDown()) {
				for (var p:panes.values()) if (p.opening.contains(hit.getBlockPos())) {
					p.closed=!p.closed;
					return InteractionResult.SUCCESS;
				}
			}
			return InteractionResult.PASS;
		});
	}

	private static void submit(LevelRenderContext ctx) {
		long start=System.nanoTime();
		lastRender=start;
		desired=0;
		try {
			var mc=Minecraft.getInstance();
			if (disabled || panes.isEmpty() || mc.level==null || mc.player==null ||
				mc.level.dimension()!=PocketDimension.LEVEL_KEY) return;
			// A corner view can include all three walls. Rotate the first opportunity
			// to refresh and reuse cached targets for the rest of this frame.
			int first=firstWall;
			long before=passes;
			for (int step=0;step<3;step++) {
				int index=(first+step)%3;
				if (walls[index]==null) continue;
				for (int slot=0;slot<2;slot++) {
					var p=panes.get(index*2+slot);
					if (p!=null) draw(ctx,mc,p,start,before==passes);
				}
			}
		} finally {
			nanos+=System.nanoTime()-start;
			frames++;
		}
	}

	private static void draw(LevelRenderContext ctx,Minecraft mc,Pane p,long start,boolean budget) {
		var camera=ctx.levelState().cameraRenderState;
		var opening=p.opening;
		var eye=camera.pos.subtract(p.center);
		var forward=opening.outward();
		var right=forward.getClockWise();
		double depth=-eye.x*forward.getStepX()-eye.z*forward.getStepZ();
		if (depth<.06 || eye.lengthSqr()>32*32 ||
			!camera.cullFrustum.isVisible(p.bounds) ||
			!CabinWindows.isManagedWindowBlock(mc.level.getBlockState(opening.lower()).getBlock()) ||
			!p.visible(mc,camera.pos,start)) return;
		boolean curtain=p.closed;
		var wall=p.wall;
		if (!curtain) {
			desired|=1<<opening.wall();
			var scene=scenes[opening.wall()];
			if (scene==null) return;
			if (wall.pass==null) {
				if (!budget) return;
				wall.pass=new WindowPass(opening.wall(),wall.width,wall.height);
				mc.getTextureManager().register(wall.pass.id,wall.pass);
			}
			var offset=camera.pos.subtract(wall.center);
			var local=new Vec3(offset.x*right.getStepX()+offset.z*right.getStepZ(),offset.y,depth);
			if (budget) {
				int old=wall.pass.passes;
				if (!wall.pass.render(scene,local,start)) return;
				if (old!=wall.pass.passes) {
					passes++;
					firstWall=(opening.wall()+1)%3;
				}
			}
			views++;
		}
		var matrices=ctx.poseStack();
		matrices.pushPose();
		matrices.translate(-eye.x,-eye.y,-eye.z);
		ctx.submitNodeCollector().submitCustomGeometry(matrices,RenderTypes.text(curtain ? CURTAIN : wall.pass.id),
			(pose,out)->{
				int strips=curtain ? 16*opening.width() : 1;
				for (int strip=0;strip<strips;strip++) for (int i=0;i<4;i++) {
					int edge=(i==1 || i==2) ? strip+1 : strip;
					boolean ridge=curtain && edge%2==1;
					float u=(float)edge/strips, y=i>=2 ? 1f : -1f;
					int shade=curtain ? (ridge ? 248 : 135) : 255;
					float x=(u-.5f)*opening.width(),z=curtain ? (ridge ? .13f : .07f) : 0;
					out.addVertex(pose,x*right.getStepX()-z*forward.getStepX(),y*opening.height()*.5f,
						x*right.getStepZ()-z*forward.getStepZ())
						.setColor(shade,shade,shade,255)
						.setUv(curtain ? u : p.u0+u*p.uSize,curtain ? (1-y)*.5f : (1+y)*.5f*p.vSize).setLight(WindowPass.LIGHT);
				}
			});
		matrices.popPose();
	}
}
