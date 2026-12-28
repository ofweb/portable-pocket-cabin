package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.*;
import java.util.*;
import static dev.portablepocketcabin.LivestockState.*;

public final class RoomAutomationGameTest {
	@GameTest
	public void packedCabinNeverRunsGardenActions(GameTestHelper h) {
		var c=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),804,CabinLifecycle.PACKED);
		var server=h.getLevel().getServer();
		for(var action:List.of("harvest","replant","grove")) {
			h.assertTrue(GardenJobs.scan(server,c,action,false)==GardenJobs.Status.INACTIVE,"Explain packed "+action);
			h.assertTrue(!GardenJobs.work(server,c,action),"No packed work for "+action);
		}
		h.succeed();
	}

	@GameTest
	public void livestockLimitsAreIndependentAndReplaySafe(GameTestHelper h) {
		var chicken=h.spawn(EntityTypes.CHICKEN,new BlockPos(1,2,1));
		var care=new Care(85,30,30L*MINUTE,0,Optional.empty(),0,false,500,0);
		var pen=Pen.EMPTY.upgrade(0).toggle(Action.COLLECTION).update(chicken.getUUID(),care);
		var books=CabinAutomationState.EMPTY.install(Action.COLLECTION.book()).install(Action.FEEDING.book());
		var full=new CabinStorageState(true,1,Collections.nCopies(54,new ItemStack(Items.STONE,64))).withAutomation(books);
		var job=new Livestock.Work(h.getLevel(),Kind.CHICKEN,pen,full);
		h.assertTrue(job.status(Action.COLLECTION,0,false).contains("storage space")
			&& job.status(Action.FEEDING,0,false).equals("Disabled"),"Only the enabled action waits for storage");
		job.advance(MINUTE,false);
		h.assertTrue(job.storage==full && job.pen.residents().get(chicken.getUUID()).product()>=500,"Full storage preserves the egg");
		job.storage=full.withdraw(new ItemStack(Items.STONE),64).state();
		h.assertTrue(job.status(Action.COLLECTION,MINUTE,false).startsWith("Ready")
			&& job.storage.used()==53,"Read-only preview leaves the output slot free");
		job.advance(2L*MINUTE,false);
		var ops=h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored=Pen.CODEC.parse(ops,Pen.CODEC.encodeStart(ops,job.pen).getOrThrow()).getOrThrow();
		var reload=new Livestock.Work(h.getLevel(),Kind.CHICKEN,restored,job.storage);
		reload.advance(2L*MINUTE,false);
		h.assertTrue(reload.storage.count(new ItemStack(Items.EGG))==1,"Reload cannot collect twice");
		reload.advance(42L*MINUTE,false);
		h.assertTrue(reload.pen.cursor()==14L*MINUTE && reload.status(Action.COLLECTION,42L*MINUTE,false).contains("Catching up"),
			"Limit catch-up to twelve minutes per pass");
		h.succeed();
	}

	@GameTest
	public void surplusNeedsKitchenAndFeedRespectsReserves(GameTestHelper h) {
		var pen=Pen.EMPTY.upgrade(0).toggle(Action.SURPLUS).toggle(Action.FEEDING);
		for(int i=1;i<=3;i++) pen=pen.update(h.spawn(EntityTypes.COW,new BlockPos(1+i%2,2,1+i/2)).getUUID(),Care.fresh(0));
		var wheat=new ItemStack(Items.WHEAT);
		var books=CabinAutomationState.EMPTY.install(Action.FEEDING.book()).install(Action.SURPLUS.book())
			.reserves(Map.of(ProductionPolicy.id(wheat),1));
		var storage=new CabinStorageState(true,1,List.of(wheat,new ItemStack(Butchery.CLEAVER))).withAutomation(books);
		var job=new Livestock.Work(h.getLevel(),Kind.COW,pen,storage);
		h.assertTrue(job.status(Action.FEEDING,0,false).contains("unreserved") && job.status(Action.SURPLUS,0,false).contains("kitchen"),
			"Each action explains its own blocker");
		job.advance(MINUTE,false);
		h.assertTrue(job.pen.residents().size()==3 && job.storage==storage,"No kitchen means no automatic slaughter");
		job.advance(2L*MINUTE,true);
		h.assertTrue(job.pen.residents().size()==2 && job.storage.count(wheat)==1
			&& job.status(Action.SURPLUS,2L*MINUTE,true).contains("retention"),"Keep two adults and protect reserved wheat");
		h.succeed();
	}
}
