package dev.portablepocketcabin;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.GsonHelper;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public final class ReleaseChecksGameTest {
	private static JsonObject defaults() throws Exception {
		try (var stream = ReleaseChecksGameTest.class.getResourceAsStream(
			"/data/portable_pocket_cabin/portable_pocket_cabin/progression/default.json")) {
			return GsonHelper.parse(new InputStreamReader(stream, StandardCharsets.UTF_8));
		}
	}

	private static void reject(GameTestHelper h, JsonObject json, String reason) {
		var original = CabinUpgradeDefinitions.current();
		try {
			CabinUpgradeDefinitions.parse(json);
		} catch (IllegalArgumentException | IllegalStateException expected) {
			h.assertTrue(expected.getMessage().contains(reason), "Identify invalid progression field or item " + reason);
			h.assertTrue(CabinUpgradeDefinitions.current() == original, "Keep active prices during preparation");
			return;
		}
		h.fail("Accepted an invalid progression definition for " + reason);
	}

	@GameTest
	public void progressionRejectsAmbiguousTargets(GameTestHelper h) throws Exception {
		var json = defaults();
		var expansions = json.getAsJsonArray("general_expansions");
		var duplicate = expansions.get(0).getAsJsonObject().deepCopy();
		duplicate.getAsJsonArray("ingredients").get(0).getAsJsonObject().addProperty("count", 1);
		expansions.add(duplicate);
		reject(h, json, "target_size");
		json = defaults();
		var tiers = json.getAsJsonArray("window_tiers");
		tiers.add(tiers.get(0).deepCopy());
		reject(h, json, "target_tier");
		h.succeed();
	}

	@GameTest
	public void invalidPricesFailBeforeOpeningAMenu(GameTestHelper h) throws Exception {
		var json = defaults();
		var cost = json.getAsJsonArray("window_base").get(0).getAsJsonObject();
		for (var count : new Number[] { 1.5, 4294967297L }) {
			cost.addProperty("count", count);
			reject(h, json, "count");
		}
		cost.addProperty("count", 16);
		cost.addProperty("item", "missing_cabin_test_mod:gone");
		reject(h, json, "missing_cabin_test_mod:gone");
		cost.addProperty("item", "minecraft:glass_pane");
		h.assertTrue(CabinUpgradeDefinitions.parse(json).windowIngredients(1).getFirst().count() == 16,
			"A corrected datapack must be usable immediately");
		h.succeed();
	}
}
