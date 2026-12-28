package dev.portablepocketcabin;

import io.netty.buffer.Unpooled;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static dev.portablepocketcabin.WindowScene.*;
import static dev.portablepocketcabin.WindowNetwork.*;

public final class WindowNetworkGameTest {
	@GameTest public void fallbackFollowsPurchasedPaneAcrossRelocation(GameTestHelper h) {
		var server=h.getLevel().getServer();
		// The GameTest server supplies a single level. Project onto its actual blocks.
		var pocket=h.getLevel();
		var id=new CabinWindowState.Identity(CabinWindowState.Wall.REAR,1);
		var windows=CabinWindowState.EMPTY.install(id,0,List.of(new net.minecraft.world.item.ItemStack(Blocks.GLASS)));
		var uuid=UUID.randomUUID();
		var owner=UUID.randomUUID();
		long cell=9702;
		var oldSite=new CabinExterior(pocket.dimension(),BlockPos.ZERO,Direction.EAST);
		var newSite=new CabinExterior(pocket.dimension(),new BlockPos(900,64,900),Direction.NORTH);
		var cabin=new CabinRecord(uuid,owner,cell,CabinLifecycle.DEPLOYED,Optional.of(oldSite),Optional.empty(),
			true,0,false,CabinPalette.DEFAULT,Optional.empty(),false,List.of(),
			new CabinProgression(5,List.of()),CabinUpgradeState.EMPTY.withWindows(windows));
		var pane=openings(cabin).getFirst();
		var ops=pocket.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
		var restored=CabinRecord.CODEC.parse(ops,CabinRecord.CODEC.encodeStart(ops,cabin).getOrThrow()).getOrThrow();
		var moved=new CabinRecord(uuid,owner,cell,CabinLifecycle.DEPLOYED,Optional.of(newSite),Optional.of(oldSite),
			true,1,false,restored.palette(),Optional.empty(),false,List.of(),restored.progression(),restored.upgrades());
		var packed=new CabinRecord(uuid,owner,cell,CabinLifecycle.PACKED,Optional.empty(),Optional.of(newSite),
			true,2,false,moved.palette(),Optional.empty(),false,List.of(),moved.progression(),moved.upgrades());
		check(pane.id()==3 && openings(moved).equals(List.of(pane)) && openings(packed).equals(List.of(pane)),
			"Removing the first pane or moving the cabin must not renumber the second");
		check(moved.upgrades().windows().remove(id,1).refundStacks().getFirst().is(Blocks.GLASS.asItem()),
			"Saved receipt follows the same window");
		var world=new CabinWindowWorld(server,pocket);
		var before=new java.util.HashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
		var inactive=CabinWindows.blocks(cell,5,windows,CabinWindows.Profile.INACTIVE);
		inactive.keySet().forEach(pos->before.put(pos,pocket.getBlockState(pos)));
		try {
			world.applyRelayout(cabin,5);
			CabinWindows.update(pocket,cabin,false);
			// A restored pocket chunk may still have the inactive panes from packing.
			inactive.forEach((pos,block)->pocket.setBlockAndUpdate(pos,block.defaultBlockState()));
			CabinWindows.update(pocket,moved,false);
			var profile=CabinWindows.profile(server,moved);
			check(profile!=CabinWindows.Profile.INACTIVE,"The relocated cabin has an active exterior");
			CabinWindows.blocks(cell,5,windows,profile).forEach((pos,block)->
				check(pocket.getBlockState(pos).is(block),"Same-weather relocation must invalidate the old projection"));
			CabinWindows.update(pocket,packed,false);
			inactive.forEach((pos,block)->check(pocket.getBlockState(pos).is(block),"Packed window must show inactive glass"));
			check(!world.reconcileProjection(packed),"Reload must preserve pane ordering");
		} finally {
			before.forEach(pocket::setBlockAndUpdate);
		}
		h.succeed();
	}

	@GameTest public void visibleCreatures(GameTestHelper h) {
		var poses=new java.util.ArrayList<Animal>();
		for (var type:List.of(EntityTypes.COW,EntityTypes.PIG,EntityTypes.SHEEP,EntityTypes.CHICKEN,
			EntityTypes.ZOMBIE,EntityTypes.CREEPER,EntityTypes.SKELETON,EntityTypes.SPIDER)) {
			var mob=type.create(h.getLevel(),net.minecraft.world.entity.EntitySpawnReason.COMMAND);
			if (mob instanceof net.minecraft.world.entity.animal.sheep.Sheep sheep) {
				sheep.setColor(net.minecraft.world.item.DyeColor.PURPLE);
			}
			var appearance=WindowCreatures.appearance(mob);
			check(appearance!=null,"Missing model for "+type);
			poses.add(new Animal(Vec3.ZERO,appearance,mob.isBaby(),90,0,0,0,1));
			mob.setInvisible(true);
			check(WindowCreatures.appearance(mob)==null,"Invisible mob must not be sent");
		}
		var scene=new Scene(Direction.EAST,List.of(),poses,0,4,0,Weather.CLEAR);
		var packet=wire(h,Frame.CODEC,Frame.between(1,2,null,scene));
		check(scene.equals(packet.apply(null)),"All eight visible mob models survive transfer");
		h.succeed();
	}

