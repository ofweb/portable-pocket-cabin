package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

import static dev.portablepocketcabin.CabinAutomationState.Profile;
import static dev.portablepocketcabin.GearPlans.*;
import static dev.portablepocketcabin.ProductionPolicy.*;

public final class GearGameTest {
	private static Identifier key(String name) { return Identifier.withDefaultNamespace(name); }
	private static List<ItemStack> slots() { return new ArrayList<>(Collections.nCopies(41,ItemStack.EMPTY)); }
	private static CabinStorageState store(ItemStack... stacks) { return new CabinStorageState(true,1,List.of(stacks)); }
	private static CabinRecord cabin(int cell,CabinStorageState storage,CabinEnchantingState library) {
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),cell,CabinLifecycle.PACKED);
		return CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage).withEnchanting(library)
			.withCrafting(new CabinCraftingState(true,1)));
	}
	private static CabinRecord with(CabinRecord c,CabinStorageState s) {
		return CabinRegistry.copyUpgrades(c,c.upgrades().withStorage(s));
	}
	private static Template mining() {
		return new Template(0,key("diamond_pickaxe"),Map.of(key("efficiency"),5,key("fortune"),3,
			key("unbreaking"),3,key("mending"),1),DEMAND,1,2);
	}
	private static CabinAutomationState state(Template template) {
		return CabinAutomationState.EMPTY.install(ROOM).policy(ProductionPolicy.EMPTY.gear(new GearPlans(1,false,List.of(template))));
	}

	@GameTest
	public void distinctBooksAndSeparateUpgrades(GameTestHelper h) {
		var stock=store(new ItemStack(Items.AMETHYST_SHARD,62),new ItemStack(Items.IRON_INGOT,8));
		var c=cabin(706,stock,new CabinEnchantingState(true,1,Map.of()));
		var repair=CabinBookItem.from(new ItemStack(CabinItems.REPAIR_AUTOMATION_BOOK));
		var enchanting=CabinBookItem.from(new ItemStack(CabinItems.ENCHANT_AUTOMATION_BOOK));
		h.assertTrue(!repair.revealed(c.upgrades()) && !enchanting.revealed(c.upgrades())
			&& GearPlans.purchase(stock,false)==null && GearPlans.purchase(stock,true)==null,"Both capabilities require their own book");
		var u=repair.reveal(c.upgrades());
		h.assertTrue(!enchanting.revealed(u) && GearPlans.purchase(u.storage(),false)==null,"Repair book does not grant templates");
		var repaired=GearPlans.purchase(u.storage(),true);
		h.assertTrue(repaired.automation().policy().gear().repair() && repaired.count(new ItemStack(Items.IRON_INGOT))==0
			&& GearPlans.purchase(repaired,true)==null,"Repair upgrade independent of template slots");
		var unlocked=enchanting.reveal(u.withStorage(repaired)).storage();
		for (int tier=1;tier<=5;tier++) {
			unlocked=GearPlans.purchase(unlocked,false);
			h.assertTrue(unlocked.automation().policy().gear().slots()==1<<tier,"Purchase the next slot tier");
		}
		h.assertTrue(unlocked.stacks().isEmpty() && GearPlans.purchase(unlocked,false)==null,"Cap at 32 paid slots");
		h.succeed();
	}

	@GameTest
	public void equipmentChecksKnowledgeCostAndRoom(GameTestHelper h) {
		var t=mining();
		var level=h.getLevel();
		var library=new CabinEnchantingState(true,5,t.levels());
		var result=t.result(library,level.registryAccess());
		h.assertTrue(t.shards()==24 && t.ticks()==2400 && result.isEnchanted(),"Highest levels first, 24 shards and two minutes");
		h.assertTrue(t.result(new CabinEnchantingState(true,4,t.levels()),level.registryAccess()).isEmpty()
			&& t.result(new CabinEnchantingState(true,5,Map.of()),level.registryAccess()).isEmpty(),"Check tier and knowledge");
		var conflict=new Template(0,t.base(),Map.of(key("silk_touch"),1,key("fortune"),1),DEMAND,1,2);
		h.assertTrue(conflict.result(library.learn(key("silk_touch"),1),level.registryAccess()).isEmpty(),"Reject incompatible enchantments");
		var storage=store(t.plain(),new ItemStack(Items.AMETHYST_SHARD,24),new ItemStack(Items.LAPIS_LAZULI,48))
			.withAutomation(state(t).jobs(List.of(t.order(1,false))));
		var cabin=cabin(707,storage,library);
		var pos=CabinEnchantmentLibrary.table(cabin);
		var before=level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
			h.assertTrue(ProductionQueue.advance(level,cabin,20)==storage,"Require the actual room table");
			level.setBlockAndUpdate(pos,Blocks.ENCHANTING_TABLE.defaultBlockState());
			var locked=storage.withAutomation(storage.automation().reserves(Map.of(key("lapis_lazuli"),1)));
			h.assertTrue(ProductionQueue.advance(level,with(cabin,locked),20)==locked,"Do not spend reserved lapis");
			var partial=ProductionQueue.advance(level,cabin,2380);
			h.assertTrue(GearProduction.active(level,with(cabin,partial))!=null && partial.count(t.plain())==1,"Running preview without consuming the base twice");
			var finished=ProductionQueue.advance(level,with(cabin,partial),20);
			h.assertTrue(finished.automation().jobs().isEmpty() && finished.stacks().size()==1 && finished.count(result)==1,
				"Produce one item and deduct the exact manual price");
		} finally { level.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest
	public void ownerOrderSurvivesPackingAndCompetingWithdrawal(GameTestHelper h) {
		var level=h.getLevel();
		var access=level.registryAccess();
		var ops=access.createSerializationContext(NbtOps.INSTANCE);
		var registry=new CabinRegistry();
		var owner=UUID.randomUUID();
		var resident=UUID.randomUUID();
		var id=registry.create(owner).uuid();
		var site=new CabinExterior(Level.OVERWORLD,new BlockPos(8,72,8),Direction.SOUTH);
		registry.beginDeployment(id,owner,site);
		registry.markInteriorGenerated(id);
		registry.finishDeployment(id);
		var home=registry.addResident(id,owner,resident);
		var template=mining();
		var library=new CabinEnchantingState(true,5,template.levels());
		var result=template.result(library,access);
		var shards=new ItemStack(Items.AMETHYST_SHARD,24);
		var lapis=new ItemStack(Items.LAPIS_LAZULI,48);
		var storage=store(template.plain(),shards,lapis).withAutomation(state(template));
		var c=registry.updateUpgradeState(id,home.upgrades().withEnchanting(library).withStorage(storage));
		h.assertTrue(GearPlans.request(c,resident,0,1,access,1)==null
			&& GearPlans.request(c,UUID.randomUUID(),0,1,access,1)==null
			&& GearPlans.request(c,owner,0,65,access,1)==null
			&& GearPlans.request(c,owner,1,1,access,1)==null,"Reject residents, guests, oversized orders and empty slots");
		var ordered=GearPlans.request(c,owner,0,1,access,1);
		h.assertTrue(ordered!=null && GearPlans.request(with(c,ordered),owner,0,1,access,1)==null,
			"Only one order may run for each slot");
		var pos=CabinEnchantmentLibrary.table(c);
		var before=level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(pos,Blocks.ENCHANTING_TABLE.defaultBlockState());
			var partial=ProductionQueue.advance(level,with(c,ordered),template.ticks()-20);
			var withdrawal=partial.withdraw(lapis,1);
			registry.updateUpgradeState(id,c.upgrades().withStorage(withdrawal.state()));
			registry.beginPacking(id,owner);
			var packed=registry.finishPacking(id);
			h.assertTrue(GearPlans.request(packed,owner,0,1,access,2)==null,"Packed cabins reject requests");
			var loaded=CabinRegistry.CODEC.parse(ops,CabinRegistry.CODEC.encodeStart(ops,registry).getOrThrow()).getOrThrow();
			loaded.markExteriorCleanupComplete(id);
			loaded.resolveDeploymentItemDelivery(id);
			loaded.beginDeployment(id,owner,site);
			var reopened=loaded.finishDeployment(id);
			var blocked=ProductionQueue.advance(level,reopened,20);
			h.assertTrue(blocked.count(template.plain())==1 && blocked.count(shards)==24 && blocked.count(lapis)==47
				&& blocked.count(result)==0 && blocked.automation().jobs().getFirst().elapsed()==template.ticks()-20,
				"Recheck withdrawn lapis at completion without partial payment or lost progress");
			var paid=blocked.deposit(withdrawal.moved(),1).state();
			var done=ProductionQueue.advance(level,with(reopened,paid),20);
			loaded.updateUpgradeState(id,reopened.upgrades().withStorage(done));
			var saved=CabinRegistry.CODEC.parse(ops,CabinRegistry.CODEC.encodeStart(ops,loaded).getOrThrow()).getOrThrow();
			var again=ProductionQueue.advance(level,saved.find(id).orElseThrow(),template.ticks());
			h.assertTrue(again.automation().jobs().isEmpty() && again.stacks().size()==1 && again.count(result)==1,
				"One exact payment and one enchanted pickaxe across both reloads");
		} finally { level.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest
	public void stockCraftsBaseGearAndOnlyCountsCorrectEnchants(GameTestHelper h) {
		var t=new Template(0,key("diamond_pickaxe"),Map.of(key("efficiency"),1),STOCK,1,2);
		var library=new CabinEnchantingState(true,1,t.levels());
		var level=h.getLevel();
		var result=t.result(library,level.registryAccess());
		var st=state(t).install("craft");
		var materials=store(new ItemStack(Items.DIAMOND,6),new ItemStack(Items.STICK,4),
			new ItemStack(Items.AMETHYST_SHARD,2),new ItemStack(Items.LAPIS_LAZULI,4)).withAutomation(st);
		var c=cabin(708,materials,library);
		var pos=CabinEnchantmentLibrary.table(c);
		var craft=CabinCrafting.stations(c,1).keySet().iterator().next();
		var before=level.getBlockState(pos);
		var beforeCraft=level.getBlockState(craft);
		try {
			level.setBlockAndUpdate(pos,Blocks.ENCHANTING_TABLE.defaultBlockState());
			level.setBlockAndUpdate(craft,Blocks.CRAFTING_TABLE.defaultBlockState());
			h.assertTrue(GearProduction.plan(level,c,materials,t).status()==ProductionQueue.Status.INPUT,"Unlearned pickaxe blocked");
			var enabled=materials.withAutomation(st.policy(st.policy().recipe(t.base(),new Rule(t.base()))));
			var underway=ProductionQueue.catchUp(level,with(c,enabled),20);
			var complete=ProductionQueue.catchUp(level,with(c,underway),600);
			h.assertTrue(complete.count(result)==2 && complete.stacks().size()==2 && complete.automation().jobs().isEmpty(),
				"Catch up two craft and two enchant operations");
			var one=complete.withdraw(result,1).state();
			h.assertTrue(ProductionQueue.catchUp(level,with(c,one),620)==one,"Stock at minimum does not trigger a refill");
		} finally { level.setBlockAndUpdate(pos,before); level.setBlockAndUpdate(craft,beforeCraft); }
		h.succeed();
	}

	@GameTest
	public void matchingLoadoutOrdersOnce(GameTestHelper h) {
		var t=mining();
		var library=new CabinEnchantingState(true,5,t.levels());
		var level=h.getLevel();
		var target=slots();
		target.set(0,t.result(library,level.registryAccess()));
		var player=UUID.randomUUID();
		var st=state(t).installLoadoutBook().save(new Profile(player,true,target,List.of()));
		var storage=store().withAutomation(st);
		var c=cabin(709,storage,library);
		var first=CabinLoadouts.plan(storage,slots(),player,Set.of(),level,c);
		var again=CabinLoadouts.plan(first.storage(),slots(),player,Set.of(),level,with(c,first.storage()));
		h.assertTrue(first.changed() && first.storage().automation().jobs().size()==1 && !again.changed(),"One order on missing paid gear");
		h.assertTrue(!CabinLoadouts.plan(storage,slots(),player,Set.of(0),level,c).changed(),"Locked slots make no requests");
		h.succeed();
	}

	@GameTest
	public void repairsKeepCustomGearAndUseOnlyAllowedMaterials(GameTestHelper h) {
		var t=mining();
		var library=new CabinEnchantingState(true,5,t.levels());
		var level=h.getLevel();
		var gear=t.result(library,level.registryAccess());
		gear.set(DataComponents.CUSTOM_NAME,Component.literal("Miner"));
		var target=slots();
		target.set(0,gear);
		var items=slots();
		items.set(0,gear.copy());
		items.get(0).setDamageValue(1400);
		var player=UUID.randomUUID();
		var profile=new Profile(player,true,target,List.of(),Set.of(),Map.of(0,25));
		var st=CabinAutomationState.EMPTY.installLoadoutBook().install(REPAIR).save(profile)
			.policy(ProductionPolicy.EMPTY.gear(new GearPlans(0,true,List.of()))).reserves(Map.of(key("diamond"),1));
		var storage=store(new ItemStack(Items.DIAMOND,3)).withAutomation(st);
		var c=cabin(710,storage,library);
		var pos=GearRepairs.anvil(c);
		var below=level.getBlockState(pos.below());
		var before=level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
			h.assertTrue(!CabinLoadouts.plan(storage,items,player,Set.of(),level,c).changed(),"Anvil required");
			level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(pos,Blocks.ANVIL.defaultBlockState());
			var locked=storage.withAutomation(st.policy(st.policy().lock(key("diamond"),PROTECTED)));
			h.assertTrue(!CabinLoadouts.plan(locked,items,player,Set.of(),level,c).changed(),"Respect protected diamonds");
			h.assertTrue(!CabinLoadouts.plan(storage,items,player,Set.of(0),level,c).changed(),"Locked slot left alone");
			var plan=CabinLoadouts.plan(storage,items,player,Set.of(),level,c);
			var fixed=plan.inventory().getFirst();
			h.assertTrue(plan.changed() && fixed.getDamageValue()==1400-2*(gear.getMaxDamage()/4)
				&& items.get(0).getDamageValue()==1400 && CabinLoadouts.matches(fixed,gear)
				&& plan.storage().count(new ItemStack(Items.DIAMOND))==1,"Partial repair, exact reserve and original metadata");
			h.assertTrue(!CabinLoadouts.plan(storage,plan.inventory(),player,Set.of(),level,c).changed(),"Above threshold stays untouched");
			var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			var loaded=CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,plan.storage()).getOrThrow()).getOrThrow();
			h.assertTrue(loaded.automation().profile(player).repairs().get(0)==25 && loaded.automation().policy().gear().repair(),
				"Repair settings and upgrade persist");
		} finally { level.setBlockAndUpdate(pos,before); level.setBlockAndUpdate(pos.below(),below); }
		h.succeed();
	}
}
