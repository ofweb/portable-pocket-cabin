package dev.portablepocketcabin;

import dev.portablepocketcabin.HouseCatGoal.Mood;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static dev.portablepocketcabin.CatRequest.Result.*;

/** Run inside a real 5x5 cabin so membership, bowls, navigation and writes all use the pocket world. */
final class CatRequestTest {
	private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }

	static void run(ServerPlayer owner, CabinRecord cabin, Cat cat, BlockPos center) {
		var level = owner.level();
		var original = cat.position();
		var playerPos = owner.position();
		var near = center.east();
		var far = center.west(2);
		var oldNear = level.getBlockState(near);
		var oldFar = level.getBlockState(far);
		var empty = CatFurniture.BOWL.defaultBlockState();
		var water = empty.setValue(CatFurniture.CONTENTS,1);
		var food = empty.setValue(CatFurniture.CONTENTS,2);
		try {
			owner.setPos(center.getX()+.5,center.getY(),center.getZ()+1.5);
			cat.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
			level.setBlockAndUpdate(near,water);
			level.setBlockAndUpdate(far,food);
			var pets = CatRequest.plan(level,cabin,cat,owner,0,Mood.PETS);
			var treat = CatRequest.plan(level,cabin,cat,owner,0,Mood.TREAT);
			var meal = CatRequest.plan(level,cabin,cat,owner,0,Mood.FOOD);
			var drink = CatRequest.plan(level,cabin,cat,owner,0,Mood.WATER);
			var snack = new ItemStack(CatFurniture.TREAT);
			var fish = new ItemStack(Items.COD);
			check(pets.mood == Mood.PETS && pets.bowl == null && pets.accepts(ItemStack.EMPTY),"Still asks for pets with two bowls");
			check(treat.accepts(snack) && !treat.accepts(fish) && !meal.accepts(snack) && meal.accepts(fish),"Treats and fish have distinct responses");
			check(!drink.accepts(fish) && !drink.accepts(snack),"Water request never consumes hand-held food");
			check(near.equals(drink.bowl) && far.equals(meal.bowl),"Pick matching filled bowl beyond the nearer wrong bowl");
			check(treat.tick(level,cabin,cat,10)==WAITING && cat.isInSittingPose(),"Sit for a treat");
			HouseCatClientTest.expectAction(cat,CatMotion.Action.BEG);
			check(pets.tick(level,cabin,cat,10)==WAITING && !cat.isInSittingPose(),"Stand for pets");
			HouseCatClientTest.expectAction(cat,CatMotion.Action.ROLL);
			check(meal.tick(level,cabin,cat,10)==WAITING,"Start leading the player");
			check(meal.tick(level,cabin,cat,40)==WAITING && cat.getLookControl().getWantedZ()==owner.getZ(),"Pause to look back");
			cat.setPos(center.getX()-.5,center.getY(),center.getZ()+.5);
			level.setBlockAndUpdate(far,water);
			check(meal.tick(level,cabin,cat,50)==FINISHED && level.getBlockState(far)==water,"Never eat a changed serving");
			cat.setPos(center.getX()+.5,center.getY(),center.getZ()+.5);
			check(drink.tick(level,cabin,cat,10)==WAITING,"Look back before drinking");
			check(drink.tick(level,cabin,cat,20)==ATE && level.getBlockState(near)==empty,"Drink exactly once");
			level.setBlockAndUpdate(near,water);
			check(drink.tick(level,cabin,cat,30)==FINISHED && level.getBlockState(near)==water,"Preserve immediate refill");
			level.setBlockAndUpdate(near,empty);
			var waiting = CatRequest.plan(level,cabin,cat,owner,100,Mood.FOOD);
			check(near.equals(waiting.bowl) && waiting.tick(level,cabin,cat,110)==WAITING,"Wait at an empty bowl");
			check(waiting.tick(level,cabin,cat,120)==WAITING && cat.isInSittingPose(),"Sit while asking for fish");
			level.setBlockAndUpdate(near,food);
			check(waiting.tick(level,cabin,cat,130)==ATE && level.getBlockState(near)==empty,"Respond to a new serving");
			var ignored = CatRequest.plan(level,cabin,cat,owner,200,Mood.FOOD);
			ignored.tick(level,cabin,cat,210);
			level.setBlockAndUpdate(near,food);
			check(ignored.tick(level,cabin,cat,200+CatRequest.DURATION)==FINISHED && level.getBlockState(near)==food,"Timeout precedes consumption");
			var removed = CatRequest.plan(level,cabin,cat,owner,500,Mood.FOOD);
			level.setBlockAndUpdate(near,Blocks.AIR.defaultBlockState());
			check(removed.tick(level,cabin,cat,510)==FINISHED,"Stop when bowl disappears");
			level.setBlockAndUpdate(far,Blocks.AIR.defaultBlockState());
			check(CatRequest.plan(level,cabin,cat,owner,600,Mood.WATER).mood == Mood.PETS,"No bowl is required to keep a cat");

			var stale = empty.setValue(CatFurniture.CONTENTS,CatDiet.STALE);
			level.setBlockAndUpdate(near,stale);
			level.setBlockAndUpdate(far,empty);
			var thirsty = CatRequest.plan(level,cabin,cat,owner,700,Mood.WATER);
			check(near.equals(thirsty.bowl),"Ask to refresh stale water before filling another bowl");
			check(thirsty.tick(level,cabin,cat,710)==WAITING && thirsty.tick(level,cabin,cat,720)==WAITING
				&& level.getBlockState(near)==stale,"Never drink stale water");
			CatFurniture.use(owner,near,new ItemStack(Items.WATER_BUCKET));
			check(level.getBlockState(near)==water && thirsty.tick(level,cabin,cat,730)==ATE,"Drink after a refresh");
			check(!CatFurniture.food(new ItemStack(Items.PUFFERFISH)) && !CatFurniture.food(new ItemStack(Items.COOKIE)),
				"Reject unsafe foods");
			var chicken = new ItemStack(Items.COOKED_CHICKEN);
			int meat = CatDiet.serving(chicken);
			check(meat != 0 && CatDiet.serving(new ItemStack(Items.SALMON)) != CatDiet.serving(fish),"Recognise distinct meals");
			CatFurniture.use(owner,near,chicken);
			level.setBlockAndUpdate(far,food);
			check(level.getBlockState(near).getValue(CatFurniture.CONTENTS)==meat,"Bowl remembers chicken");
			check(far.equals(CatRequest.plan(level,cabin,cat,owner,800,Mood.FOOD).bowl),"Fish wins initially");
			CatDiet.ate(cat,meat);
			level.setBlockAndUpdate(far,empty);
			var supper = CatRequest.plan(level,cabin,cat,owner,900,Mood.FOOD);
			supper.tick(level,cabin,cat,910);
			check(supper.tick(level,cabin,cat,920)==ATE && CatDiet.favourite(cat)==meat,"Bowl meal teaches a preference");
			level.setBlockAndUpdate(near,food);
			level.setBlockAndUpdate(far,empty.setValue(CatFurniture.CONTENTS,meat));
			check(far.equals(CatRequest.plan(level,cabin,cat,owner,1000,Mood.FOOD).bowl),"Learned preference beats closer fish");
			for (int i=0;i<8;i++) CatDiet.ate(cat,CatDiet.serving(fish));
			check(CatDiet.favourite(cat)==CatDiet.serving(fish),"Preferences can change");
		} finally {
			level.setBlockAndUpdate(near,oldNear);
			level.setBlockAndUpdate(far,oldFar);
			cat.getNavigation().stop();
			cat.setInSittingPose(false);
			cat.setPos(original);
			owner.setPos(playerPos);
		}
	}
}
