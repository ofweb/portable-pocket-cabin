package dev.portablepocketcabin;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.List;
import java.util.UUID;

public final class CatCareMemoryGameTest {
	private static Cat reload(Cat cat, GameTestHelper helper) {
		var level = helper.getLevel();
		var output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
		cat.saveWithoutId(output);
		var copy = EntityTypes.CAT.create(level, EntitySpawnReason.LOAD);
		copy.load(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), output.buildResult()));
		return copy;
	}

	@GameTest
	public void householdCareHistory(GameTestHelper helper) {
		var level = helper.getLevel();
		var owner = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "cat_owner"));
		var resident = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "cat_resident"));
		var guest = FakePlayer.get(level, new GameProfile(UUID.randomUUID(), "cat_guest"));
		var registry = new CabinRegistry();
		var cabin = registry.create(owner.getUUID());
		var home = registry.addResident(cabin.uuid(), owner.getUUID(), resident.getUUID());
		var cat = reload(EntityTypes.CAT.create(level, EntitySpawnReason.COMMAND), helper);
		helper.assertTrue(CatCareMemory.recent(cat).isEmpty(), "Cats saved without an attachment start neutral");
		var nearby = List.<ServerPlayer>of(owner, resident, guest);
		// With the owner first, draw four just misses the resident until they provide care.
		helper.assertTrue(CatCareMemory.choose(cat, home, nearby, bound -> 4) == owner, "Neutral draw");
		CatCareMemory.remember(cat, home, owner.getUUID());
		CatCareMemory.remember(cat, home, resident.getUUID());
		CatCareMemory.remember(cat, home, guest.getUUID());
		cat = reload(cat, helper);
		helper.assertTrue(CatCareMemory.recent(cat).equals(List.of(owner.getUUID(),resident.getUUID())),
			"Entity save retains both household members and excludes guests");
		helper.assertTrue(CatCareMemory.choose(cat, home, nearby, bound -> 4) == resident, "Care affects approach");
		helper.assertTrue(CatCareMemory.choose(cat, home, nearby, bound -> bound - 1) == owner, "Both remain eligible");
		for (int i = 0; i < CatCareMemory.LIMIT + 3; i++) CatCareMemory.remember(cat, home, resident.getUUID());
		helper.assertTrue(CatCareMemory.recent(cat).size() == CatCareMemory.LIMIT
			&& !CatCareMemory.recent(cat).contains(owner.getUUID()), "Recent care replaces old events at the bound");
		// Exercise every possible draw across many save cycles without relying on random outcomes.
		for (int round = 0; round < 32; round++) {
			var carer = round % 2 == 0 ? owner : resident;
			for (int i = 0; i < CatCareMemory.LIMIT; i++) CatCareMemory.remember(cat, home, carer.getUUID());
			cat = reload(cat, helper);
			int chosen = 0;
			for (int draw = 0; draw < 8 + CatCareMemory.LIMIT; draw++) {
				int value = draw;
				if (CatCareMemory.choose(cat, home, nearby, bound -> value) == carer) chosen++;
			}
			helper.assertTrue(chosen == 4 + CatCareMemory.LIMIT, "Recent care shifts preference while preserving both chances");
		}
		home = registry.removeResident(home.uuid(), owner.getUUID(), resident.getUUID());
		helper.assertTrue(CatCareMemory.choose(cat, home, nearby, bound -> 0) == owner, "Membership overrides past care");
		helper.assertTrue(CatCareMemory.choose(cat, home, List.of(guest, resident), bound -> 0) == null,
			"Guests and former residents cannot be chosen");
		CatCareMemory.remember(cat, home, owner.getUUID());
		helper.assertTrue(CatCareMemory.recent(cat).equals(List.of(owner.getUUID())), "Prune former residents on next care");
		helper.succeed();
	}
}
