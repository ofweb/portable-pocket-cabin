package dev.portablepocketcabin;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;

/** Stable bowl contents and the last eight meals eaten by this individual cat. */
final class CatDiet {
	static final int EMPTY = 0, WATER = 1, STALE = 3, TREAT = 4, MAX = 14;
	private static final int LIMIT = 8;
	private static final AttachmentType<List<Integer>> MEALS = AttachmentRegistry.createPersistent(
		PortablePocketCabin.id("cat_meals"), Codec.intRange(2,MAX).listOf(0,LIMIT));

	// Old bowls stored every supper as 2. Keep those edible as cod.
	private record Meal(int id, Item item, String name, boolean fish) {}
	private static final List<Meal> MENU = List.of(
		new Meal(2,Items.COD,"cod",true),
		new Meal(5,Items.SALMON,"salmon",true),
		new Meal(6,Items.COOKED_COD,"cooked cod",true),
		new Meal(7,Items.COOKED_SALMON,"cooked salmon",true),
		new Meal(8,Butchery.ANCHOVY,"anchovy",true),
		new Meal(9,Butchery.HERRING,"herring",true),
		new Meal(10,Butchery.SKIPJACK_TUNA,"skipjack tuna",true),
		new Meal(11,Items.COOKED_CHICKEN,"cooked chicken",false),
		new Meal(12,Items.COOKED_RABBIT,"cooked rabbit",false),
		new Meal(13,Items.COOKED_BEEF,"steak",false),
		new Meal(14,Items.COOKED_MUTTON,"cooked mutton",false));

	static void register() {}

	static int serving(ItemStack stack) {
		if (stack.is(CatFurniture.TREAT)) return TREAT;
		for (var meal : MENU) if (stack.is(meal.item)) return meal.id;
		return EMPTY;
	}

	static String name(int id) {
		for (var meal : MENU) if (meal.id == id) return meal.name;
		return switch (id) {
			case WATER -> "Fresh water";
			case STALE -> "Stale water. Refresh with a water bucket.";
			case TREAT -> "Cat treat";
			default -> "Fill with water, fish, plain cooked meat or a cat treat.";
		};
	}

	static void ate(Cat cat, int id) {
		if (id < 2 || id == STALE || id == TREAT) return;
		var meals = new ArrayList<>(cat.getAttachedOrElse(MEALS,List.of()));
		if (meals.size() == LIMIT) meals.removeFirst();
		meals.add(id);
		cat.setAttached(MEALS,List.copyOf(meals));
	}

	static int favourite(Cat cat) {
		var meals = cat.getAttachedOrElse(MEALS,List.of());
		int best = EMPTY, count = 2;
		for (int id : meals) {
			int seen = java.util.Collections.frequency(meals,id);
			if (seen >= count) {
				best = id;
				count = seen;
			}
		}
		return best;
	}

	static String preference(Cat cat) {
		int favourite = favourite(cat);
		return favourite == EMPTY ? "Likes fish" : "Favourite food is " + name(favourite);
	}

	// Higher scores win. Leave equal scores in distance order.
	static int rank(int id, boolean drink, int favourite) {
		if (id == EMPTY) return 1;
		if (drink) return id == WATER ? 3 : id == STALE ? 2 : 0;
		if (id == TREAT) return 2;
		for (var meal : MENU) if (meal.id == id) return id == favourite ? 5 : meal.fish ? 4 : 3;
		return 0;
	}
}
