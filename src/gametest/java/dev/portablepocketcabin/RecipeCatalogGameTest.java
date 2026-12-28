package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Blocks;
import java.util.*;

import static dev.portablepocketcabin.KitchenProductionGameTest.*;

public final class RecipeCatalogGameTest {
	private static void check(boolean ok,String message) {
		if (!ok) throw new IllegalStateException(message);
	}
	private static ItemStack sample(Ingredient ingredient) {
		return new ItemStack(ingredient.items().findFirst().orElseThrow().value());
	}

	@GameTest public void protectedSpicesAndFinishedStock(GameTestHelper h) {
		var recipes=KitchenRecipes.of(h.getLevel().getServer());
		var soup=recipes.get(PortablePocketCabin.id("cooking/pot/vegetable_soup"));
		var salt=stack("salt",1);
		var kelp=new ItemStack(Items.DRIED_KELP);
		var storage=store(5,salt,kelp,new ItemStack(Items.SUGAR));
		var seasoned=KitchenSeasoning.choose(storage,soup,true);
		check(Seasoning.quality(soup.tastes(),seasoned.spices())==2 && seasoned.storage().count(new ItemStack(Items.SUGAR))==1,
			"choose helpful tastes only");
		var state=storage.automation();
		var locked=storage.withAutomation(state.policy(state.policy().lock(ProductionPolicy.id(salt),ProductionPolicy.PROTECTED))
			.reserves(Map.of(ProductionPolicy.id(kelp),1)));
		check(KitchenSeasoning.choose(locked,soup,true).storage()==locked,"respect locks and reserves");
		check(KitchenSeasoning.choose(storage,soup,false).storage()==storage,"plain mode spends nothing");
		var finish=recipes.get(PortablePocketCabin.id("cooking/counter/seasoned_fried_egg"));
		var plain=finish.result().create();
		var mixed=store(5,plain,Seasoning.apply(plain.copy(),1));
		check(KitchenSeasoning.count(mixed,finish)==1,"unseasoned ingredients do not satisfy the finish target");
		var bottle=net.minecraft.world.item.alchemy.PotionContents.createItemStack(Items.POTION,net.minecraft.world.item.alchemy.Potions.WATER);
		check(CookingAllocation.waterBottle(bottle),"plain water allowed");
		bottle.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Mine"));
		check(!CookingAllocation.waterBottle(bottle),"customized water stays protected");
		h.succeed();
	}

	@GameTest public void everyBundledRecipe(GameTestHelper h) {
		var level=h.getLevel();
		var cabin=kitchen();
		var base=PocketDimension.cellCenter(cabin.cellIndex()).offset(CabinKitchen.space(cabin).minimum()).offset(1,1,1);
		var failures=new ArrayList<String>();
		var all=level.getServer().getRecipeManager().getRecipes().stream()
			.filter(r -> r.value() instanceof CookingRecipe || r.id().identifier().getNamespace().equals("portable_pocket_cabin"))
			.sorted(Comparator.comparing(r -> r.id().identifier())).toList();
		int cooked=0, seasoned=0;
		for (var holder : all) {
			var key=holder.id().identifier();
			try {
				if (holder.value() instanceof CookingRecipe recipe) {
					cook(level,cabin,base,key,recipe,false);
					cooked++;
					if (!recipe.tastes().isEmpty()) {
						cook(level,cabin,base,key,recipe,true);
						seasoned++;
					}
				} else if (holder.value() instanceof SmokingRecipe smoke) {
					var input=new SingleRecipeInput(sample(smoke.input()));
					check(smoke.matches(input,level) && !smoke.assemble(input).isEmpty(),"smoking");
				} else {
					var craft=(CraftingRecipe)holder.value();
					var info=craft.placementInfo();
					var grid=new ArrayList<ItemStack>();
					for (int index : info.slotsToIngredientIndex())
						grid.add(index<0 ? ItemStack.EMPTY : sample(info.ingredients().get(index)));
					int width=craft instanceof ShapedRecipe shape ? shape.getWidth() : Math.min(grid.size(),3);
					while (grid.size()%width!=0) grid.add(ItemStack.EMPTY);
					var input=CraftingInput.of(width,grid.size()/width,grid);
					check(craft.matches(input,level) && !craft.assemble(input).isEmpty(),"crafting");
				}
			} catch (RuntimeException e) {
				failures.add(key+" "+e);
				PortablePocketCabin.LOGGER.error("Catalog failure {}",key,e);
			}
		}
		PortablePocketCabin.LOGGER.info("Recipe audit: {} total, {} cooked, {} seasoned, {} failures",all.size(),cooked,seasoned,failures.size());
		h.assertTrue(failures.isEmpty(),failures.stream().limit(5).toList().toString());
		h.assertTrue(all.size()>=1003 && cooked>=956 && seasoned>=144,"Missing recipe data");
		h.succeed();
	}

