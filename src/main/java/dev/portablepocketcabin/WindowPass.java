package dev.portablepocketcabin;

import com.mojang.blaze3d.GpuFormat;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Optional;
import java.util.OptionalDouble;

/** One narrow off-axis pass, with a private depth attachment. Never calls LevelRenderer recursively. */
final class WindowPass extends AbstractTexture {
	final Identifier id;
	private final float halfWidth,halfHeight;
	static final int LIGHT=0xF000F0;

	// Never queue catch-up frames. A missed budget only leaves the last image on the pane.
	private static final long INTERVAL=1_000_000_000L/Math.clamp(Integer.getInteger("ppc.windowFps",30),15,120);
	private long nextPass;
	private final TextureTarget target;
	private final ProjectionMatrixBuffer projection=new ProjectionMatrixBuffer("Cabin window");
	private WindowScene.Scene previous;
	private BlockStateModelSet models;
	private GpuBuffer vertices;
	private int indices;
	private final WindowMobs mobs=new WindowMobs();
	private final WindowEffects effects=new WindowEffects();
	private Vec3 eye;
	private boolean disposed;

	int passes;

	WindowPass(int wall,int width,int height) {
		id=PortablePocketCabin.id("live_window_"+wall);
		halfWidth=width*.5f;
		halfHeight=height*.5f;
		int scale=Math.min(512/width,384/height);
		target=new TextureTarget("Cabin window",scale*width,scale*height,true,GpuFormat.RGBA8_UNORM);
		texture=target.getColorTexture();
		textureView=target.getColorTextureView();
		sampler=RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
	}

	@Override public void close() {
		if (disposed) return;
		disposed=true;
		target.destroyBuffers();
		projection.close();
		mobs.close();
		effects.close();
		if (vertices!=null) vertices.close();
	}

	boolean render(WindowScene.Scene scene, Vec3 relative, long now) {
		if (disposed) return false;
		var current=Minecraft.getInstance().getModelManager().getBlockStateModelSet();
		boolean reload=models!=current;
		if (!reload && previous!=null && now<nextPass) return true;
		boolean changed=reload || previous==null || scene.forward()!=previous.forward()
			|| (previous!=scene && !previous.draws().equals(scene.draws()));
		if (changed) {
			models=current;
			upload(scene);
		}
		boolean moved=previous==null || reload || !scene.animals().equals(previous.animals());
		if (moved) mobs.update(scene.animals(),reload);
		boolean weather=effects.update(scene,changed,reload || previous==null || scene.sky()!=previous.sky()
			|| !previous.weather().equals(scene.weather()),now);
		boolean stationary=!changed && !moved && !weather && previous.sky()==scene.sky() && relative.distanceToSqr(eye)<1e-8;
		previous=scene;
		if (stationary) return true;
		nextPass=now+INTERVAL;
		eye=relative;
		passes++;
		// Use wall-local coordinates. Near plane edges coincide with all four
		// aperture edges, even when the viewer steps sideways or crouches.
		float x=(float)eye.x, y=(float)eye.y, z=(float)eye.z;
		float far=z+WindowScene.DEPTH+1, scale=far/z;
		var device=RenderSystem.getDevice();
		// 26.2 uses reversed depth. JOML expects the extents at its first distance.
		var lens=new Matrix4f().setFrustum((-halfWidth-x)*scale,(halfWidth-x)*scale,(-halfHeight-y)*scale,(halfHeight-y)*scale,
			far,z,device.getDeviceInfo().isZZeroToOne());
		var transform=RenderSystem.getDynamicUniforms().writeTransform(new Matrix4f().translation(-x,-y-halfHeight+1,-z));
		var proj=projection.getBuffer(lens);
		var type=RenderTypes.cutoutMovingBlock();
		var order=RenderSystem.getSequentialBuffer(type.primitiveTopology());
		int max=indices;
		for (var batch:mobs.batches) max=Math.max(max,batch.count());
		for (var batch:effects.liquids) max=Math.max(max,batch.count());
		for (var batch:effects.weather) max=Math.max(max,batch.count());
		if (max>0) order.getBuffer(max);
		float day=Math.max(.08f,1-scene.sky()/12f);
		var sky=switch(scene.weather().profile()) {
			case NETHER -> new Vector4f(.25f,.043f,.025f,1);
			case END -> new Vector4f(.035f,.023f,.055f,1);
			case DAWN -> new Vector4f(.98f*day,.66f*day,.56f*day,1);
			case SUNSET -> new Vector4f(.96f*day,.42f*day,.27f*day,1);
			case RAIN -> new Vector4f(.46f*day,.52f*day,.60f*day,1);
			case THUNDER -> new Vector4f(.28f*day,.31f*day,.38f*day,1);
			default -> new Vector4f(.41f*day,.66f*day,.99f*day,1);
		};
		try (var pass=device.createCommandEncoder().createRenderPass(()->"Cabin exterior",
			textureView,Optional.of(sky),target.getDepthTextureView(),OptionalDouble.of(0))) {
			if (indices>0) draw(pass,type,vertices,indices,proj,transform);
			for (var batch:mobs.batches) draw(pass,batch.type(),batch.vertices(),batch.count(),proj,transform);
			for (var batch:effects.liquids) draw(pass,batch.type(),batch.vertices(),batch.count(),proj,transform);
			for (var batch:effects.weather) draw(pass,batch.type(),batch.vertices(),batch.count(),proj,transform);
		}
		return true;
	}

