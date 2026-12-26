package dev.portablepocketcabin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.tags.FluidTags;
import java.util.ArrayList;
import java.util.List;

import static dev.portablepocketcabin.WindowPass.LIGHT;
import static dev.portablepocketcabin.WindowMobs.Batch;

/** Separate translucent layers keep precipitation animation independent of terrain uploads. */
final class WindowEffects implements AutoCloseable {
	private static final Identifier RAIN=Identifier.withDefaultNamespace("textures/environment/rain.png");
	private static final Identifier SNOW=Identifier.withDefaultNamespace("textures/environment/snow.png");
	final List<Batch> liquids=new ArrayList<>(1), weather=new ArrayList<>(2);
	private long lastStep;

	boolean update(WindowScene.Scene scene,boolean rebuild,boolean weatherChanged,long now) {
		if (rebuild) {
			clear(liquids);
			if (scene.draws().stream().anyMatch(d->d.state().getBlock() instanceof LiquidBlock)) fluids(scene);
		}
		long step=now/100_000_000L;
		if (!weatherChanged && (scene.weather().columns().isEmpty() || step==lastStep)) return false;
		lastStep=step;
		clear(weather);
		if (!scene.weather().columns().isEmpty()) {
			precipitation(scene,step,false);
			precipitation(scene,step,true);
		}
		return true;
	}

	private static void finish(List<Batch> batches,RenderType type,BufferBuilder builder) {
		try (var mesh=builder.build()) {
			if (mesh!=null) batches.add(new Batch(type,RenderSystem.getDevice().createBuffer(
				()->"Window effects",GpuBuffer.USAGE_VERTEX,mesh.vertexBuffer()),mesh.drawState().indexCount()));
		}
	}

	private void fluids(WindowScene.Scene scene) {
		var type=RenderTypes.translucentMovingBlock();
		var models=Minecraft.getInstance().getModelManager().getFluidStateModelSet();
		var forward=scene.forward();
		var right=forward.getClockWise();
		try (var scratch=new ByteBufferBuilder(16384)) {
			var buffer=new BufferBuilder(scratch,type.primitiveTopology(),type.format());
			// Server draw order runs outward from the glass. Draw distant liquid faces first.
			for (var draw:scene.draws().reversed()) {
				if (!(draw.state().getBlock() instanceof LiquidBlock)) continue;
				var fluid=draw.state().getFluidState();
				boolean lava=fluid.getType().is(FluidTags.LAVA);
				if (!lava && !fluid.getType().is(FluidTags.WATER)) continue;
				var model=models.get(fluid);
				float x=draw.x()*right.getStepX()+draw.z()*right.getStepZ();
				float z=.5f-draw.x()*forward.getStepX()-draw.z()*forward.getStepZ();
				float bottom=draw.y()-.5f;
				float top=bottom+((draw.faces() & 1<<Direction.UP.ordinal())==0 ? 1 : fluid.getOwnHeight());
				for (var face:WindowScene.DIRECTIONS) {
					if ((draw.faces() & 1<<face.ordinal())==0) continue;
					boolean flat=face.getStepY()!=0;
					var sprite=(flat && fluid.isSource()?model.stillMaterial():model.flowingMaterial()).sprite();
					int nx=face.getStepX()*right.getStepX()+face.getStepZ()*right.getStepZ();
					int nz=-face.getStepX()*forward.getStepX()-face.getStepZ()*forward.getStepZ();
					float brightness=(lava?1:.27f+.73f*draw.light()/15)*(flat?1:.84f);
					for (int i=0;i<4;i++) {
						float u=i==1 || i==2 ? 1 : 0,v=i>=2 ? 1 : 0;
						float px=flat ? x+u-.5f : x+nx*.5f+(u-.5f)*nz;
						float py=flat ? (face==Direction.UP?top:bottom) : (v==1?top:bottom);
						float pz=flat ? z+(.5f-v)*face.getStepY() : z+nz*.5f-(u-.5f)*nx;
						buffer.addVertex(px,py,pz)
							.setColor((int)((lava?255:76)*brightness),(int)((lava?255:143)*brightness),(int)(255*brightness),255)
							.setUv(sprite.getU(u),sprite.getV(1-v)).setOverlay(OverlayTexture.NO_OVERLAY)
							.setLight(LIGHT).setNormal(nx,face.getStepY(),nz);
					}
				}
			}
			finish(liquids,type,buffer);
		}
	}

	private void precipitation(WindowScene.Scene scene,long step,boolean snow) {
		if (scene.weather().columns().stream().noneMatch(c->c.snow()==snow)) return;
		var type=RenderTypes.entityTranslucent(snow?SNOW:RAIN,false);
		boolean storm=scene.weather().profile()==CabinWindows.Profile.THUNDER;
		int shade=Math.max(80,255-12*scene.sky());
		try (var scratch=new ByteBufferBuilder(32768)) {
			var buffer=new BufferBuilder(scratch,type.primitiveTopology(),type.format());
			for (var c:scene.weather().columns().reversed()) {
				if (c.snow()!=snow) continue;
				int seed=c.u()*71+c.depth()*37;
				float phase=Math.floorMod(seed+step*(snow?3:23),100)*.04f;
				float drift=snow ? .22f*(float)Math.sin(seed+step*.13) : 0;
				float floor=c.floor()-.5f;
				for (float base=floor-phase;base<10;base+=4) {
					for (int i=0;i<4;i++) {
						float u=i==1 || i==2 ? 1 : 0;
						float y=i>=2?base+4:Math.max(base,floor);
						float x=c.u()+(u-.5f)*1.8f+drift+(snow?0:y*.045f);
						buffer.addVertex(x,y,.5f-c.depth()).setColor(shade,shade,shade,storm?205:150)
							.setUv(u,1-(y-base)*.25f).setOverlay(OverlayTexture.NO_OVERLAY)
							.setLight(LIGHT).setNormal(0,0,1);
					}
				}
			}
			finish(weather,type,buffer);
		}
	}

	private static void clear(List<Batch> batches) {
		batches.forEach(Batch::close);
		batches.clear();
	}
	@Override public void close() {
		clear(liquids);
		clear(weather);
	}
}