	private static void cook(ServerLevel level,CabinRecord cabin,BlockPos base,Identifier key,CookingRecipe recipe,boolean season) {
		var kind=recipe.station();
		var pos=base.above();
		var below=level.getBlockState(base);
		var before=level.getBlockState(pos);
		var roof=level.getBlockState(pos.above());
		try {
			level.setBlockAndUpdate(base,(kind.heated() ? CookingBlocks.STOVE : Blocks.STONE).defaultBlockState());
			level.setBlockAndUpdate(pos.above(),(recipe.sun().orElse(true) ? Blocks.AIR : Blocks.STONE).defaultBlockState());
			level.setBlockAndUpdate(pos,RoomJobs.station(kind).defaultBlockState());
			if (recipe.requiresSushiMat()) level.setBlockAndUpdate(pos.above(),CookingBlocks.SUSHI_MAT.defaultBlockState());
			var supplies=new ArrayList<ItemStack>();
			for (var demand : CookbookAvailability.demands(recipe))
				supplies.add(CabinGardenRecipeGameTest.sample(demand.ingredient()).copyWithCount(demand.count()));
			check(CookbookAvailability.canMake(recipe,supplies),"cookbook rejects inputs");
			var storage=store(5);
			for (var supply : supplies) storage=RoomJobs.put(storage,supply);
			for (var item : List.of(CookingItems.KITCHEN_KNIFE,CookingItems.SPOON,CookingItems.PESTLE,CookingItems.SKEWER,
				Items.WATER_BUCKET,CookingItems.SUNFLOWER_OIL,Items.STICK,Items.COAL,Items.BLAZE_ROD))
				storage=RoomJobs.put(storage,new ItemStack(item,item==CookingItems.SUNFLOWER_OIL ? 3 : item.getDefaultMaxStackSize()));
			if (season) for (var item : BuiltInRegistries.ITEM)
				if (new ItemStack(item).is(Seasoning.SEASONINGS)) storage=RoomJobs.put(storage,new ItemStack(item));
			var target=recipe.result().create();
			var job=KitchenProduction.order(key,1,false);
			boolean scald=recipe.technique().equals("scalding_carcass");
			if (!scald) {
				var recipes=KitchenRecipes.of(level.getServer());
				storage=RoomJobs.put(storage,target.copyWithCount(10));
				storage=plans(storage).deposit(storage,recipes,key);
				check(storage!=null,"deposit");
				if (season) {
					var slot=plans(storage).slots().get(key);
					storage=KitchenPlans.save(storage,plans(storage).slot(key,new KitchenPlans.Slot(slot.held(),slot.rule(),true)));
				}
			}
			var ctx=new KitchenProduction(level,cabin,storage);
			KitchenProduction.Update loaded;
			if (scald) {
				var paid=RoomJobs.allocate(storage,CookbookAvailability.demands(recipe),RoomJobs.pool(storage));
				loaded=KitchenStation.start(ctx,job,new KitchenProduction.Step(key,recipe,paid,null),true);
			} else loaded=ctx.advance(job,true);
			if (!season && KitchenSeasoning.finishing(recipe)) {
				check(loaded.storage()==storage && loaded.status().startsWith("Enable seasoning"),"no-op counter finish");
				return;
			}
			check(loaded.job().batch().isPresent() && loaded.job().step().equals(key),loaded.status());
			var station=(CookingStationBlockEntity)level.getBlockEntity(pos);
			int quality=recipe.tastes().isEmpty() ? 0 : Seasoning.quality(recipe.tastes(),Seasoning.used(station,CookingMenu.Kind.of(kind).seasoningSlots));
			check(season ? quality>0 : quality==0,"unexpected seasoning "+quality);
			var spices=recipe.tastes().isEmpty() ? List.<ItemStack>of() : Seasoning.used(station,CookingMenu.Kind.of(kind).seasoningSlots);
			for (var spice : spices) {
				// Sugar can be both a mandatory ingredient and an optional seasoning.
				int moved=station.contents().stream().filter(stack -> ItemStack.isSameItemSameComponents(stack,spice))
					.mapToInt(ItemStack::getCount).sum();
				check(loaded.storage().count(spice)==storage.count(spice)-moved,"incorrect seasoning debit");
			}
			var output=Seasoning.apply(target,quality);
			var ctx2=new KitchenProduction(level,cabin,loaded.storage());
			// Long-duration racks and fermentation vessels support large elapsed-time updates.
			if (kind.timeStation()) {
				if (station instanceof SpotStationBlockEntity spots) spots.automate(level,recipe.time());
				else ((ProcessStationBlockEntity)station).process().tick(level,station,CookingInput.Liquid.NONE,Optional.empty(),recipe.time());
			}
			var update=loaded;
			for (int i=0;i<2+KitchenStation.duration(recipe)/20 && update.job()!=null;i++) {
				var last=update.job();
				update=KitchenStation.resume(ctx2,last,recipe,true);
				if (last.equals(update.job())) break;
			}
			check(update.job()==null && update.status().equals("Finished"),update.status()+" "+station.contents());
			check(update.storage().count(output)==loaded.storage().count(output)+output.getCount(),"wrong output "+output);
			check(station.isEmpty(),"leftovers "+station.contents());
			for (var extra : CookingProcess.leftovers(recipe,spices)) check(update.storage().count(extra.create())>=loaded.storage().count(extra.create())+extra.count(),"lost "+extra);
		} finally {
			if (level.getBlockEntity(pos) instanceof CookingStationBlockEntity station) station.clearContent();
			level.setBlockAndUpdate(pos,before);
			level.setBlockAndUpdate(pos.above(),roof);
			level.setBlockAndUpdate(base,below);
		}
	}
}
