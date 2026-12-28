package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.projectile.arrow.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;

import java.util.Map;

import static dev.portablepocketcabin.FoodFamily.*;
import static net.minecraft.world.entity.ai.attributes.Attributes.*;

public final class FoodEffectsGameTest {
	private static void feed(ServerPlayer player, Map<FoodFamily, Double> values) {
		FoodDiet.eat(player, new FoodBenefits.Profile(FoodSlot.MEAL, values, 600, 1, 0, 0), player.level().getGameTime());
	}

	@GameTest
	public void temporaryAttributesAndVision(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		double speed = player.getAttributeValue(MOVEMENT_SPEED);
		double attack = player.getAttributeValue(ATTACK_DAMAGE);
		double jump = player.getAttributeValue(JUMP_STRENGTH);
		var food = Map.of(RED_MEAT, 20., FISH, 25., SHELLFISH, 10., POULTRY, 20., PORK, 20., MUSHROOM, 20.);
		feed(player, food);
		feed(player, food);
		h.assertTrue(Math.abs(player.getAttributeValue(MOVEMENT_SPEED) - speed * 1.2) < .001, "Same food does not stack");
		h.assertTrue(player.getAttributeValue(ATTACK_DAMAGE) > attack && player.getAttributeValue(JUMP_STRENGTH) > jump, "Attack and jump");
		h.assertTrue(player.getAttributeValue(OXYGEN_BONUS) > 0 && player.getAttributeValue(WATER_MOVEMENT_EFFICIENCY) > 0, "Aquatic");
		h.assertTrue(player.getAttributeValue(BLOCK_BREAK_SPEED) > 1 && player.getAttributeValue(KNOCKBACK_RESISTANCE) > 0, "Mining and defence");
		h.assertTrue(FoodEffects.vision(player) == .2f, "Vision");
		feed(player, Map.of(DAIRY, 20.));
		h.assertTrue(player.getMaxHealth() == 26, "Dairy and seventh family each add health");
		h.assertTrue(player.getAttributeValue(MOVEMENT_SPEED) == speed && FoodEffects.vision(player) == 0, "Replaced meal clears effects");
		h.succeed();
	}

	@GameTest
	public void toolSwingAndProjectileSpread(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		double empty = player.getAttributeValue(ATTACK_SPEED);
		var arrow = new Arrow(h.getLevel(), player, new ItemStack(Items.ARROW), new ItemStack(Items.BOW));
		arrow.getRandom().setSeed(123);
		double initial = arrow.getMovementToShoot(1, 0, 0, 1, 1).y;
		feed(player, Map.of(SHELLFISH, 25., NUT, 25.));
		arrow.getRandom().setSeed(123);
		double aimed = arrow.getMovementToShoot(1, 0, 0, 1, 1).y;
		h.assertTrue(Math.abs(aimed - .75 * initial) < .000001 && initial != 0, "Reduced launch spread");
		h.assertTrue(player.getAttributeValue(ATTACK_SPEED) == empty, "Empty hand unaffected");
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_PICKAXE));
		player.doTick();
		double quicker = player.getAttributeValue(ATTACK_SPEED);
		feed(player, Map.of(LEAF, 25.));
		h.assertTrue(Math.abs(quicker - player.getAttributeValue(ATTACK_SPEED) * 1.25) < .001, "Tool swing improves");
		feed(player, Map.of(SHELLFISH, 25.));
		player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
		player.doTick();
		h.assertTrue(player.getAttributeValue(ATTACK_SPEED) == empty, "Unequipping removes swing bonus");
		h.succeed();
	}

	@GameTest
	public void chocolateDoesNotTopUpVanillaAbsorption(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600));
		player.setAbsorptionAmount(1);
		feed(player, Map.of(CHOCOLATE, 10.));
		feed(player, Map.of(CHOCOLATE, 10.));
		h.assertTrue(player.getAbsorptionAmount() == 3, "Chocolate cannot refill spent golden apple hearts");
		player.setAbsorptionAmount(2);
		FoodDiet.restore(player);
		h.assertTrue(player.getAbsorptionAmount() == 2, "Restore never grants new absorption");
		feed(player, Map.of(GRAIN, 10.));
		h.assertTrue(player.getAbsorptionAmount() == 1, "Only unspent chocolate hearts expire");
		h.succeed();
	}

	@GameTest
	public void foodChangesHealingExhaustionAndIncomingDebuffs(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		player.setGameMode(GameType.SURVIVAL);
		feed(player, Map.of(GRAIN, 25., VEGETABLE, 25., CAFFEINE, 25., FRUIT, 25., ROOT, 25., EGG, 25.));
		player.setHealth(10);
		player.heal(4);
		h.assertTrue(player.getHealth() == 15, "Fruit improves healing");
		player.causeFoodExhaustion(5);
		var food = player.getFoodData();
		food.setSaturation(2);
		food.tick(player);
		h.assertTrue(food.getSaturationLevel() == 2, "Grain keeps exhaustion below threshold");
		player.causeFoodExhaustion(1);
		food.tick(player);
		h.assertTrue(food.getSaturationLevel() == 1, "Exhaustion still accumulates");
		player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 200));
		player.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
		player.addEffect(new MobEffectInstance(MobEffects.HASTE, 200));
		h.assertTrue(player.getEffect(MobEffects.MINING_FATIGUE).getDuration() == 100, "Caffeine complements immunity");
		h.assertTrue(player.getEffect(MobEffects.POISON).getDuration() == 150, "Immunity shortens poison");
		h.assertTrue(player.getEffect(MobEffects.HASTE).getDuration() == 200, "Positive effects preserved");
		player.hurtServer(h.getLevel(), player.damageSources().generic(), 4);
		h.assertTrue(player.getHealth() == 12, "Root vegetables reduce damage, health is " + player.getHealth());
		player.heal(4);
		h.assertTrue(player.getHealth() == 18, "Egg improves recent recovery");
		h.succeed();
	}

	@GameTest
	public void greensBoostRegenerationAndLegumesHelpSprinting(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		player.connection.handleAcceptPlayerLoad(new net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket());
		player.setGameMode(GameType.SURVIVAL);
		double base = player.getAttributeValue(MOVEMENT_SPEED);
		feed(player, Map.of(LEAF, 25., LEGUME, 25., SUGAR, 10.));
		h.assertTrue(Math.abs(player.getAttributeValue(MOVEMENT_SPEED) - base * 1.1) < .001, "Sugar boosts speed");
		var food = player.getFoodData();
		food.setSaturation(7);
		player.setSprinting(true);
		player.causeFoodExhaustion(5);
		food.tick(player);
		h.assertTrue(food.getSaturationLevel() == 7, "Sprinting saves 25% of exhaustion");
		player.setSprinting(false);
		player.causeFoodExhaustion(.3f);
		food.tick(player);
		h.assertTrue(food.getSaturationLevel() == 6, "Walking exhaustion is unchanged");
		player.setHealth(10);
		for (int i = 0; i < 10; i++) food.tick(player);
		h.assertTrue(player.getHealth() == 11.25f, "Greens raise a natural healing pulse by 25%");
		h.succeed();
	}
}
