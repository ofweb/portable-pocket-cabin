package dev.portablepocketcabin;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.animal.cow.*;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.client.model.animal.pig.*;
import net.minecraft.client.model.animal.sheep.*;
import net.minecraft.client.model.animal.chicken.*;
import net.minecraft.client.model.monster.creeper.CreeperModel;
import net.minecraft.client.model.monster.skeleton.SkeletonModel;
import net.minecraft.client.model.monster.spider.SpiderModel;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.Identifier;
import java.util.HashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;

import java.util.ArrayList;
import java.util.List;

/** Geometry for up to eight visible mobs. Keep baked model parts across pose changes. */
final class WindowMobs implements AutoCloseable {
	record Batch(RenderType type, GpuBuffer vertices, int count) implements AutoCloseable {
		@Override public void close() { vertices.close(); }
	}
	final List<Batch> batches=new ArrayList<>();
	private final HashMap<ModelLayerLocation,ModelPart> parts=new HashMap<>();

	void update(List<WindowScene.Animal> animals,boolean reload) {
		close();
		if (reload) parts.clear();
		if (animals.isEmpty()) return;
		try (var scratch=new ByteBufferBuilder(16384)) {
			for (var a:animals) render(a,scratch);
		}
	}

	private static Identifier skin(String path) {
		return Identifier.withDefaultNamespace("textures/entity/"+path+".png");
	}

	private void render(WindowScene.Animal a,ByteBufferBuilder scratch) {
		boolean baby=a.baby();
		String suffix=baby?"_baby":"";
		switch (a.appearance()) {
			case WindowCreatures.Cattle c -> {
				var variant=c.variant().value();
				var texture=(baby?variant.babyTexture():variant.modelAndTexture().asset()).texturePath();
				var state=new LivingEntityRenderState();
				switch (variant.modelAndTexture().model()) {
					case NORMAL -> emit(a,scratch,state,texture,baby?ModelLayers.COW_BABY:ModelLayers.COW,CowModel::new,-1);
					case WARM -> emit(a,scratch,state,texture,baby?ModelLayers.WARM_COW_BABY:ModelLayers.WARM_COW,WarmCowModel::new,-1);
					case COLD -> emit(a,scratch,state,texture,baby?ModelLayers.COLD_COW_BABY:ModelLayers.COLD_COW,ColdCowModel::new,-1);
				}
			}
			case WindowCreatures.Swine pig -> {
				var variant=pig.variant().value();
				var texture=(baby?variant.babyTexture():variant.modelAndTexture().asset()).texturePath();
				var state=new LivingEntityRenderState();
				if (baby) emit(a,scratch,state,texture,ModelLayers.PIG_BABY,BabyPigModel::new,-1);
				else switch (variant.modelAndTexture().model()) {
					case NORMAL -> emit(a,scratch,state,texture,ModelLayers.PIG,PigModel::new,-1);
					case COLD -> emit(a,scratch,state,texture,ModelLayers.COLD_PIG,ColdPigModel::new,-1);
				}
			}
			case WindowCreatures.Poultry bird -> {
				var variant=bird.variant().value();
				var texture=(baby?variant.babyTexture():variant.modelAndTexture().asset()).texturePath();
				var state=new ChickenRenderState();
				if (baby) emit(a,scratch,state,texture,ModelLayers.CHICKEN_BABY,BabyChickenModel::new,-1);
				else switch (variant.modelAndTexture().model()) {
					case NORMAL -> emit(a,scratch,state,texture,ModelLayers.CHICKEN,AdultChickenModel::new,-1);
					case COLD -> emit(a,scratch,state,texture,ModelLayers.COLD_CHICKEN,ColdChickenModel::new,-1);
				}
			}
			case WindowCreatures.Fleece sheep -> {
				var state=new SheepRenderState();
				state.woolColor=sheep.color();
				state.isSheared=sheep.sheared();
				if (baby) emit(a,scratch,state,skin("sheep/sheep_baby"),ModelLayers.SHEEP_BABY,BabySheepModel::new,-1);
				else emit(a,scratch,state,skin("sheep/sheep"),ModelLayers.SHEEP,SheepModel::new,-1);
				if (!sheep.sheared()) emit(a,scratch,state,skin("sheep/sheep_wool"+suffix),
					baby?ModelLayers.SHEEP_BABY_WOOL:ModelLayers.SHEEP_WOOL,SheepFurModel::new,sheep.color().getTextureDiffuseColor()|0xff000000);
			}
			case WindowCreatures.Monster m -> {
				switch (m) {
					case CREEPER -> emit(a,scratch,new CreeperRenderState(),skin("creeper/creeper"),ModelLayers.CREEPER,CreeperModel::new,-1);
					case SPIDER -> emit(a,scratch,new LivingEntityRenderState(),skin("spider/spider"),ModelLayers.SPIDER,SpiderModel::new,-1);
					case ZOMBIE -> emit(a,scratch,new ZombieRenderState(),skin("zombie/zombie"+suffix),baby?ModelLayers.ZOMBIE_BABY:ModelLayers.ZOMBIE,ZombieModel::new,-1);
					case SKELETON -> emit(a,scratch,new SkeletonRenderState(),skin("skeleton/skeleton"),ModelLayers.SKELETON,SkeletonModel::new,-1);
				}
			}
		}
	}

	private <S extends LivingEntityRenderState> void emit(WindowScene.Animal a,ByteBufferBuilder scratch,
		S state,Identifier texture,ModelLayerLocation layer,Function<ModelPart,EntityModel<S>> factory,int tint) {
		var type=RenderTypes.entityCutout(texture,false);
		var builder=new BufferBuilder(scratch,type.primitiveTopology(),type.format());
		var model=factory.apply(parts.computeIfAbsent(layer,Minecraft.getInstance().getEntityModels()::bakeLayer));
		if (state instanceof HumanoidRenderState human) human.speedValue=1;
		state.yRot=a.head();
		state.xRot=a.pitch();
		state.walkAnimationPos=a.stride();
		state.walkAnimationSpeed=a.speed();
		state.isBaby=a.baby();
		model.setupAnim(state);
		var pose=new PoseStack();
		pose.translate(a.position().x,a.position().y,a.position().z);
		pose.mulPose(Axis.YP.rotationDegrees(180-a.body()));
		pose.scale(-1,-1,1);
		pose.translate(0,EntityModel.MODEL_Y_OFFSET,0);
		model.renderToBuffer(pose,builder,WindowPass.LIGHT,OverlayTexture.NO_OVERLAY,tint);
		try (var mesh=builder.build()) {
			if (mesh!=null) batches.add(new Batch(type,RenderSystem.getDevice().createBuffer(
				()->"Window animal",GpuBuffer.USAGE_VERTEX,mesh.vertexBuffer()),mesh.drawState().indexCount()));
		}
	}

	@Override public void close() {
		for (var batch:batches) batch.close();
		batches.clear();
	}
}
