package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import java.util.*;
import static dev.portablepocketcabin.CabinAutomationState.*;

public final class CabinAutomationGameTest {
	private static List<ItemStack> slots() { return new ArrayList<>(Collections.nCopies(41,ItemStack.EMPTY)); }
	private static CabinStorageState store(ItemStack... stacks) { return new CabinStorageState(true,1,List.of(stacks)); }
	private static Job job(String room,String recipe) {
		return new Job(room,Identifier.parse(recipe),Identifier.withDefaultNamespace("air"),1,1,0);
	}

	@GameTest
	public void loadoutMovesExtrasAndFillsGearOnce(GameTestHelper h) {
		var player = UUID.randomUUID();
		var target = slots();
		target.set(0,new ItemStack(Items.TORCH,32));
		target.set(39,new ItemStack(Items.IRON_HELMET));
		target.set(40,new ItemStack(Items.SHIELD));
		var inventory = slots();
		inventory.set(14,new ItemStack(Items.TORCH,12));
		inventory.set(39,new ItemStack(Items.LEATHER_HELMET));
		inventory.set(40,new ItemStack(Items.BREAD,8));
		var state = EMPTY.installLoadoutBook().save(new Profile(player,true,target,List.of()));
		var storage = store(new ItemStack(Items.TORCH,20),new ItemStack(Items.IRON_HELMET)).withAutomation(state);
		var plan = CabinLoadouts.plan(storage,inventory,player,Set.of());
		h.assertTrue(plan.inventory().get(0).getCount()==32 && plan.inventory().get(39).is(Items.IRON_HELMET)
			&& plan.inventory().get(40).isEmpty(),"Restock hotbar and equip available armor, never invent a shield");
		h.assertTrue(plan.storage().automation().profile(player).removed().size()==2
			&& plan.storage().automation().profile(UUID.randomUUID()).removed().isEmpty(),"Personal removal history");
		h.assertTrue(!CabinLoadouts.plan(plan.storage(),plan.inventory(),player,Set.of()).changed(),"Entry must be idempotent");
		h.assertTrue(!CabinLoadouts.plan(storage,inventory,UUID.randomUUID(),Set.of()).changed(),"Do not use another player's template");
		h.assertTrue(CabinLoadouts.plan(storage,inventory,player,Set.of(39)).inventory().get(39).is(Items.LEATHER_HELMET),"Locked gear must stay");
		h.succeed();
	}

	@GameTest
	public void fullStorageRollsBackAndReservesProtectStock(GameTestHelper h) {
		var player = UUID.randomUUID();
		var inventory = slots();
		inventory.set(2,new ItemStack(Items.DIAMOND));
		var target = slots();
		target.set(0,new ItemStack(Items.TORCH,12));
		var state = new CabinAutomationState(List.of("loadout_book"),List.of(new Profile(player,true,target,List.of())),List.of(),
			Map.of(Identifier.withDefaultNamespace("torch"),6),0);
		var storage = new CabinStorageState(true,1,Collections.nCopies(54,new ItemStack(Items.STONE,64))).withAutomation(state);
		var plan = CabinLoadouts.plan(storage,inventory,player,Set.of());
		h.assertTrue(!plan.changed() && plan.inventory().get(2).is(Items.DIAMOND) && plan.storage()==storage,"Full storage leaves inventory intact");
		plan = CabinLoadouts.plan(store(new ItemStack(Items.TORCH,10)).withAutomation(state),inventory,player,Set.of());
		h.assertTrue(plan.inventory().get(0).getCount()==4,"Only unreserved torches may be taken");
		h.succeed();
	}

	@GameTest
	public void jobsAndProfilesPersistAndRevocationForgets(GameTestHelper h) {
		var registry = new CabinRegistry();
		var owner = UUID.randomUUID();
		var resident = UUID.randomUUID();
		var cabin = registry.create(owner);
		registry.addResident(cabin.uuid(),owner,resident);
		var job = job("craft","stick").progress(2,60);
		var state = EMPTY.save(new Profile(resident,true,slots(),List.of(new ItemStack(Items.DIAMOND)))).jobs(List.of(job));
		registry.updateUpgradeState(cabin.uuid(),cabin.upgrades().withStorage(store().withAutomation(state)));
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var copy = CabinRegistry.CODEC.parse(ops,CabinRegistry.CODEC.encodeStart(ops,registry).getOrThrow()).getOrThrow();
		var restored = copy.find(cabin.uuid()).orElseThrow().upgrades().storage().automation();
		h.assertTrue(restored.jobs().getFirst().equals(job) && restored.profile(resident).enabled(),"Resume saved jobs and templates");
		var removed = copy.removeResident(cabin.uuid(),owner,resident).upgrades().storage().automation();
		h.assertTrue(removed.profiles().isEmpty() && removed.jobs().size()==1,"Revoke only departing resident data");
		h.succeed();
	}

