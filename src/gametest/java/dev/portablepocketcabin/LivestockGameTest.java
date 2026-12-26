package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity.Occupant;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

public final class LivestockGameTest {
	@GameTest public void apiaryHarvestAndStorage(GameTestHelper h) {
		var colony=new Apiary(List.of(1),List.of(Occupant.create(30)),1,1000,0);
		var f=LivestockState.EMPTY.apiary(colony);
		h.assertTrue(colony.harvest(f,store(),false)==null,"Bottling waits for glass");
		h.assertTrue(colony.harvest(f,store(),true)==null,"Comb waits for shears");
		var bottled=colony.harvest(f,store(new ItemStack(Items.GLASS_BOTTLE)),false);
		h.assertTrue(bottled.storage().count(new ItemStack(Items.HONEY_BOTTLE))==1 && bottled.farm().apiary().nectar()==0,"Bottle exactly once");
		var comb=colony.harvest(f,store(new ItemStack(Items.SHEARS)),true);
		h.assertTrue(comb.storage().count(new ItemStack(Items.HONEYCOMB))==3 && comb.storage().stacks().stream()
			.anyMatch(s->s.is(Items.SHEARS) && s.getDamageValue()==1),"Shears wear for comb");
		h.succeed();
	}
	@GameTest public void socialAndPopulationLimits(GameTestHelper h) {
		var player=UUID.randomUUID();
		var p=Pen.EMPTY.upgrade(0).improve().improve().limit(4).keep(2);
		h.assertTrue(p.target()==4 && p.keep()==2,"Independent breeding and retention goals");
		var care=Care.fresh(0).feed(30,0);
		for(int n=0;n<12;n++) care=care.step(n*MINUTE,p.comfort(),true);
		h.assertTrue(care.mood()==85 && care.rate()==125,"Excellent care without personal attention");
		for(int n=12;n<16;n++) {
			care=care.pet(player,n*MINUTE);
			h.assertTrue(care.pet(player,n*MINUTE)==care,"Petting has a cooldown");
			care=care.step(n*MINUTE,p.comfort(),true);
		}
		h.assertTrue(care.mood()==100 && care.rate()==150 && care.friend().orElseThrow().equals(player),"Thriving animals remember caregivers");
		for(int n=0;n<p.cap();n++) p=p.update(UUID.randomUUID(),care);
		h.assertTrue(p.comfort()==25,"Crowding removes space bonus");
		h.assertTrue(!care.happy(21L*MINUTE),"Hunger immediately pauses breeding");
		h.succeed();
	}
	private static CabinStorageState store(ItemStack... items) {
		var automation=CabinAutomationState.EMPTY;
		for(var action:Action.values()) automation=automation.install(action.book());
		return new CabinStorageState(true,1,List.of(items)).withAutomation(automation);
	}
	@GameTest public void roomsAndBooks(GameTestHelper h) {
		var c=KitchenProductionGameTest.kitchen();
		var doors=new HashSet<BlockPos>();
		var chunks=new HashSet<Long>();
		var wing=CabinCorridorLayout.blocks(c.cellIndex(),5,c.palette(),CabinCorridor.WEST);
		for(var k:Kind.values()) {
			var book=BookVendors.Book.valueOf(k.book());
			var b=CabinBookItem.from(new ItemStack(book.item));
			var u=b.reveal(c.upgrades());
			h.assertTrue(b.revealed(u) && u.storage().automation().unlocked().equals(List.of(k.book())),"Only one species revealed");
			var door=LivestockRoom.door(c,k);
			h.assertTrue(doors.add(door) && wing.containsKey(door) && wing.containsKey(door.above()),"Unique wall panel");
			var center=LivestockRoom.center(c,k);
			long chunk=net.minecraft.world.level.ChunkPos.pack(center);
			h.assertTrue(chunks.add(chunk) && chunk==net.minecraft.world.level.ChunkPos.pack(center.offset(7,0,7))
				&& chunk==net.minecraft.world.level.ChunkPos.pack(center.offset(-7,0,-7)),"One chunk per room");
			h.assertTrue(PocketDimension.cellIndexAt(center).orElseThrow()==c.cellIndex(),"Within the same household");
		}
		h.succeed();
	}
	@GameTest public void silageAndReserves(GameTestHelper h) {
		var s=store(new ItemStack(Items.HAY_BLOCK,3),new ItemStack(Items.WHEAT,4),new ItemStack(LivestockFeed.SCRAPS,2));
		var reserve=s.automation().reserves(Map.of(ProductionPolicy.id(new ItemStack(Items.WHEAT)),1));
		h.assertTrue(LivestockFeed.compact(s.withAutomation(reserve))==null,"Reserved wheat blocks sealing");
		h.assertTrue(LivestockFeed.compact(s).stacks().isEmpty(),"Exact 64-point batch");
		h.assertTrue(LivestockFeed.quality(Kind.COW,LivestockFeed.SILAGE)==26 && LivestockFeed.quality(Kind.DUCK,LivestockFeed.SILAGE)==0,"Species-specific feed");
		var growing=Care.fresh(-24000);
		h.assertTrue(growing.step(MINUTE,55,false).age()==-24000,"Hungry babies wait");
		h.assertTrue(growing.feed(30,0).step(MINUTE,55,false).age()==-22800,"Fed babies grow");
		h.succeed();
	}
	@GameTest public void realAnimalsAndStock(GameTestHelper h) {
		var a=h.spawn(EntityTypes.COW,new BlockPos(1,2,1));
		var b=h.spawn(EntityTypes.COW,new BlockPos(2,2,2));
		var p=Pen.EMPTY.upgrade(0).improve().improve().toggle(Action.FEEDING).toggle(Action.COLLECTION);
		p=p.update(a.getUUID(),Care.fresh(0)).update(b.getUUID(),Care.fresh(0));
		var s=store(new ItemStack(LivestockFeed.RICH_HAY,2),new ItemStack(Items.BUCKET,2));
		var w=new Livestock.Work(h.getLevel(),Kind.COW,p,s);
		h.assertTrue(!w.breed(0),"Unhappy pair cannot breed");
		w.advance(5L*MINUTE);
		h.assertTrue(w.storage.count(new ItemStack(Items.MILK_BUCKET))==2 && w.storage.count(new ItemStack(Items.BUCKET))==0,"Two meals and two buckets");
		h.assertTrue(w.pen.average()==75 && w.breed(5L*MINUTE),"Happy pair breeds");
		h.assertTrue(w.pen.residents().size()==3 && !w.breed(5L*MINUTE),"Parents rest");
		var before=w.storage;
		w.advance(5L*MINUTE);
		h.assertTrue(w.storage==before,"No duplicate harvest");
		var farm=LivestockState.EMPTY.pen(Kind.COW,w.pen).silo(99999);
		var ops=h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var state=CabinUpgradeState.EMPTY.withLivestock(farm).withStorage(w.storage);
		var tag=CabinUpgradeState.CODEC.encodeStart(ops,state).getOrThrow();
		h.assertTrue(CabinUpgradeState.CODEC.parse(ops,tag).getOrThrow().livestock().equals(farm),"Herd and silo saved");
		h.succeed();
	}
	@GameTest public void onlyEligibleSurplus(GameTestHelper h) {
		var p=Pen.EMPTY.upgrade(0);
		var a=h.spawn(EntityTypes.SHEEP,new BlockPos(1,2,1));
		var b=h.spawn(EntityTypes.SHEEP,new BlockPos(1,2,2));
		var d=h.spawn(EntityTypes.SHEEP,new BlockPos(2,2,1));
		a.setCustomName(net.minecraft.network.chat.Component.literal("Cloud"));
		d.setColor(DyeColor.LIME);
		p=p.update(a.getUUID(),Care.fresh(0)).update(b.getUUID(),Care.fresh(0).protect()).update(d.getUUID(),Care.fresh(0));
		var w=new Livestock.Work(h.getLevel(),Kind.SHEEP,p,store(new ItemStack(Butchery.CLEAVER)));
		w.slaughter();
		h.assertTrue(a.isAlive() && b.isAlive() && d.isRemoved(),"Named and marked sheep protected");
		w.slaughter();
		h.assertTrue(w.pen.residents().size()==2 && w.storage.stacks().stream().anyMatch(stack->Butchery.state(stack).fleece().orElse(null)==DyeColor.LIME),"Keep pair and fleece");
		h.succeed();
	}
	@GameTest public void beesAndFlowers(GameTestHelper h) {
		var a=Apiary.EMPTY;
		var three=Collections.nCopies(3,Occupant.create(50));
		h.assertTrue(a.add(three,1,1)==null,"Bees need tier two");
		a=a.add(three,2,1);
		h.assertTrue(a.bonus()==0 && a.add(three,2,1)==null,"Flowers required, three per hive");
		a=a.plant(0,1,1).plant(1,1,1);
		h.assertTrue(a.bonus()==5,"Diversity counts unique flowers");
		for(int i=1;i<4;i++) a=a.plant(i,i+1,1).add(three,4,1);
		h.assertTrue(a.bonus()==40 && Apiary.pollinates(Blocks.WHEAT.defaultBlockState()) && !Apiary.pollinates(Blocks.NETHER_WART.defaultBlockState()),"Maximum pollination and Nether exclusion");
		var ops=h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var saved=Apiary.CODEC.parse(ops,Apiary.CODEC.encodeStart(ops,a).getOrThrow()).getOrThrow();
		h.assertTrue(saved.bees().size()==12 && saved.bonus()==40,"Colony persisted");
		h.succeed();
	}
}
