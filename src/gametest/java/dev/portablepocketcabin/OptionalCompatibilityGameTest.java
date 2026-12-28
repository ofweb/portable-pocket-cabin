package dev.portablepocketcabin;

import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.Identifier;

import java.util.ArrayList;
import java.util.UUID;

public final class OptionalCompatibilityGameTest {
	@GameTest
	public void optionalMaterialLossIsLocalToTheProfile(GameTestHelper h) {
		var woods = new ArrayList<CabinMaterialProfiles.WoodProfile>();
		var doors = new ArrayList<CabinMaterialProfiles.DoorProfile>();
		var id = PortablePocketCabin.id("test/door");
		var profile = new JsonObject();
		profile.addProperty("schema_version", 1);
		profile.addProperty("type", "door");
		profile.addProperty("door_ingredient", "minecraft:iron_door");
		profile.addProperty("door", "minecraft:iron_door");
		profile.addProperty("required_mod", "missing_cabin_test_mod");
		CabinMaterialProfiles.readProfile(id, profile, woods, doors);
		h.assertTrue(doors.isEmpty(), "A missing provider cannot activate a profile even when all items exist");
		profile.addProperty("required_mod", PortablePocketCabin.MOD_ID);
		CabinMaterialProfiles.readProfile(id, profile, woods, doors);
		profile.addProperty("door", "missing_cabin_test_mod:gone");
		CabinMaterialProfiles.readProfile(PortablePocketCabin.id("test/gone"), profile, woods, doors);
		h.assertTrue(doors.size() == 1 && doors.getFirst().selection().profileId().equals(id),
			"A missing optional block leaves previously loaded profiles intact");
		profile.remove("required_mod");
		boolean rejected = false;
		try {
			CabinMaterialProfiles.readProfile(id, profile, woods, doors);
		} catch (IllegalStateException expected) {
			rejected = expected.getMessage().contains("missing_cabin_test_mod:gone");
		}
		h.assertTrue(rejected, "Missing required blocks still fail reload with an actionable diagnostic");
		h.succeed();
	}

	@GameTest
	public void missingProfilesPreservePackedIdentityAndAttunement(GameTestHelper h) {
		var vanilla = CabinPalette.DEFAULT;
		h.assertTrue(CabinMaterialProfiles.deploymentProblem(vanilla).isEmpty(), "Vanilla palette works");
		var old = vanilla.floor();
		var missing = PortablePocketCabin.id("test/removed_wood");
		var wood = new CabinPalette.WoodSelection(missing, old.planks(), old.structuralWood(), old.stairs(), old.slab());
		var palette = new CabinPalette(wood, vanilla.walls(), vanilla.roof(), vanilla.door());
		var registry = new CabinRegistry();
		var attunement = registry.resolveWorldAttunement(new WorldAttunement(1, missing));
		var cabin = registry.create(UUID.randomUUID(), palette);
		var item = CabinItems.createBound(cabin, cabin.packedItemGeneration(), false);
		var encoded = CabinRegistry.CODEC.encodeStart(NbtOps.INSTANCE, registry).getOrThrow();
		var restored = CabinRegistry.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
		var saved = restored.find(cabin.uuid()).orElseThrow().palette();
		h.assertTrue(CabinMaterialProfiles.deploymentProblem(saved).orElseThrow().contains(missing.toString())
			&& saved.equals(palette) && CabinItems.binding(item).orElseThrow().palette().equals(saved)
			&& restored.resolveWorldAttunement(CabinUpgradeDefinitions.current().resolve(19L)).equals(attunement),
			"Missing profiles block placement without replacing the saved palette, kit identity or attunement");
		var changedDoor = new CabinPalette.DoorSelection(vanilla.door().profileId(), Identifier.withDefaultNamespace("oak_door"));
		h.assertTrue(CabinMaterialProfiles.deploymentProblem(new CabinPalette(old,old,old,changedDoor))
			.orElseThrow().contains(changedDoor.profileId().toString()), "Changed door block requires the original profile");
		h.succeed();
	}
}
