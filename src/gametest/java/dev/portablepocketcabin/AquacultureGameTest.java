package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.*;
import java.util.*;
import static dev.portablepocketcabin.AquacultureState.*;

public final class AquacultureGameTest {
	@GameTest
	public void populationsAndBedsRoundTrip(GameTestHelper h){
		var codec=LivestockState.CODEC;
		var old=codec.encodeStart(NbtOps.INSTANCE,LivestockState.EMPTY).getOrThrow();
		h.assertTrue(!codec.parse(NbtOps.INSTANCE,old).getOrThrow().aquaculture().installed(),"Older homes remain empty");
		for(var stock:Stock.values())for(var bed:Bed.values()){
			if(stock==Stock.NONE || bed==Bed.NONE)continue;
			var w=new Work(Pool.EMPTY,new CabinStorageState(true,1,List.of(new ItemStack(stock.item,2),new ItemStack(bed.item))));
			h.assertTrue(w.school(stock) && w.seed(bed) && w.storage.stacks().isEmpty(),"Exact debit "+stock+" "+bed);
			var farm=LivestockState.EMPTY.aquaculture(built(42).replace(1,w.result()));
			var tag=codec.encodeStart(NbtOps.INSTANCE,farm).getOrThrow();
			h.assertTrue(codec.parse(NbtOps.INSTANCE,tag).getOrThrow().equals(farm),"Persistence "+stock+" "+bed);
			h.assertTrue(!w.harvest() && !w.breed() && w.withdrawSchool() && w.uproot() && !w.uproot(),"No duplicate harvest");
			h.assertTrue(w.storage.count(new ItemStack(stock.item))==2 && w.storage.count(new ItemStack(bed.item))==1,"Return starters");
		}
		h.succeed();
	}

	@GameTest
	public void catchupMatchesLiveWork(GameTestHelper h){
		var auto=CabinAutomationState.EMPTY;
		for(var m:Mode.values())auto=auto.install(m.book);
		var s=new CabinStorageState(true,1,List.of(new ItemStack(Aquaculture.FEED,5),new ItemStack(Items.CHARCOAL))).withAutomation(auto);
		var hall=built(0).replace(0,new Pool(Stock.SALMON,2,Bed.MUSSELS,0,100,0,0,0,2,31));
		var goal=72*MINUTE;
		var batch=hall.advance(s,goal);
		h.assertTrue(batch.state().cursor()==32*MINUTE,"Bounded catchup");
		for(int n=0;n<2;n++)batch=batch.state().advance(batch.storage(),goal);
		var live=new Change(hall,s);
		for(int n=1;n<=72;n++)live=live.state().advance(live.storage(),n*MINUTE);
		h.assertTrue(live.state().equals(batch.state()) && batch.state().pools().getFirst().count()==2,"Keep breeding pair");
		for(var item:List.of(Items.SALMON,Bed.MUSSELS.item,Items.CHARCOAL,Aquaculture.FEED))
			h.assertTrue(live.storage().count(new ItemStack(item))==batch.storage().count(new ItemStack(item)),"Catchup "+item);
		h.assertTrue(batch.storage().count(new ItemStack(Items.SALMON))==7 && batch.storage().count(new ItemStack(Bed.MUSSELS.item))==14,"Balanced yields");
		h.assertTrue(batch.storage().count(new ItemStack(Items.CHARCOAL))==0,"Filter paid");
		h.succeed();
	}

	@GameTest
	public void fullStorageAndProtectedInputs(GameTestHelper h){
		var full=new CabinStorageState(true,1,Collections.nCopies(54,new ItemStack(Items.STONE,64)));
		var p=new Pool(Stock.COD,3,Bed.KELP,5,100,0,0,0,2,31);
		var w=new Work(p,full);
		h.assertTrue(!w.harvest() && !w.gather() && !w.withdrawSchool() && !w.uproot() && w.result().equals(p),"Full store retains everything");
		var food=new CabinStorageState(true,1,List.of(new ItemStack(Items.DRIED_KELP)));
		w.storage=food;
		w.step();
		h.assertTrue(w.meal==0 && w.count==3 && w.growth==5,"No book, no automation");
		w.storage=food.withAutomation(CabinAutomationState.EMPTY.reserves(Map.of(BuiltInRegistries.ITEM.getKey(Items.DRIED_KELP),1)));
		h.assertTrue(!w.feed(),"Reserve protected");
		w.storage=food;
		h.assertTrue(w.feed() && !w.feed(),"One meal");
		for(int i=0;i<200;i++)w.step();
		h.assertTrue(w.count==3 && !w.breed(),"No starvation losses or hungry breeding");
		h.succeed();
	}
}
