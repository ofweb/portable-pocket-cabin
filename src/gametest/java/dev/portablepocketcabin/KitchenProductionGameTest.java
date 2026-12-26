package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

import static dev.portablepocketcabin.KitchenPlans.*;

public final class KitchenProductionGameTest {
	static final Identifier SOUP=PortablePocketCabin.id("cooking/pot/onion_soup");
	static final Identifier STOCK=PortablePocketCabin.id("cooking/strainer/beef_stock");
	static ItemStack stack(String name,int n) { return new ItemStack(BuiltInRegistries.ITEM.getValue(PortablePocketCabin.id(name)),n); }
	static CabinStorageState store(int tier,ItemStack... items) {
		var plans=new KitchenPlans(tier,4,Map.of(),Map.of());
		return KitchenPlans.save(new CabinStorageState(true,1,List.of(items))
			.withAutomation(CabinAutomationState.EMPTY.install(KITCHEN).install(BUTCHERY)),plans);
	}
	static KitchenPlans plans(CabinStorageState storage) { return storage.automation().policy().kitchen(); }
	static CabinRecord kitchen() {
		var registry=new CabinRegistry();
		var owner=UUID.randomUUID();
		var cabin=registry.create(owner);
		var id=cabin.uuid();
		registry.beginDeployment(id,owner,new CabinExterior(Level.OVERWORLD,new BlockPos(0,100,0),Direction.NORTH));
		registry.markInteriorGenerated(id);
		registry.finishDeployment(id);
		cabin=registry.expandGeneralSpace(id,owner,3,5,21);
		cabin=registry.updateUpgradeState(id,cabin.upgrades().withKitchen(CabinKitchenState.EMPTY.reveal()));
		var requirements=CabinUpgradeCatalog.kitchenRequirements(cabin);
		var stacks=requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(),r.count())).toList();
		var operation=new CabinUpgradeState.Installation(UUID.randomUUID(),CabinUpgradeState.Target.kitchen(),0,1);
		registry.updateUpgradeState(id,cabin.upgrades().withFund(new CabinUpgradeState.Fund(operation.target(),requirements,stacks)).withInstallation(operation));
		return registry.completeUpgradeInstallation(id,operation.operationId());
	}
	private static CabinRecord with(CabinRecord c,CabinStorageState s) { return CabinRegistry.copyUpgrades(c,c.upgrades().withStorage(s)); }
	private static BlockPos base(CabinRecord c) { return PocketDimension.cellCenter(c.cellIndex()).offset(CabinKitchen.space(c).minimum()).offset(1,1,1); }
	private static CabinStorageState order(CabinStorageState s) {
		return s.withAutomation(s.automation().jobs(List.of(KitchenProduction.order(SOUP,1,false))));
	}

	@GameTest public void depositsAndLimits(GameTestHelper h) {
		var recipes=KitchenRecipes.of(h.getLevel().getServer());
		h.assertTrue(recipes.complexity(SOUP).equals(new KitchenRecipes.Complexity(2,4)),"Soup counts stock once "+recipes.complexity(SOUP));
		h.assertTrue(recipes.complexity(STOCK).ingredients()==5 && recipes.complexity(STOCK).tier()==2,"Stock has five ingredients");
		var s=store(1,stack("onion_soup",10));
		h.assertTrue(plans(s).deposit(s,recipes,SOUP)==null,"Tier one cannot skip the complexity gate");
		s=store(2,stack("onion_soup",9));
		h.assertTrue(plans(s).deposit(s,recipes,SOUP)==null,"Nine is too few");
		s=s.deposit(stack("onion_soup",1),1).state();
		s=plans(s).deposit(s,recipes,SOUP);
		h.assertTrue(s.stacks().isEmpty() && plans(s).slots().size()==1,"Ten are held outside stock");
		var ops=h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		s=CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,s).getOrThrow()).getOrThrow();
		var full=s.withStacks(Collections.nCopies(54,new ItemStack(Items.STONE,64)));
		h.assertTrue(plans(full).reclaim(full,SOUP)==null,"No partial return");
		s=plans(s).reclaim(s,SOUP);
		h.assertTrue(s.count(stack("onion_soup",1))==10 && plans(s).reclaim(s,SOUP)==null,"One complete refund");
		h.succeed();
	}

	@GameTest public void handSuppliedStockAndPhysicalPot(GameTestHelper h) { handSuppliedStockAndPhysicalPot(h,false); }
	@GameTest public void handSuppliedStockAndPhysicalPotWithLiquids(GameTestHelper h) { handSuppliedStockAndPhysicalPot(h,true); }
	private void handSuppliedStockAndPhysicalPot(GameTestHelper h, boolean liquids) {
		var level=h.getLevel();
		var recipes=KitchenRecipes.of(level.getServer());
		var c=kitchen();
		var s=store(2,stack("onion_soup",10),stack("caramelised_onion",2),new ItemStack(Items.BOWL),new ItemStack(Items.STICK,4));
		s=order(plans(s).deposit(s,recipes,SOUP));
		var job=s.automation().jobs().getFirst();
		h.assertTrue(new KitchenProduction(level,c,s).advance(job,false).status().startsWith("Supply or enable"),"Missing compound must pause");
		var pos=base(c);
		var a=level.getBlockState(pos);
		var b=level.getBlockState(pos.above());
		try {
			level.setBlockAndUpdate(pos,CookingBlocks.STOVE.defaultBlockState());
			level.setBlockAndUpdate(pos.above(),CookingBlocks.COOKING_POT.defaultBlockState());
			if (liquids) s=s.withAutomation(s.automation().install(LiquidStorage.BOOK));
			s=RoomJobs.tick(level,with(c,s.receive(stack("beef_stock",1),1,new ArrayList<>()).state()));
			var pot=(CookingPotBlockEntity)level.getBlockEntity(pos.above());
			h.assertTrue(!pot.isEmpty() && pot.getItem(6).is(Items.BOWL) && s.stacks().isEmpty() && s.liquids().used()==0,"Real pot and stove hold inputs");
			for (int i=0;i<20;i++) RoomJobsForTest.tick(level,pos,pot);
			s=RoomJobs.tick(level,with(c,s));
			h.assertTrue(pot.progress()==20,"Live ticks counted once");
			for (int i=0;i<19;i++) s=RoomJobs.tick(level,with(c,s));
			h.assertTrue(s.automation().jobs().isEmpty() && s.count(stack("onion_soup",1))==1 && s.count(new ItemStack(Items.GLASS_BOTTLE))==1
				&& pot.isEmpty(),"Hand supplied stock makes soup and returns the bottle");
		} finally { level.setBlockAndUpdate(pos.above(),b); level.setBlockAndUpdate(pos,a); }
		h.succeed();
	}

	private static final class RoomJobsForTest {
		static void tick(net.minecraft.server.level.ServerLevel level,BlockPos pos,CookingPotBlockEntity pot) {
			var stove=(StoveBlockEntity)level.getBlockEntity(pos);
			StoveBlockEntity.serverTick(level,pos,stove.getBlockState(),stove);
			CookingPotBlockEntity.serverTick(level,pos.above(),pot.getBlockState(),pot);
		}
	}

	@GameTest public void stockAndSoupFromScratch(GameTestHelper h) {
		var level=h.getLevel();
		var recipes=KitchenRecipes.of(level.getServer());
		var c=kitchen();
		var s=store(2,stack("onion_soup",10),stack("beef_stock",10),stack("onion",2),stack("beef_bones",2),stack("celery",1),
			stack("bay_leaf",1),new ItemStack(Items.CARROT),new ItemStack(Items.GLASS_BOTTLE),new ItemStack(Items.BOWL),
			new ItemStack(Items.WATER_BUCKET),new ItemStack(Items.BLAZE_ROD),new ItemStack(Items.STICK,20),new ItemStack(CookingItems.KITCHEN_KNIFE));
		s=plans(s).deposit(s,recipes,STOCK);
		s=order(plans(s).deposit(s,recipes,SOUP));
		var pos=base(c);
		var blocks=List.of(CookingBlocks.STOVE,CookingBlocks.STOVE,CookingBlocks.OVEN,CookingBlocks.CUTTING_BOARD,CookingBlocks.STRAINER,
			CookingBlocks.COOKING_POT,CookingBlocks.SKILLET);
		var originals=new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
		try {
			for (int i=0;i<blocks.size();i++) {
				var p=pos.offset(i%5,i/5,0);
				originals.put(p,level.getBlockState(p));
				level.setBlockAndUpdate(p,blocks.get(i).defaultBlockState());
			}
			s=s.withAutomation(s.automation().policy(s.automation().policy().checked(0)));
			for (int i=0;i<8;i++) s=ProductionQueue.catchUp(level,with(c,s),10000);
			h.assertTrue(s.automation().jobs().isEmpty() && s.count(stack("onion_soup",1))==1 && s.count(stack("pulp",1))==1
				&& s.count(new ItemStack(Items.BUCKET))==1 && s.count(new ItemStack(Items.GLASS_BOTTLE))==1,
				"Two deposits cover the full soup chain "+s.stacks()+" "+s.automation().jobs()+" "+
				(s.automation().jobs().isEmpty() ? "" : new KitchenProduction(level,c,s).advance(s.automation().jobs().getFirst(),false).status()));
		} finally { originals.forEach(level::setBlockAndUpdate); }
		h.succeed();
	}

	@GameTest public void freshBirdsScaldAndStayWhole(GameTestHelper h) { freshBirdsScaldAndStayWhole(h,false); }
	@GameTest public void freshBirdsScaldAndStayWholeWithLiquids(GameTestHelper h) { freshBirdsScaldAndStayWhole(h,true); }
	private void freshBirdsScaldAndStayWhole(GameTestHelper h, boolean liquids) {
		var level=h.getLevel();
		var c=kitchen();
		var chicken=PortablePocketCabin.id("chicken");
		var rule=new Animal(true,1,true);
		var s=store(0,stack("chicken_carcass",1),new ItemStack(Items.WATER_BUCKET),new ItemStack(Items.STICK),
			new ItemStack(Items.GLASS_BOTTLE),new ItemStack(Butchery.CLEAVER));
		h.assertTrue(ButcherProduction.choose(s,CarcassData.all().get(chicken),rule,2)==null,"Tier two needs pre-scalded birds");
		if (liquids) {
			s=s.withAutomation(s.automation().install(LiquidStorage.BOOK)).withdraw(new ItemStack(Items.GLASS_BOTTLE),1).state()
				.withdraw(new ItemStack(Items.WATER_BUCKET),1).state();
			s=LiquidStorage.change(s,LiquidStorage.find(new ItemStack(Items.WATER_BUCKET)),1,false);
		}
		s=KitchenPlans.save(s,plans(s).animal(chicken,rule));
		var pos=base(c);
		var blocks=List.of(CookingBlocks.STOVE,Butchery.HANGING_HOOK,Butchery.BUTCHER_BLOCK);
		var originals=new LinkedHashMap<BlockPos,net.minecraft.world.level.block.state.BlockState>();
		try {
			originals.put(pos.east().above(),level.getBlockState(pos.east().above()));
			level.setBlockAndUpdate(pos.east().above(),Blocks.STONE.defaultBlockState());
			for (int i=0;i<blocks.size();i++) {
				var p=pos.offset(i,0,0);
				originals.put(p,level.getBlockState(p));
				level.setBlockAndUpdate(p,blocks.get(i).defaultBlockState());
			}
			originals.put(pos.above(),level.getBlockState(pos.above()));
			level.setBlockAndUpdate(pos.above(),CookingBlocks.COOKING_POT.defaultBlockState());
			for (int i=0;i<30;i++) s=RoomJobs.tick(level,with(c,s));
			h.assertTrue(s.count(stack("dressed_chicken",1))==1 && s.count(new ItemStack(Items.FEATHER))==2
				&& s.count(new ItemStack(Butchery.BLOOD))==(liquids ? 0 : 1) && s.count(new ItemStack(Items.BUCKET))==(liquids ? 0 : 1)
				&& s.liquids().get(LiquidStorage.find(new ItemStack(Butchery.BLOOD))).amount()==(liquids ? 1 : 0)
				&& s.liquids().used()==(liquids ? 1 : 0)
				&& s.count(new ItemStack(Butchery.CLEAVER))==1 && s.automation().jobs().isEmpty(),
				"Keep one whole bird after bleeding, scalding and plucking "+s.stacks()+" "+s.automation().jobs());
		} finally { originals.forEach(level::setBlockAndUpdate); }
		h.succeed();
	}

	@GameTest public void kitchenStockAndProtectedIngredients(GameTestHelper h) {
		var level=h.getLevel();
		var recipes=KitchenRecipes.of(level.getServer());
		var c=kitchen();
		var s=store(2,stack("onion_soup",14),stack("beef_stock",1),stack("caramelised_onion",2),new ItemStack(Items.BOWL));
		s=plans(s).deposit(s,recipes,SOUP);
		var slot=plans(s).slots().get(SOUP);
		s=KitchenPlans.save(s,plans(s).slot(SOUP,new KitchenPlans.Slot(slot.held(),slot.rule().targets(ProductionPolicy.STOCK,4,16))));
		h.assertTrue(RoomJobs.tick(level,with(c,s)).automation().jobs().isEmpty(),"At the minimum no cooking starts");
		s=s.withdraw(stack("onion_soup",1),1).state();
		var state=s.automation();
		s=s.withAutomation(state.policy(state.policy().lock(PortablePocketCabin.id("beef_stock"),ProductionPolicy.PROTECTED)));
		s=RoomJobs.tick(level,with(c,s));
		var job=s.automation().jobs().getFirst();
		h.assertTrue(job.remaining()==13 && job.stock() && s.count(stack("beef_stock",1))==1
			&& new KitchenProduction(level,c,s).advance(job,false).status().startsWith("Missing or reserved"),
			"Protected ingredients cannot feed the stock order");
		s=plans(s).reclaim(s,SOUP);
		h.assertTrue(s.automation().jobs().isEmpty() && s.count(stack("onion_soup",1))==13,"Refund stops restocking");
		h.succeed();
	}

	@GameTest public void butcheryPreservesFleeceAndWearsTools(GameTestHelper h) {
		var level=h.getLevel();
		var c=kitchen();
		var sheep=stack("sheep_carcass",1);
		sheep.set(Butchery.CARCASS,new Butchery.CarcassState(false,false,Optional.of(DyeColor.BLUE)));
		var s=store(0,sheep,new ItemStack(Items.GLASS_BOTTLE),new ItemStack(CookingItems.KITCHEN_KNIFE),new ItemStack(Butchery.CLEAVER));
		s=KitchenPlans.save(s,plans(s).animal(PortablePocketCabin.id("sheep"),new Animal(true,0,true)));
		var pos=base(c);
		var a=level.getBlockState(pos);
		var b=level.getBlockState(pos.east());
		var roof=level.getBlockState(pos.above());
		try {
			level.setBlockAndUpdate(pos.above(),Blocks.STONE.defaultBlockState());
			level.setBlockAndUpdate(pos,Butchery.HANGING_HOOK.defaultBlockState());
			level.setBlockAndUpdate(pos.east(),Butchery.BUTCHER_BLOCK.defaultBlockState());
			for (int i=0;i<45;i++) s=RoomJobs.tick(level,with(c,s));
			h.assertTrue(s.count(new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace("blue_wool"))))==1 && s.count(new ItemStack(Butchery.BLOOD))==1
				&& s.count(stack("lamb_chops",1))==2 && s.stacks().stream().anyMatch(it -> it.is(Butchery.CLEAVER) && it.getDamageValue()>1)
				&& s.stacks().stream().anyMatch(it -> it.is(CookingItems.KITCHEN_KNIFE) && it.getDamageValue()==1),
				"Blood, blue fleece and all parts retained "+s.stacks()+" "+s.automation().jobs());
		} finally { level.setBlockAndUpdate(pos,a); level.setBlockAndUpdate(pos.east(),b); level.setBlockAndUpdate(pos.above(),roof); }
		h.succeed();
	}
}