	@GameTest public void weatherAndFluids(GameTestHelper h) {
		var terrain=List.of(new Draw(Blocks.WATER.defaultBlockState(),0,-1,-3,63,12),
			new Draw(Blocks.LAVA.defaultBlockState().setValue(net.minecraft.world.level.block.LiquidBlock.LEVEL,3),1,-1,-3,47,15));
		var columns=List.of(new Column(-11,1,-7,false),new Column(11,19,9,true));
		var rain=new Weather(CabinWindows.Profile.THUNDER,columns);
		var wet=new Scene(Direction.NORTH,terrain,List.of(),6,4,0,rain);
		var dry=new Scene(Direction.NORTH,terrain,List.of(),6,4,0,Weather.CLEAR);
		check(wet.equals(wire(h,Frame.CODEC,Frame.between(1,1,null,wet)).apply(null)),"Mixed rain, snow, and fluids");
		var diff=wire(h,Frame.CODEC,Frame.between(1,1,dry,wet));
		check(diff.changed().isEmpty() && diff.apply(dry).equals(wet),"Weather-only change retains terrain");
		var repeat=wire(h,Frame.CODEC,Frame.between(1,1,wet,wet));
		check(repeat.weather()==null && repeat.apply(wet).equals(wet),"Unchanged weather omitted");
		check(wire(h,Frame.CODEC,Frame.between(1,1,wet,dry)).apply(wet).equals(dry),"Clearing weather");
		h.succeed();
	}
	private static void check(boolean ok,String message) {
		if (!ok) throw new AssertionError(message);
	}
	private static <T> T wire(GameTestHelper h,StreamCodec<RegistryFriendlyByteBuf,T> codec,T value) {
		var buf=new RegistryFriendlyByteBuf(Unpooled.buffer(),h.getLevel().registryAccess());
		try {
			codec.encode(buf,value);
			var result=codec.decode(buf);
			check(!buf.isReadable(),"Trailing window data");
			return result;
		} finally { buf.release(); }
	}
	@GameTest public void transfersAndDeltas(GameTestHelper h) {
		var cow=new Cow(EntityTypes.COW,h.getLevel());
		var a=new Animal(new Vec3(.25,1,-2),WindowCreatures.appearance(cow),false,30,10,0,1,1);
		var first=new Draw(Blocks.DIAMOND_BLOCK.defaultBlockState(),-20,-7,11,63,15);
		var last=new Draw(Blocks.OAK_STAIRS.defaultBlockState(),11,9,-20,32,1);
		var middle=new Draw(Blocks.DIRT.defaultBlockState(),0,0,0,12,4);
		var full=new Scene(Direction.WEST,List.of(first,last),List.of(a),6,9,1,Weather.CLEAR);
		var expanded=new Scene(Direction.WEST,List.of(first,middle,last),List.of(a),5,9,1,Weather.CLEAR);
		var live=wire(h,Frame.CODEC,Frame.between(123,1,null,full)).apply(null);
		check(full.equals(live),"Full terrain and cow poses");
		var diff=wire(h,Frame.CODEC,Frame.between(123,1,full,expanded));
		check(diff.changed().size()==1 && expanded.equals(diff.apply(live)),"Insert only changed terrain");
		check(full.equals(wire(h,Frame.CODEC,Frame.between(123,1,expanded,full)).apply(expanded)),"Removal");
		check(wire(h,Frame.CODEC,Frame.between(123,1,full,null)).apply(full)==null,"Clear stale terrain");
		var watch=new Watch(123,7);
		check(wire(h,Watch.CODEC,watch).equals(watch),"Wall subscription");
		h.succeed();
	}
	@GameTest public void allApertures(GameTestHelper h) {
		for (var dir:Direction.Plane.HORIZONTAL) {
			var outer=new CabinExterior(Level.OVERWORLD,BlockPos.ZERO,dir);
			check(facing(outer,0)==dir.getClockWise() && facing(outer,1)==dir.getOpposite()
				&& facing(outer,2)==dir.getCounterClockWise(),"Exterior orientation");
		}
		for (int tier=1;tier<=6;tier++) for (int id=0;id<6;id++) {
			var opening=new Opening(id,new BlockPos(1000,64,-50),tier);
			var layout=new Layout(2,List.of(opening));
			check(wire(h,Layout.CODEC,layout).equals(layout),"Layout packet");
			var side=opening.wall()==1?Direction.EAST:Direction.SOUTH;
			check(opening.contains(opening.lower()) && opening.contains(opening.lower().above(opening.height()-1)
				.relative(side,opening.width()-1)),"Both corners");
			check(!opening.contains(opening.lower().above(opening.height())) &&
				!opening.contains(opening.lower().relative(side,opening.width())) &&
				!opening.contains(opening.lower().relative(opening.outward())),"No neighboring blocks");
		}
		h.succeed();
	}
}
