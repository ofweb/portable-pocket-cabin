package dev.portablepocketcabin;

import net.fabricmc.fabric.api.attachment.v1.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

final class Aquaculture {
	static final Item FEED=Butchery.item("fish_feed",new Item.Properties());

	// Only players actually in the hall need the four population counts.
	record View(BlockPos origin,List<Integer> schools){}
	static final AttachmentType<View> VIEW=AttachmentRegistry.<View>builder().syncWith(StreamCodec.composite(
		BlockPos.STREAM_CODEC,View::origin,ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(4)),View::schools,View::new
	),AttachmentSyncPredicate.targetOnly()).buildAndRegister(PortablePocketCabin.id("aquatic_view"));

	static void register(){
		AquacultureBedBlock.register();
		AquacultureMenu.register();
		UseBlockCallback.EVENT.register((user,world,hand,hit)->{
			if(!(user instanceof ServerPlayer player) || world.dimension()!=PocketDimension.LEVEL_KEY
				|| !world.getBlockState(hit.getBlockPos()).is(Blocks.CARTOGRAPHY_TABLE))return InteractionResult.PASS;
			var c=CabinRegistry.get(player.level().getServer()).findByCell(PocketDimension.cellIndexAt(hit.getBlockPos()).orElse(-1)).orElse(null);
			if(c==null || !AquacultureRoom.installed(c))return InteractionResult.PASS;
			for(int i=0;i<4;i++)if(AquacultureRoom.control(c,i).equals(hit.getBlockPos()))
				return AquacultureMenu.open(player,c.uuid(),i)?InteractionResult.SUCCESS_SERVER:InteractionResult.FAIL;
			return InteractionResult.PASS;
		});
		ServerTickEvents.END_SERVER_TICK.register(server->{
			if(server.getTickCount()%20!=0)return;
			var level=server.getLevel(PocketDimension.LEVEL_KEY);
			if(level==null)return;
			var registry=CabinRegistry.get(server);
			for(var c:registry.cabins()){
				if(!AquacultureRoom.installed(c) || !CabinAutomation.ready(server,c))continue;
				var farm=c.upgrades().livestock();
				var state=farm.aquaculture();
				long now=Livestock.clock(level);
				if(now-state.cursor()>=AquacultureState.MINUTE){
					var change=state.advance(c.upgrades().storage(),now);
					state=change.state();
					registry.updateUpgradeState(c.uuid(),c.upgrades().withStorage(change.storage()).withLivestock(farm.aquaculture(state)));
				}
				if(server.getTickCount()%100==0)display(level,c,state);
			}
			for(var player:server.getPlayerList().getPlayers()){
				View view=null;
				if(player.level()==level){
					var c=registry.findByCell(PocketDimension.cellIndexAt(player.blockPosition()).orElse(-1)).orElse(null);
					if(c!=null && CabinSimulation.shouldSimulate(c) && AquacultureRoom.installed(c) && AquacultureRoom.inside(c,player.blockPosition())){
						var state=c.upgrades().livestock().aquaculture();
						view=new View(AquacultureRoom.origin(c),state.pools().stream()
							.map(p->p.stock().ordinal()*16+p.count()).toList());
					}
				}
				if(!Objects.equals(view,player.getAttached(VIEW))){
					if(view==null)player.removeAttached(VIEW);
					else player.setAttached(VIEW,view);
				}
			}
		});
	}
	static void display(ServerLevel level,CabinRecord c,AquacultureState state){
		CabinCorridors.applyWorldEffect(()->{
			for(int i=0;i<4;i++){
				var pool=state.pools().get(i);
				var start=AquacultureRoom.pool(c,i);
				for(int j=0;j<12;j++){
					var pos=start.offset((j%4)*2,0,j/4*2);
					if(!level.isLoaded(pos))continue;
					var old=level.getBlockState(pos);
					if(!old.is(Blocks.WATER) && !old.is(AquacultureBedBlock.BED))continue;
					var next=AquacultureBedBlock.stage(pool);
					if(old!=next)level.setBlock(pos,next,2);
				}
			}
		});
	}
}
