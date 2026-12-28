package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.commands.Commands;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeHolder;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Server-owned benefits. Game time keeps deadlines independent of sleep and dimension changes. */
public final class FoodDiet {
	private FoodDiet() {}

	private static final Codec<FoodFamily> FAMILY = Codec.STRING.xmap(FoodFamily::valueOf, FoodFamily::name);
	private static final Codec<FoodSlot> SLOT = Codec.STRING.xmap(FoodSlot::valueOf, FoodSlot::name);

	record Serving(long until, long sugarUntil, Map<FoodFamily, Double> values) {
		static final Codec<Serving> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.fieldOf("until").forGetter(Serving::until),
			Codec.LONG.fieldOf("sugarUntil").forGetter(Serving::sugarUntil),
			Codec.unboundedMap(FAMILY, Codec.doubleRange(0, 1000)).fieldOf("values").forGetter(Serving::values)
		).apply(i, Serving::new));
	}

	record Diet(Map<FoodSlot, Serving> slots, Map<FoodFamily, Long> history) {
		static final Diet EMPTY = new Diet(Map.of(), Map.of());
		static final Codec<Diet> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.unboundedMap(SLOT, Serving.CODEC).fieldOf("slots").forGetter(Diet::slots),
			Codec.unboundedMap(FAMILY, Codec.LONG).fieldOf("history").forGetter(Diet::history)
		).apply(i, Diet::new));

		int bonus() {
			return durationBonus(history.size());
		}

		private static int durationBonus(int n) {
			return n >= 10 ? 20 : n >= 7 ? 15 : n >= 5 ? 10 : n >= 3 ? 5 : 0;
		}

		int hearts() {
			return history.size() >= 10 ? 2 : history.size() >= 7 ? 1 : 0;
		}

		Diet updated(long now, FoodBenefits.Profile food) {
			var recent = new EnumMap<FoodFamily, Long>(FoodFamily.class);
			history.forEach((family, expiry) -> {
				if (expiry > now) recent.put(family, expiry);
			});
			var active = new EnumMap<FoodSlot, Serving>(FoodSlot.class);
			slots.forEach((slot, serving) -> {
				if (serving.until > now) active.put(slot, serving);
			});
			if (food != null) {
				for (var family : food.values().keySet()) recent.put(family, now + CookingStation.DAY);
				long duration = food.ticks() * (100L + durationBonus(recent.size())) / 100;
				active.put(food.slot(), new Serving(now + duration, now + 600, Map.copyOf(food.values())));
			}
			return new Diet(Map.copyOf(active), Map.copyOf(recent));
		}

		// Strongest contribution counts in full, then half, then a quarter, independent of eating order.
		Map<FoodFamily, Double> combined(long now) {
			var result = new EnumMap<FoodFamily, Double>(FoodFamily.class);
			for (var family : FoodFamily.values()) {
				double first = 0, second = 0, third = 0;
				for (var serving : slots.values()) {
					if (serving.until <= now || (family == FoodFamily.SUGAR && serving.sugarUntil <= now)) continue;
					double v = serving.values.getOrDefault(family, 0.0);
					if (v > first) { third = second; second = first; first = v; }
					else if (v > second) { third = second; second = v; }
					else third = Math.max(third, v);
				}
				if (first > 0) result.put(family, first + second / 2 + third / 4);
			}
			return Map.copyOf(result);
		}

		long nextChange(long now) {
			long next = Long.MAX_VALUE;
			for (long expiry : history.values()) next = Math.min(next, expiry);
			for (var meal : slots.values()) {
				next = Math.min(next, meal.until);
				if (meal.values.containsKey(FoodFamily.SUGAR) && meal.sugarUntil > now) next = Math.min(next, meal.sugarUntil);
			}
			return next;
		}
	}

	private record Active(long next, Map<FoodFamily, Double> values) {}
	private static final AttachmentType<Diet> SAVED = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("food_diet"), Diet.CODEC);
	private static final AttachmentType<Active> ACTIVE = AttachmentRegistry.create(PortablePocketCabin.id("food_active"));
	private static List<CookingRecipe> recipes;

	static void register() {
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> recipes = null);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> recipes = null);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> restore(handler.player));
		ServerPlayerEvents.AFTER_RESPAWN.register((before, after, alive) -> restore(after));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			long now = server.overworld().getGameTime();
			for (var player : server.getPlayerList().getPlayers()) {
				var active = player.getAttached(ACTIVE);
				if (active != null && active.next <= now) restore(player);
			}
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
			dispatcher.register(Commands.literal("diet").executes(context -> show(context.getSource().getPlayerOrException()))));
	}

	static Diet diet(ServerPlayer player) {
		return player.getAttachedOrElse(SAVED, Diet.EMPTY);
	}

	static void restore(ServerPlayer player) {
		long now = player.level().getGameTime();
		apply(player, diet(player).updated(now, null), now);
	}

	public static void consume(ServerPlayer player, ItemStack stack) {
		if (!stack.has(DataComponents.FOOD)) return;
		if (recipes == null) recipes = CookbookAvailability.recipes(player.level().getServer().getRecipeManager().getRecipes())
			.stream().map(RecipeHolder::value).toList();
		var profile = FoodBenefits.describe(stack, recipes);
		if (!profile.values().isEmpty()) eat(player, profile, player.level().getGameTime());
	}

	static void eat(ServerPlayer player, FoodBenefits.Profile food, long now) {
		var diet = diet(player).updated(now, food);
		apply(player, diet, now);
		if (food.values().containsKey(FoodFamily.CHOCOLATE))
			FoodEffects.chocolate(player, value(player, FoodFamily.CHOCOLATE));
	}

	private static void apply(ServerPlayer player, Diet diet, long now) {
		var values = diet.combined(now);
		player.setAttached(SAVED, diet);
		player.setAttached(ACTIVE, new Active(diet.nextChange(now), values));
		FoodEffects.apply(player, values, diet.hearts());
	}

	public static double value(Player player, FoodFamily family) {
		var active = player.getAttached(ACTIVE);
		return active == null ? 0 : active.values.getOrDefault(family, 0.0);
	}

	private static int show(ServerPlayer player) {
		var diet = diet(player);
		long now = player.level().getGameTime();
		player.sendSystemMessage(Component.translatable("command.portable_pocket_cabin.diet",
			diet.history.size(), diet.bonus(), diet.hearts()).withStyle(net.minecraft.ChatFormatting.GOLD));
		var timers = Component.empty();
		for (var slot : FoodSlot.values()) {
			var meal = diet.slots.get(slot);
			if (meal == null) continue;
			long seconds = Math.max(0, meal.until - now + 19) / 20;
			var line = Component.translatable("food_slot.portable_pocket_cabin." + slot.name().toLowerCase(Locale.ROOT))
				.append(String.format(Locale.ROOT, " %d:%02d", seconds / 60, seconds % 60));
			if (!timers.getSiblings().isEmpty()) timers.append("  ·  ");
			timers.append(line);
		}
		if (!timers.getSiblings().isEmpty()) player.sendSystemMessage(timers.withStyle(net.minecraft.ChatFormatting.AQUA));
		var effects = Component.empty();
		for (var family : FoodFamily.values()) {
			double amount = value(player, family);
			if (amount <= 0 || family == FoodFamily.SPICE || family == FoodFamily.HERB) continue;
			if (!effects.getSiblings().isEmpty()) effects.append("  ·  ");
			effects.append(Component.translatable("benefit.portable_pocket_cabin." + family.name().toLowerCase(Locale.ROOT)));
			if (family == FoodFamily.DAIRY || family == FoodFamily.CHOCOLATE)
				effects.append(String.format(Locale.ROOT, " +%.1f HP", amount / 5));
			else effects.append(String.format(Locale.ROOT, " +%.1f%%", amount));
		}
		if (!effects.getSiblings().isEmpty()) player.sendSystemMessage(effects);
		return 1;
	}
}