	@GameTest
	public void craftingAndCookingUseActualRecipes(GameTestHelper h) {
		var level = h.getLevel();
		var server = level.getServer();
		var recipe = (CraftingRecipe)RoomJobs.recipe(server,job("craft","stick"));
		var planks = store(new ItemStack(Items.OAK_PLANKS,2));
		var made = RoomJobs.craft(level,planks,recipe);
		h.assertTrue(made != null && made.stacks().getFirst().is(Items.STICK) && made.stacks().getFirst().getCount()==4,"Actual shaped stick recipe");
		h.assertTrue(RoomJobs.craft(level,store(new ItemStack(Items.OAK_PLANKS)),recipe)==null,"Do not overspend inputs");
		var mill = (CookingRecipe)RoomJobs.recipe(server,job("cook","portable_pocket_cabin:cooking/mill/bone_meal_from_bones"));
		var bones = BuiltInRegistries.ITEM.getOptional(PortablePocketCabin.id("beef_bones")).orElseThrow();
		var meal = RoomJobs.cook(level,store(new ItemStack(bones)),mill);
		h.assertTrue(meal.stacks().getFirst().is(Items.BONE_MEAL) && meal.stacks().getFirst().getCount()==3,"Use counted kitchen inputs");
		h.succeed();
	}

	@GameTest
	public void greenhouseOnlyHarvestsMaturePlants(GameTestHelper h) {
		var level = h.getLevel();
		var pos = h.absolutePos(BlockPos.ZERO).above(3);
		level.setBlockAndUpdate(pos.below(),Blocks.FARMLAND.defaultBlockState());
		level.setBlockAndUpdate(pos,Blocks.CARROTS.defaultBlockState());
		h.assertTrue(!GardenJobs.harvest(level,pos,true),"Do not pick unripe carrots");
		var crop = (net.minecraft.world.level.block.CropBlock)Blocks.CARROTS;
		level.setBlockAndUpdate(pos,crop.getStateForAge(crop.getMaxAge()));
		h.assertTrue(GardenJobs.harvest(level,pos,true) && level.getBlockState(pos).equals(crop.getStateForAge(0)),"Pay one carrot to replant");
		h.succeed();
	}

