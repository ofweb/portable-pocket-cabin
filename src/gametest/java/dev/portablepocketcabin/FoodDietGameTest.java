package dev.portablepocketcabin;

import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.Map;

import static dev.portablepocketcabin.FoodFamily.*;

public final class FoodDietGameTest {
	private static FoodBenefits.Profile serving(FoodSlot slot, Map<FoodFamily,Double> values) {
		return new FoodBenefits.Profile(slot, values, 1200, values.size(), 1, 5);
	}

	@GameTest
	public void playerSaveRejoinAndDeathKeepTheRightFoodState(GameTestHelper h) {
		var server = h.getLevel().getServer();
		var players = server.getPlayerList();
		var cookie = CommonListenerCookie.createInitial(
			new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "diet-test"), false);
		long now = server.overworld().getGameTime();
		var meal = serving(FoodSlot.MEAL, Map.of(DAIRY, 10., MUSHROOM, 20., SUGAR, 15.));
		// Exercise the real player file and JOIN hook twice with a fresh entity on each login.
		for (int login = 0; login < 2; login++) {
			var player = new ServerPlayer(server, server.overworld(), cookie.gameProfile(), cookie.clientInformation());
			// The login configuration phase normally loads the file before placeNewPlayer dispatches JOIN.
			if (login == 1) {
				var tag = players.loadPlayerData(player.nameAndId()).orElseThrow();
				player.load(TagValueInput.create(ProblemReporter.DISCARDING, server.registryAccess(), tag));
				h.assertTrue(FoodDiet.diet(player).slots().size() == 2, "Both servings were written before rejoin");
			}
			var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);
			var channel = new io.netty.channel.embedded.EmbeddedChannel(connection);
			players.placeNewPlayer(connection, player, cookie);
			try {
				if (login == 0) {
					FoodDiet.eat(player, serving(FoodSlot.DRINK, Map.of(CAFFEINE, 10.)), now - CookingStation.DAY);
					FoodDiet.eat(player, serving(FoodSlot.SNACK, Map.of(FISH, 10.)), now - 1400);
					FoodDiet.eat(player, meal, now - 601);
					h.assertTrue(player.getMaxHealth() == 22 && FoodDiet.value(player, SUGAR) == 15,
						"Seed a meal with a short energy boost before disconnect");
				} else {
					var diet = FoodDiet.diet(player);
					h.assertTrue(diet.slots().size() == 1 && diet.history().containsKey(FISH)
						&& !diet.history().containsKey(CAFFEINE), "Rejoin independently expires servings and day-old history");
					var saved = diet.slots().get(FoodSlot.MEAL);
					h.assertTrue(saved != null && saved.until() == now - 601 + 1320
						&& player.getMaxHealth() == 22 && FoodEffects.vision(player) == .2f
						&& FoodDiet.value(player, SUGAR) == 0, "Rejoin restores surviving effects without restarting timers");
					FoodDiet.restore(player);
					h.assertTrue(player.getMaxHealth() == 22, "Repeated restoration cannot stack modifiers");
					player = players.respawn(player, false, Entity.RemovalReason.KILLED);
					h.assertTrue(FoodDiet.diet(player).equals(FoodDiet.Diet.EMPTY) && FoodDiet.value(player, DAIRY) == 0
						&& player.getMaxHealth() == 20 && FoodEffects.vision(player) == 0, "Death clears diet and transient effects");
				}
			} finally {
				players.remove(player);
				channel.close();
			}
		}
		h.succeed();
	}

	@GameTest
	public void consumptionGrantsBenefitsAndReplacesOnlyItsSlot(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		for (var id : new String[]{"salmon_nigiri", "ratatouille", "sencha"}) {
			var food = new ItemStack(CookingPlants.item(id));
			food.get(DataComponents.CONSUMABLE).onConsume(h.getLevel(), player, food);
		}
		h.assertTrue(FoodDiet.diet(player).slots().size() == 3 && FoodDiet.value(player, FISH) > 0
			&& FoodDiet.value(player, VEGETABLE) > 0 && FoodDiet.value(player, CAFFEINE) > 0, "All three food slots activate");
		var apple = new ItemStack(Items.APPLE);
		apple.get(DataComponents.CONSUMABLE).onConsume(h.getLevel(), player, apple);
		h.assertTrue(FoodDiet.value(player, FISH) == 0 && FoodDiet.value(player, FRUIT) > 0
			&& FoodDiet.value(player, CAFFEINE) > 0 && FoodDiet.value(player, VEGETABLE) > 0, "Apple replaces only the sushi snack");
		h.assertTrue(FoodDiet.diet(player).history().containsKey(FISH), "Variety outlasts the serving");
		h.succeed();
	}

	@GameTest
	public void expiryRemovesRealPlayerModifiers(GameTestHelper h) {
		var player = h.makeMockServerPlayerInLevel();
		float baseHealth = player.getMaxHealth();
		var food = new FoodBenefits.Profile(FoodSlot.DRINK, Map.of(DAIRY, 10.0), 2, 1, 0, 0);
		FoodDiet.eat(player, food, player.level().getGameTime());
		h.assertTrue(player.getMaxHealth() == baseHealth + 2, "Dairy raises health");
		h.runAfterDelay(5, () -> {
			h.assertTrue(player.getMaxHealth() == baseHealth && FoodDiet.value(player, DAIRY) == 0,
				"Server tick clears expired modifiers");
			h.assertTrue(FoodDiet.diet(player).history().containsKey(DAIRY), "Variety remains");
			h.succeed();
		});
	}

	@GameTest
	public void stackingAndExpirySurviveSerialization(GameTestHelper h) {
		var state = FoodDiet.Diet.EMPTY.updated(0, serving(FoodSlot.MEAL, Map.of(GRAIN, 6.0, SUGAR, 10.0)))
			.updated(1, serving(FoodSlot.DRINK, Map.of(GRAIN, 12.0)))
			.updated(2, serving(FoodSlot.SNACK, Map.of(GRAIN, 8.0)));
		var saved = FoodDiet.Diet.CODEC.encodeStart(JsonOps.INSTANCE, state).getOrThrow();
		var read = FoodDiet.Diet.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
		h.assertTrue(read.equals(state) && read.combined(2).get(GRAIN) == 17.5, "Three contributions use 100%, 50%, 25%");
		h.assertTrue(read.nextChange(2) == 600 && !read.combined(600).containsKey(SUGAR), "Quick energy expires early");
		h.assertTrue(read.updated(1200, null).combined(1200).get(GRAIN) == 16, "Recompute after first slot expires");
		h.assertTrue(read.updated(1202, null).slots().isEmpty(), "All slots expire");
		h.assertTrue(read.updated(24002, null).equals(FoodDiet.Diet.EMPTY), "History fully expires");
		h.succeed();
	}

	@GameTest
	public void varietyRewardsDistinctFamiliesForOneDay(GameTestHelper h) {
		var values = new EnumMap<FoodFamily,Double>(FoodFamily.class);
		var diet = FoodDiet.Diet.EMPTY;
		for (int n = 1; n <= 10; n++) {
			values.put(FoodFamily.values()[n - 1], 5.0);
			diet = diet.updated(0, serving(FoodSlot.MEAL, values));
			int expected = new int[]{0,0,0,5,5,10,10,15,15,15,20}[n];
			h.assertTrue(diet.bonus() == expected && diet.slots().get(FoodSlot.MEAL).until() == 1200 + 12 * expected,
				"Duration for " + n + " different families");
			h.assertTrue(diet.hearts() == (n == 10 ? 2 : n >= 7 ? 1 : 0), "Hearts at " + n);
		}
		diet = diet.updated(200, serving(FoodSlot.SNACK, Map.of(FISH, 8.0))).updated(24000, null);
		h.assertTrue(diet.history().size() == 1 && diet.history().containsKey(FISH) && diet.hearts() == 0, "Rolling day");
		h.succeed();
	}
}