	private static void draw(RenderPass pass, RenderType type, GpuBuffer vertices, int indices, GpuBufferSlice proj,
		GpuBufferSlice transform) {
		var order=RenderSystem.getSequentialBuffer(type.primitiveTopology());
		var prepared=type.prepare();
		pass.setPipeline(prepared.pipeline());
		RenderSystem.bindDefaultUniforms(pass);
		pass.setUniform("Projection",proj);
		pass.setUniform("DynamicTransforms",transform);
		for (var t:prepared.textures()) pass.bindTexture(t.name(),t.textureView(),t.sampler());
		pass.setVertexBuffer(0,vertices.slice());
		pass.setIndexBuffer(order.getBuffer(indices),order.type());
		pass.drawIndexed(indices,1,0,0,0);
	}

	private void upload(WindowScene.Scene scene) {
		var type=RenderTypes.cutoutMovingBlock();
		var forward=scene.forward();
		var right=forward.getClockWise();
		var parts=new ArrayList<BlockStateModelPart>();
		var random=RandomSource.create(42);
		try (var scratch=new ByteBufferBuilder(256*1024)) {
			var buffer=new BufferBuilder(scratch,type.primitiveTopology(),type.format());
			for (var draw:scene.draws()) {
				if (draw.state().getBlock() instanceof net.minecraft.world.level.block.LiquidBlock) continue;
				parts.clear();
				models.get(draw.state()).collectParts(random,parts);
				for (var part:parts) {
					for (int face=0;face<=6;face++) {
						if (face<6 && (draw.faces() & (1<<face))==0) continue;
						for (var quad:part.getQuads(face==6 ? null : WindowScene.DIRECTIONS[face])) {
							var normal=quad.direction();
							float shade=switch(normal) {
								case UP -> 1f;
								case DOWN -> .52f;
								case NORTH,SOUTH -> .88f;
								case WEST,EAST -> .75f;
							};
							float light=(.22f+.78f*draw.light()/15)*shade;
							int tint=!quad.materialInfo().isTinted() ? 0xFFFFFF :
								draw.state().getBlock() instanceof LeavesBlock ? 0x74AB45 : 0x96CE58;
							for (int i=0;i<4;i++) {
								var point=quad.position(i);
								float dx=draw.x()+point.x()-.5f, dz=draw.z()+point.z()-.5f;
								float u=dx*right.getStepX()+dz*right.getStepZ();
								float depth=dx*forward.getStepX()+dz*forward.getStepZ()-.5f;
								long uv=quad.packedUV(i);
								buffer.addVertex(u,draw.y()+point.y()-.5f,-depth)
									.setColor((int)((tint>>16)*light),(int)(((tint>>8)&255)*light),(int)((tint&255)*light),255)
									.setUv(UVPair.unpackU(uv),UVPair.unpackV(uv))
									.setOverlay(OverlayTexture.NO_OVERLAY).setLight(LIGHT).setNormal(0,1,0);
							}
						}
					}
				}
			}
			try (var mesh=buffer.build()) {
				if (vertices!=null) vertices.close();
				vertices=null;
				indices=0;
				if (mesh!=null) {
					vertices=RenderSystem.getDevice().createBuffer(()->"Exterior faces",GpuBuffer.USAGE_VERTEX,mesh.vertexBuffer());
					indices=mesh.drawState().indexCount();
				}
			}
		}
	}
}
