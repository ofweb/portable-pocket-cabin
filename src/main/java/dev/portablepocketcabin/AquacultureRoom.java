package dev.portablepocketcabin;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

import java.util.List;
import java.util.Set;

import static dev.portablepocketcabin.CabinCorridorSnapshot.FLAGS;

/** An independent hall in four ticketed chunks. Only its west corridor portal moves during expansion. */
final class AquacultureRoom {
	private static final List<AlchemicalGarden.Cost> COST = List.of(
		new AlchemicalGarden.Cost(Items.OAK_PLANKS,64),
		new AlchemicalGarden.Cost(Items.GLASS,64),
		new AlchemicalGarden.Cost(Items.PRISMARINE,16));

	static boolean installed(CabinRecord c) { return c.upgrades().livestock().aquaculture().installed(); }
	static BlockPos origin(CabinRecord c) { return PocketDimension.cellCenter(c.cellIndex()).offset(128,1,64); }
	static BlockPos pool(CabinRecord c,int i) { return origin(c).offset(i%2==0?2:14,-3,i<2?2:12); }
	static BlockPos control(CabinRecord c,int i) { return origin(c).offset(i%2==0?5:17,0,i<2?1:17); }
	static BlockPos door(CabinRecord c) {
		return PocketDimension.cellCenter(c.cellIndex()).offset(-c.progression().generalSize()/2-36,1,2);
	}
	static BlockPos exit(CabinRecord c) { return origin(c).offset(11,0,26); }

	static boolean inside(CabinRecord c,BlockPos pos) {
		if(!installed(c)) return false;
		var d=pos.subtract(origin(c));
		return d.getX()>=0 && d.getX()<=22 && d.getY()>=-5 && d.getY()<=7 && d.getZ()>=0 && d.getZ()<=26;
	}

	static void chunks(CabinRecord c,Set<ChunkPos> chunks) {
		if(!installed(c)) return;
		for(int x:new int[]{0,22})for(int z:new int[]{0,26}) {
			var p=origin(c).offset(x,0,z);
			chunks.add(ChunkPos.containing(p));
		}
	}

	private static CabinRecord cabinAt(ServerLevel level,BlockPos pos) {
		if(level.dimension()!=PocketDimension.LEVEL_KEY) return null;
		return CabinRegistry.get(level.getServer()).findByCell(PocketDimension.cellIndexAt(pos).orElse(-1L)).orElse(null);
	}

	static void register() {
		// Managed pools are reservoirs for the simulation. Block direct harvesting and fluid extraction.
		UseBlockCallback.EVENT.register((player,world,hand,hit)->{
			if(!(world instanceof ServerLevel level)) return InteractionResult.PASS;
			var pos=hit.getBlockPos();
			var c=cabinAt(level,pos);
			if(c==null || !inside(c,pos)) return InteractionResult.PASS;
			var state=level.getBlockState(pos);
			if(state.is(ArboretumBlocks.AQUACULTURE_DOOR) || state.is(CabinFurniture.BENCH)) return InteractionResult.PASS;
			return InteractionResult.FAIL;
		});
		UseItemCallback.EVENT.register((player,world,hand)->{
			var stack=player.getItemInHand(hand);
			if(!(world instanceof ServerLevel level) || !(stack.getItem() instanceof BucketItem || stack.is(Items.GLASS_BOTTLE)
				|| stack.is(Items.FISHING_ROD)))
				return InteractionResult.PASS;
			var c=cabinAt(level,player.blockPosition());
			return c!=null && inside(c,player.blockPosition())?InteractionResult.FAIL:InteractionResult.PASS;
		});
		ServerTickEvents.END_SERVER_TICK.register(server->{
			if(server.getTickCount()%100!=0) return;
			var level=server.getLevel(PocketDimension.LEVEL_KEY);
			if(level==null) return;
			for(var c:CabinRegistry.get(server).cabins()) {
				if(installed(c) && CabinSimulation.shouldSimulate(c) && !CabinCorridors.hasPending(server,c.uuid()))
					recover(level,c);
			}
		});
	}

	private static boolean warn(ServerPlayer user,String message) {
		Livestock.tell(user,message);
		return false;
	}