	@GameTest
	public void furnaceQueueSpendsFuelOnceAndSurvivesReload(GameTestHelper h) { furnaceFuel(h,false); }
	@GameTest public void lavaFuelReturnsOneBucket(GameTestHelper h) { furnaceFuel(h,true); }
	private void furnaceFuel(GameTestHelper h, boolean lava) {
		var server = h.getLevel().getServer();
		var pocket = h.getLevel();
		var cabin = new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),lava ? 9678 : 678,CabinLifecycle.PACKED);
		var order = job("smelt","iron_ingot_from_smelting_raw_iron").progress(2,0);
		var state = new CabinAutomationState(List.of("smelt"),List.of(),List.of(order),Map.of(),0);
		var storage = store(new ItemStack(Items.RAW_IRON,2),new ItemStack(Items.COAL)).withAutomation(state);
		if (lava) storage = store(new ItemStack(Items.RAW_IRON,2)).withAutomation(state.install(LiquidStorage.BOOK))
			.receive(new ItemStack(Items.LAVA_BUCKET),1,new ArrayList<>()).state();
		var upgrades = cabin.upgrades().withSmelting(new CabinSmeltingState(true,1)).withStorage(storage);
		cabin = CabinRegistry.copyUpgrades(cabin,upgrades);
		h.assertTrue(!CabinAutomation.ready(server,cabin),"Packing pauses the worker");
		var pos = CabinSmelting.stations(cabin,1).keySet().iterator().next();
		var before = pocket.getBlockState(pos);
		try {
			pocket.setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
			var first = RoomJobs.tick(pocket,cabin);
			var furnace = (AbstractFurnaceBlockEntity)pocket.getBlockEntity(pos);
			h.assertTrue(furnace.getItem(0).is(Items.RAW_IRON) && furnace.getItem(1).is(lava ? Items.LAVA_BUCKET : Items.COAL) && first.liquids().used()==0
				&& count(first,Items.RAW_IRON)==1 && count(first,Items.COAL)==0,"Move real input and fuel out of storage");
			for (int i=0;i<20;i++) AbstractFurnaceBlockEntity.serverTick(pocket,pos,furnace.getBlockState(),furnace);
			first = RoomJobs.tick(pocket,with(cabin,first));
			h.assertTrue(((FurnaceWork)furnace).cabinProgress()==20 && furnace.getBlockState().getValue(BlockStateProperties.LIT)
				&& (lava ? furnace.getItem(1).is(Items.BUCKET) : furnace.getItem(1).isEmpty()),"Vanilla burns fuel and scheduler does not duplicate live ticks");
			var ops = pocket.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			var resumed = CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,first).getOrThrow()).getOrThrow();
			for (int step=0; step<19; step++) resumed = RoomJobs.tick(pocket,CabinRegistry.copyUpgrades(cabin,upgrades.withStorage(resumed)));
			h.assertTrue(resumed.automation().jobs().isEmpty() && resumed.stacks().size()==(lava ? 2 : 1)
				&& count(resumed,Items.IRON_INGOT)==2 && count(resumed,Items.BUCKET)==(lava ? 1 : 0),"Carry paid fuel through reload");
		} finally { pocket.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest
	public void playerCanTakeAutomatedResultWithoutDuplication(GameTestHelper h) {
		var level = h.getLevel();
		var cabin = new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),683,CabinLifecycle.PACKED);
		cabin = CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withSmelting(new CabinSmeltingState(true,1)));
		var pos = CabinSmelting.stations(cabin,1).keySet().iterator().next();
		var before = level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
			var order = job("smelt","iron_ingot_from_smelting_raw_iron");
			var storage = store(new ItemStack(Items.RAW_IRON),new ItemStack(Items.COAL))
				.withAutomation(EMPTY.install("smelt").jobs(List.of(order)));
			var loaded = RoomJobs.tick(level,with(cabin,storage));
			var f = (AbstractFurnaceBlockEntity)level.getBlockEntity(pos);
			for (int i=0;i<200;i++) AbstractFurnaceBlockEntity.serverTick(level,pos,f.getBlockState(),f);
			var full = new CabinStorageState(true,1,Collections.nCopies(54,new ItemStack(Items.STONE,64)))
				.withAutomation(loaded.automation());
			var blocked = RoomJobs.tick(level,with(cabin,full));
			h.assertTrue(blocked.automation().jobs().size()==1 && count(blocked,Items.IRON_INGOT)==0,
				"Full storage leaves the real output waiting");
			h.assertTrue(f.removeItem(2,1).is(Items.IRON_INGOT),"Real result can be collected");
			var done = RoomJobs.tick(level,with(cabin,blocked));
			h.assertTrue(done.automation().jobs().isEmpty() && count(done,Items.IRON_INGOT)==0,"No copy of the player's ingot");
		} finally { level.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest
	public void replacingAutomationInputHandsFurnaceToPlayer(GameTestHelper h) {
		var level = h.getLevel();
		var cabin = new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),684,CabinLifecycle.PACKED);
		cabin = CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withSmelting(new CabinSmeltingState(true,1)));
		var pos = CabinSmelting.stations(cabin,1).keySet().iterator().next();
		var before = level.getBlockState(pos);
		try {
			level.setBlockAndUpdate(pos,Blocks.FURNACE.defaultBlockState());
			var order = job("smelt","iron_ingot_from_smelting_raw_iron");
			var storage = store(new ItemStack(Items.RAW_IRON),new ItemStack(Items.COAL))
				.withAutomation(EMPTY.install("smelt").jobs(List.of(order)));
			var loaded = RoomJobs.tick(level,with(cabin,storage));
			var f = (AbstractFurnaceBlockEntity)level.getBlockEntity(pos);
			h.assertTrue(f.removeItem(0,1).is(Items.RAW_IRON),"Player takes the paid ore");
			f.setItem(0,new ItemStack(Items.RAW_GOLD));
			for (int i=0;i<200;i++) AbstractFurnaceBlockEntity.serverTick(level,pos,f.getBlockState(),f);
			var waiting = RoomJobs.tick(level,with(cabin,loaded));
			h.assertTrue(f.getItem(2).is(Items.GOLD_INGOT) && waiting.stacks().isEmpty()
				&& waiting.automation().jobs().getFirst().batch().isEmpty(),"Player keeps the result and order waits for iron");
		} finally { level.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest
	public void enchantingRequiresKnowledgeAndMaterials(GameTestHelper h) {
		var server = h.getLevel().getServer();
		var pocket = h.getLevel();
		var cabin = new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),679,CabinLifecycle.PACKED);
		var order = new Job("enchant",Identifier.withDefaultNamespace("efficiency"),Identifier.withDefaultNamespace("iron_pickaxe"),1,1,0);
		var storage = store(new ItemStack(Items.IRON_PICKAXE),new ItemStack(Items.LAPIS_LAZULI,2),new ItemStack(Items.AMETHYST_SHARD));
		var room = new CabinEnchantingState(true,1,Map.of());
		var pos = CabinEnchantmentLibrary.table(cabin);
		var before = pocket.getBlockState(pos);
		try {
			pocket.setBlockAndUpdate(pos,Blocks.ENCHANTING_TABLE.defaultBlockState());
			cabin = CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withEnchanting(room));
			h.assertTrue(RoomJobs.produce(pocket,cabin,storage,order)==null,"Unlearned enchantment blocked");
			cabin = CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withEnchanting(room.learn(order.recipe(),1)));
			var result = RoomJobs.produce(pocket,cabin,storage,order);
			h.assertTrue(result != null && result.stacks().size()==1 && result.stacks().getFirst().isEnchanted(),"Use exactly the library cost");
		} finally { pocket.setBlockAndUpdate(pos,before); }
		h.succeed();
	}

	@GameTest
	public void groveSkipsBarePostsAndFellsLeafyTrunks(GameTestHelper h) {
		var level = h.getLevel();
		var root = h.absolutePos(BlockPos.ZERO).above(5);
		for (int y=0;y<4;y++) level.setBlockAndUpdate(root.above(y),Blocks.OAK_LOG.defaultBlockState());
		h.assertTrue(!GardenJobs.fell(level,root),"Never fell a bare post");
		level.setBlockAndUpdate(root.above(4),Blocks.OAK_LEAVES.defaultBlockState());
		h.assertTrue(GardenJobs.fell(level,root) && level.getBlockState(root).isAir(),"Fell mature straight trunks");
		h.succeed();
	}

	@GameTest
	public void ignoredSlotsAreNeitherSourcesNorDestinations(GameTestHelper h) {
		var player = UUID.randomUUID();
		var targets = slots();
		targets.set(0,new ItemStack(Items.TORCH,32));
		var inventory = slots();
		inventory.set(2,new ItemStack(Items.TORCH,16));
		inventory.set(14,new ItemStack(Items.DIAMOND));
		inventory.set(39,new ItemStack(Items.IRON_HELMET));
		inventory.set(40,new ItemStack(Items.SHIELD));
		inventory.set(10,new ItemStack(Items.DIRT));
		var ignore = Set.of(2,14,39,40);
		var paid = new Profile(player,true,targets,List.of(),ignore);
		var storage = store(new ItemStack(Items.TORCH,7)).withAutomation(EMPTY.installLoadoutBook().save(paid));
		var plan = CabinLoadouts.plan(storage,inventory,player,Set.of());
		for (int i : ignore) h.assertTrue(ItemStack.matches(plan.inventory().get(i),inventory.get(i)),"Ignored position untouched");
		h.assertTrue(plan.inventory().get(0).getCount()==7 && plan.inventory().get(10).isEmpty(),"Do not use deposits or ignored torches as stock");
		var saved = plan.storage().automation().profile(player);
		h.assertTrue(saved.ignored().equals(ignore) && saved.slots().get(0).getCount()==32 && saved.removed().size()==1,
			"History update keeps paid items and exclusions");
		h.succeed();
	}

	@GameTest
	public void paidSlotsSurviveReloadWithoutMintingOldTemplates(GameTestHelper h) {
		var id = UUID.randomUUID();
		var slots = slots();
		slots.set(5,new ItemStack(Items.DIAMOND,5));
		var paid = new Profile(id,true,slots,List.of(),Set.of(1,40));
		var ops = h.getLevel().registryAccess().createSerializationContext(com.mojang.serialization.JsonOps.INSTANCE);
		var json = Profile.CODEC.encodeStart(ops,paid).getOrThrow().getAsJsonObject();
		var restored = Profile.CODEC.parse(ops,json).getOrThrow();
		h.assertTrue(restored.enabled() && restored.ignored().equals(Set.of(1,40)) && restored.slots().get(5).getCount()==5,"Paid state persists");
		var revoked = EMPTY.save(restored).revoke(id).profile(id);
		h.assertTrue(!revoked.enabled() && revoked.slots().get(5).getCount()==5,"Keep deposits claimable after departure");
		json.add("slots",json.remove("deposits"));
		json.remove("ignored");
		var legacy = Profile.CODEC.parse(ops,json).getOrThrow();
		h.assertTrue(!legacy.enabled() && legacy.slots().stream().allMatch(ItemStack::isEmpty),"A copied pattern cannot become paid items");
		h.succeed();
	}

	@GameTest
	public void loadoutBookIsCabinSpecificAndKeepsExistingDeposits(GameTestHelper h) {
		var player = UUID.randomUUID();
		var target = slots();
		target.set(1,new ItemStack(Items.TORCH,12));
		var prior = new CabinAutomationState(List.of("loadout","craft"),
			List.of(new Profile(player,true,target,List.of(),Set.of(3))),List.of(),Map.of(),120);
		var storage = store(new ItemStack(Items.TORCH,12)).withAutomation(prior);
		var book = CabinBookItem.from(new ItemStack(CabinItems.LOADOUT_BOOK));
		var before = CabinUpgradeState.EMPTY.withStorage(storage);
		h.assertTrue(!book.revealed(before) && !CabinLoadouts.plan(storage,slots(),player,Set.of()).changed(),
			"Legacy unlock does not bypass the book");
		var installed = book.reveal(before);
		var ops = h.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var after = CabinUpgradeState.CODEC.parse(ops,CabinUpgradeState.CODEC.encodeStart(ops,installed).getOrThrow()).getOrThrow();
		var saved = after.storage().automation();
		h.assertTrue(book.revealed(after) && !book.revealed(before) && saved.unlocked().contains("craft")
			&& saved.burnTicks()==120 && saved.profile(player).ignored().contains(3),"Only the chosen cabin gains the unlock");
		h.assertTrue(CabinLoadouts.plan(after.storage(),slots(),player,Set.of()).inventory().get(1).getCount()==12
			&& saved.profile(player).slots().get(1).getCount()==12,"Paid deposit and separate stock survive installation");
		var early = book.reveal(CabinUpgradeState.EMPTY);
		h.assertTrue(book.revealed(early.withStorage(early.storage().reveal().upgrade(1))),"Install book before storage");
		h.succeed();
	}
	private static Identifier item(Item type) { return BuiltInRegistries.ITEM.getKey(type); }
	private static int count(CabinStorageState storage,Item item) {
		return ProductionQueue.count(storage,new ItemStack(item));
	}
	private static CabinRecord with(CabinRecord cabin,CabinStorageState storage) {
		return CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withStorage(storage));
	}
	@GameTest
	public void automaticUnpackingIsAtomicAndPreservesVariants(GameTestHelper h) {
		var diamonds = new ItemStack(Items.DIAMOND,37);
		diamonds.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Mine"));
		var box = new ItemStack(Items.SHULKER_BOX);
		var contents = net.minecraft.core.component.DataComponents.CONTAINER;
		box.set(contents,net.minecraft.world.item.component.ItemContainerContents.fromItems(List.of(diamonds)));
		var recent = new ArrayList<ItemStack>();
		var result = store().receive(box,1,recent);
		h.assertTrue(result.moved().getCount()==1 && recent.size()==2 && ProductionQueue.count(result.state(),diamonds)==37
			&& result.state().stacks().stream().anyMatch(s -> s.is(Items.SHULKER_BOX)
				&& s.get(contents).nonEmptyItemCopyStream().count()==0),"Contents and empty box are stored together");
		h.assertTrue(CabinAutomation.available(result.state(),diamonds)==0,"Custom items are automatically protected");
		var almost = new CabinStorageState(true,1,Collections.nCopies(53,new ItemStack(Items.STONE,64)));
		h.assertTrue(ProductionQueue.count(almost.receive(box,1,recent).state(),box)==1,"No partial unpacking with one slot left");
		var off = store().withAutomation(EMPTY.policy(ProductionPolicy.EMPTY.toggleUnpacking()));
		h.assertTrue(ProductionQueue.count(off.receive(box,1,recent).state(),box)==1,"Opt out preserves the original container");
		var bundle = new ItemStack(Items.BUNDLE);
		bundle.set(net.minecraft.core.component.DataComponents.BUNDLE_CONTENTS,
			new net.minecraft.world.item.component.BundleContents(List.of(new ItemStackTemplate(Items.COAL,6))));
		h.assertTrue(count(store().receive(bundle,1,recent).state(),Items.COAL)==6,"Bundle exposes all contents");
		h.succeed();
	}

	@GameTest
	public void loadoutPriorityAndProductionRespectStorageLocks(GameTestHelper h) {
		var owner=UUID.randomUUID();
		var target=slots();
		target.set(0,new ItemStack(Items.COAL,12));
		var state=EMPTY.installLoadoutBook().save(new Profile(owner,true,target,List.of()))
			.reserves(Map.of(item(Items.COAL),12));
		var protectedStorage=store(new ItemStack(Items.COAL,16)).withAutomation(
			state.policy(state.policy().lock(item(Items.COAL),ProductionPolicy.PROTECTED)));
		h.assertTrue(!CabinLoadouts.plan(protectedStorage,slots(),owner,Set.of()).changed(),"Fully protected stacks stay put");
		var priority=protectedStorage.withAutomation(state.policy(state.policy().lock(item(Items.COAL),ProductionPolicy.LOADOUT)));
		h.assertTrue(CabinAutomation.available(priority,new ItemStack(Items.COAL))==0,"Fuel cannot spend loadout stock");
		var plan=CabinLoadouts.plan(priority,slots(),owner,Set.of());
		h.assertTrue(plan.inventory().getFirst().getCount()==12 && count(plan.storage(),Items.COAL)==4,
			"Loadout replenishment may draw from the reserve");
		h.succeed();
	}

	@GameTest
	public void targetCrossesThresholdAndCatchesUpThroughIntermediates(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),680,CabinLifecycle.PACKED);
		var table=CabinCrafting.stations(cabin,1).keySet().iterator().next();
		var before=level.getBlockState(table);
		try {
			level.setBlockAndUpdate(table,Blocks.CRAFTING_TABLE.defaultBlockState());
			var policy=ProductionPolicy.EMPTY
				.recipe(item(Items.TORCH),new ProductionPolicy.Rule(item(Items.TORCH)).targets(ProductionPolicy.STOCK,32,128))
				.recipe(item(Items.STICK),new ProductionPolicy.Rule(item(Items.STICK)))
				.recipe(item(Items.OAK_PLANKS),new ProductionPolicy.Rule(item(Items.OAK_PLANKS)));
			var storage=store(new ItemStack(Items.TORCH,32),new ItemStack(Items.OAK_LOG,4),new ItemStack(Items.COAL,25))
				.withAutomation(EMPTY.install("craft").policy(policy));
			cabin=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withCrafting(new CabinCraftingState(true,1)));
			h.assertTrue(ProductionQueue.catchUp(level,with(cabin,storage),100)==storage,"Minimum is inclusive while idle");
			storage=storage.withdraw(new ItemStack(Items.TORCH),1).state();
			storage=ProductionQueue.catchUp(level,with(cabin,storage),120);
			h.assertTrue(storage.automation().jobs().size()==1 && storage.automation().jobs().getFirst().step().equals(item(Items.OAK_PLANKS)),
				"One root order starts with the deepest enabled dependency");
			var ops=level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
			storage=CabinStorageState.CODEC.parse(ops,CabinStorageState.CODEC.encodeStart(ops,storage).getOrThrow()).getOrThrow();
			var first=ProductionQueue.catchUp(level,with(cabin,storage),10000);
			h.assertTrue(first.automation().policy().checked()==760,"Catch-up uses bounded slices without dropping the remaining time");
			for (int i=0;i<8;i++) first=ProductionQueue.catchUp(level,with(cabin,first),10000);
			h.assertTrue(first.automation().jobs().isEmpty() && count(first,Items.TORCH)==131 && count(first,Items.COAL)==0
				&& count(first,Items.OAK_LOG)==0 && count(first,Items.STICK)==3,"Craft whole batches to maximum, keep excess");
			h.assertTrue(ProductionQueue.catchUp(level,with(cabin,first),10000)==first,"Same tick is never paid twice");
		} finally { level.setBlockAndUpdate(table,before); }
		h.succeed();
	}

	@GameTest
	public void preferredRestrictedAndProtectedChoicesAgree(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),681,CabinLifecycle.PACKED);
		cabin=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withCrafting(new CabinCraftingState(true,1)));
		var table=CabinCrafting.stations(cabin,1).keySet().iterator().next();
		var before=level.getBlockState(table);
		try {
			level.setBlockAndUpdate(table,Blocks.CRAFTING_TABLE.defaultBlockState());
			var key=item(Items.STICK);
			var choice=List.of(item(Items.OAK_PLANKS));
			var preferred=new ProductionPolicy.Rule(key).preferences(ProductionPolicy.PREFER,choice);
			var policy=ProductionPolicy.EMPTY.recipe(key,preferred);
			var storage=store(new ItemStack(Items.CHERRY_PLANKS,2),new ItemStack(Items.OAK_PLANKS,2))
				.withAutomation(EMPTY.install("craft").policy(policy));
			var order=job("craft","stick");
			var made=ProductionQueue.plan(level,cabin,storage,order).result();
			h.assertTrue(count(made,Items.CHERRY_PLANKS)==2 && count(made,Items.STICK)==4,"Preferred oak consumed before cherry");
			policy=policy.lock(item(Items.OAK_PLANKS),ProductionPolicy.PROTECTED);
			made=ProductionQueue.plan(level,cabin,storage.withAutomation(storage.automation().policy(policy)),order).result();
			h.assertTrue(count(made,Items.OAK_PLANKS)==2,"Protection beats preference");
			policy=policy.recipe(key,preferred.preferences(ProductionPolicy.ONLY,choice));
			h.assertTrue(!ProductionQueue.plan(level,cabin,storage.withAutomation(storage.automation().policy(policy)),order).ready(),
				"Cannot fall back to cherry under restriction");
		} finally { level.setBlockAndUpdate(table,before); }
		h.succeed();
	}

	@GameTest
	public void blastCatchUpStopsAtFuelAndOccupiedStation(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=new CabinRecord(UUID.randomUUID(),UUID.randomUUID(),682,CabinLifecycle.PACKED);
		cabin=CabinRegistry.copyUpgrades(cabin,cabin.upgrades().withSmelting(new CabinSmeltingState(true,1)));
		var furnace=CabinSmelting.stations(cabin,1).entrySet().stream().filter(e -> e.getValue().is(Blocks.BLAST_FURNACE)).findFirst().orElseThrow().getKey();
		var before=level.getBlockState(furnace);
		try {
			level.setBlockAndUpdate(furnace,Blocks.BLAST_FURNACE.defaultBlockState());
			var order=job("smelt","iron_ingot_from_blasting_raw_iron").progress(64,0);
			var policy=ProductionPolicy.EMPTY.recipe(order.recipe(),new ProductionPolicy.Rule(item(Items.IRON_INGOT))).checked(0);
			var storage=store(new ItemStack(Items.RAW_IRON,64),new ItemStack(Items.COAL,4))
				.withAutomation(EMPTY.install("smelt").policy(policy).jobs(List.of(order)));
			var container=(net.minecraft.world.Container)level.getBlockEntity(furnace);
			container.setItem(0,new ItemStack(Items.STONE));
			h.assertTrue(ProductionQueue.plan(level,cabin,storage,order).status()==ProductionQueue.Status.STATION,"Do not commandeer occupied furnace");
			container.clearContent();
			for (int i=0;i<8;i++) storage=ProductionQueue.catchUp(level,with(cabin,storage),10000);
			h.assertTrue(count(storage,Items.IRON_INGOT)==32 && count(storage,Items.RAW_IRON)==32 && count(storage,Items.COAL)==0
				&& ProductionQueue.plan(level,cabin,storage,order).status()==ProductionQueue.Status.FUEL,
				"Blast speed does not multiply the energy in four coal");
		} finally { level.setBlockAndUpdate(furnace,before); }
		h.succeed();
	}
}
