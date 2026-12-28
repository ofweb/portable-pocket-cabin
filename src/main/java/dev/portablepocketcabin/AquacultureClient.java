package dev.portablepocketcabin;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.fish.TropicalFish;
import java.util.*;
import static dev.portablepocketcabin.AquacultureState.Stock;

/** A school is rendered from the synchronized pool counts. Never add catchable duplicate mobs. */
final class AquacultureClient {
	private static final Map<Stock,Entity> models=new EnumMap<>(Stock.class);
	private static EntityType<?> type(Stock stock){
		return switch(stock){
			case SQUID->EntityTypes.SQUID;
			case SALMON,TUNA->EntityTypes.SALMON;
			case TROPICAL->EntityTypes.TROPICAL_FISH;
			case PUFFER->EntityTypes.PUFFERFISH;
			default->EntityTypes.COD;
		};
	}
	static void register(){
		net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->models.clear());
		LevelExtractionEvents.END_EXTRACTION.register(ctx->{
			var mc=Minecraft.getInstance();
			var view=mc.player==null?null:mc.player.getAttached(Aquaculture.VIEW);
			if(view==null || ctx.level().dimension()!=PocketDimension.LEVEL_KEY){models.clear();return;}
			float partial=ctx.deltaTracker().getGameTimeDeltaPartialTick(false);
			double time=(ctx.level().getGameTime()%120000)+partial;
			for(int i=0;i<view.schools().size();i++){
				int data=view.schools().get(i);
				if(data==0)continue;
				var stock=Stock.values()[data/16];
				var center=view.origin().offset(i%2==0?5:17,-2,i<2?4:14);
				if(!ctx.level().isLoaded(center))continue;
				var model=models.get(stock);
				if(model==null || model.level()!=ctx.level()){
					model=type(stock).create(ctx.level(),EntitySpawnReason.COMMAND);
					if(model==null)continue;
					model.setId(-1000-stock.ordinal());
					models.put(stock,model);
				}
				for(int j=0;j<data%16;j++){
					double phase=time*(.013+.001*(j%3))+j*2.4+i;
					double dx=(2.25-.15*(j%4))*Math.cos(phase);
					double dz=(1.35-.13*(j%3))*Math.sin(phase);
					double height=stock==Stock.PRAWN?-.54:.31+.55*Math.sin(phase*1.6+j);
					model.snapTo(center.getX()+.5+dx,center.getY()+height,center.getZ()+.5+dz);
					var state=(LivingEntityRenderState)mc.getEntityRenderDispatcher().extractEntity(model,1);
					state.isInWater=true;
					state.ageInTicks=(float)time+j*7;
					state.bodyRot=(float)Math.toDegrees(Math.atan2(2.25*Math.sin(phase),1.35*Math.cos(phase)));
					state.scale*=switch(stock){case PRAWN->.4f;case ANCHOVY->.55f;case SQUID->.75f;case TUNA->1.25f;default->1f;};
					if(state instanceof SquidRenderState squid)squid.tentacleAngle=.55f+.34f*(float)Math.sin(time*.12+j);
					if(state instanceof TropicalFishRenderState fish){
						var variant=TropicalFish.COMMON_VARIANTS.get(j%TropicalFish.COMMON_VARIANTS.size());
						fish.pattern=variant.pattern();
						fish.baseColor=variant.baseColor().getTextureDiffuseColor();
						fish.patternColor=variant.patternColor().getTextureDiffuseColor();
					}
					ctx.levelState().entityRenderStates.add(state);
				}
			}
		});
	}
}