	static boolean install(ServerPlayer actor,CabinRecord requested) {
		var level=actor.level();
		var registry=CabinRegistry.get(level.getServer());
		var c=registry.find(requested.uuid()).orElse(null);
		if(c==null || !c.owner().equals(actor.getUUID()) || !Livestock.allowed(actor,c))
			return warn(actor,"Only the owner can build while the cabin and storage are available.");
		if(installed(c)) return warn(actor,"Aquaculture Hall already installed.");
		if(c.progression().generalSize()<5) return warn(actor,"Expand the cabin to 5x5 first.");
		var storage=c.upgrades().storage();
		if(!storage.automation().unlocked().contains("AQUACULTURE")) return warn(actor,"Install the Aquaculture Book first.");
		var paid=AlchemicalGarden.pay(storage,COST);
		if(paid==null) return warn(actor,"Need 64 oak planks, 64 glass and 16 prismarine in available storage.");
		var min=origin(c).below(5);
		var max=origin(c).offset(22,7,26);
		if(!level.getWorldBorder().isWithinBounds(min) || !level.getWorldBorder().isWithinBounds(max))
			return warn(actor,"Aquaculture Hall outside the world border.");
		for(var pos:BlockPos.betweenClosed(min,max))
			if(!level.getBlockState(pos).isAir()) return warn(actor,"Aquaculture Hall obstructed at "+pos.toShortString());
		if(c.progression().corridors().contains(CabinCorridor.WEST)) {
			var shell=CabinCorridorLayout.blocks(c.cellIndex(),c.progression().generalSize(),c.palette(),CabinCorridor.WEST);
			for(int y=0;y<3;y++) {
				var pos=door(c).above(y);
				if(!level.getBlockState(pos).equals(shell.get(pos))) return warn(actor,"Aquaculture doorway obstructed.");
			}
		}
		if(!CabinCorridors.installForRoom(level,c.uuid(),actor.getUUID(),CabinCorridor.WEST).success())
			return warn(actor,"West corridor unavailable.");
		c=registry.find(c.uuid()).orElseThrow();
		var farm=c.upgrades().livestock().aquaculture(AquacultureState.built(Livestock.clock(level)));
		var next=registry.updateUpgradeState(c.uuid(),c.upgrades().withStorage(paid).withLivestock(farm));
		// Persist the debit and installation together before writing chunks. Recovery never charges twice.
		CabinRegistry.flush(level.getServer());
		build(level,next);
		CabinSimulation.sync(level.getServer());
		Livestock.tell(actor,"Aquaculture Hall built. Look for the sea lantern at the west corridor bend.");
		return true;
	}

	private static void portal(ServerLevel level,BlockPos pos) {
		var lower=ArboretumBlocks.AQUACULTURE_DOOR.defaultBlockState().setValue(DoorBlock.FACING,Direction.SOUTH);
		level.setBlock(pos,lower,FLAGS);
		level.setBlock(pos.above(),lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),FLAGS);
		level.setBlock(pos.above(2),Blocks.SEA_LANTERN.defaultBlockState(),FLAGS);
	}

	private static void build(ServerLevel level,CabinRecord c) {
		CabinCorridors.applyWorldEffect(()->{
			new AquacultureHall(level,c).build();
			portal(level,exit(c));
			portal(level,door(c));
		});
	}

	private static void recover(ServerLevel level,CabinRecord c) {
		// Check a roof beam in each chunk, including chunks which contain neither portal.
		if(!level.isLoaded(door(c))) return;
		boolean complete=true;
		for(int x:new int[]{0,22})for(int z:new int[]{0,26}) {
			var pos=origin(c).offset(x,7,z);
			if(!level.isLoaded(pos)) return;
			if(!level.getBlockState(pos).is(Blocks.DARK_OAK_PLANKS)) complete=false;
		}
		if(!complete) build(level,c);
		else for(var pos:List.of(door(c),exit(c))) {
			if(!level.getBlockState(pos).is(ArboretumBlocks.AQUACULTURE_DOOR)
				|| !level.getBlockState(pos.above()).is(ArboretumBlocks.AQUACULTURE_DOOR))
				CabinCorridors.applyWorldEffect(()->portal(level,pos));
		}
	}

	static InteractionResult use(ServerPlayer user,BlockPos pos) {
		var level=user.level();
		var c=cabinAt(level,pos);
		if(c==null || !installed(c) || !CabinSimulation.shouldSimulate(c) || CabinCorridors.hasPending(level.getServer(),c.uuid())
			|| user.isPassenger() || !user.isAlive() || !user.blockPosition().closerThan(pos,8)
			|| !level.getBlockState(pos).is(ArboretumBlocks.AQUACULTURE_DOOR)) return InteractionResult.FAIL;
		boolean entering=pos.equals(door(c));
		if(!entering && !pos.equals(exit(c))) return InteractionResult.FAIL;
		var landing=entering?exit(c).north(2):door(c).north();
		var destination=SafeDestinationResolver.resolveExact(level,landing,user).filter(d->d.feet().equals(landing));
		if(!entering && destination.isEmpty())
			destination=SafeDestinationResolver.search(level,PocketDimension.cellCenter(c.cellIndex()).above(),user)
				.filter(d->PocketDimension.isWithinUsable(c.cellIndex(),c.progression().generalSize(),d.feet()));
		if(destination.isEmpty() || !destination.get().teleport(user,Direction.NORTH.toYRot())) {
			warn(user,"Clear the aquaculture doorway before travelling.");
			return InteractionResult.FAIL;
		}
		if(entering && user.getUUID().equals(c.owner())) {
			var data=HouseCats.get(level.getServer());
			var home=data.homes.get(c.uuid());
			var goal=home==null?null:data.active.get(home.cat());
			if(goal!=null) goal.watchFish(c);
		}
		return InteractionResult.SUCCESS_SERVER;
	}
}
