package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

public final class CabinLoungeGameTest {
	@GameTest
	public void bothOwnersConfirmAndExpiredOrChangedInvitesFail(GameTestHelper helper) {
		var data = new CabinLoungeData(List.of());
		var host = UUID.randomUUID();
		var guest = UUID.randomUUID();
		var another = UUID.randomUUID();
		helper.assertTrue(!data.invite(host, host, 1), "No self connections");
		helper.assertTrue(data.invite(host, guest, 1) && data.address(host) < 0, "Invitation alone creates no lounge");
		helper.assertTrue(data.accept(host, "A", another, "B", 2) < 0, "Only the invited owner can accept");
		helper.assertTrue(data.accept(host, "A", guest, "B", 2401) < 0, "An old invitation expires");
		data.invite(host, guest, 3000);
		int index = data.accept(host, "A", guest, "B", 3001);
		helper.assertTrue(index == 0 && data.address(guest) == index && !data.invite(another, guest, 3100),
			"The first pair creates one permanent address and a cabin joins only one lounge");
		data.invite(host, another, 3200);
		data.leave(guest);
		helper.assertTrue(data.accept(host, "A", another, "C", 3250) < 0, "Membership changed after invitation");
		helper.assertTrue(data.hall(index).members().size() == 1, "The remaining owner keeps the lounge");
		data.leave(host);
		helper.assertTrue(!data.restore(index, guest, "B") && data.restore(index, host, "A"),
			"Only the last owner can reclaim the archived room");
		helper.succeed();
	}

	@GameTest
	public void membershipAndDoorSlotsSurviveReloadWithoutMovingOtherDoors(GameTestHelper helper) {
		var data = new CabinLoungeData(List.of());
		var host = UUID.randomUUID();
		for (int slot = 1; slot < CabinLoungeData.CAPACITY; slot++) {
			var guest = UUID.randomUUID();
			helper.assertTrue(data.invite(host, guest, 0) && data.accept(host, "A", guest, "B" + slot, 1) == 0,
				"New owners can accept invitations to an existing lounge");
			var door = CabinLoungeRoom.door(0, slot);
			helper.assertTrue(CabinLoungeRoom.address(door) == 0 && CabinLoungeRoom.shell(0, door)
				&& CabinLoungeRoom.shell(0, CabinLoungeRoom.mailbox(0, slot)), "Doors and mail access are protected");
		}
		helper.assertTrue(!data.invite(host, UUID.randomUUID(), 2), "A full lounge has no more doorways");
		var last = data.hall(0).at(7);
		data.leave(data.hall(0).at(2).cabin());
		var guest = UUID.randomUUID();
		data.invite(host, guest, 3);
		var saved = CabinLoungeData.CODEC.encodeStart(NbtOps.INSTANCE, data).getOrThrow();
		var restored = CabinLoungeData.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow();
		helper.assertTrue(restored.hall(0).equals(data.hall(0)) && restored.address(last.cabin()) == 0,
			"Door addresses survive a restart");
		helper.assertTrue(restored.accept(host, "A", guest, "C", 4) < 0, "Old requests do not survive restart");
		restored.invite(host, guest, 5);
		restored.accept(host, "A", guest, "C", 6);
		helper.assertTrue(restored.hall(0).at(2).cabin().equals(guest) && restored.hall(0).at(7).equals(last),
			"Only the vacant doorway changes");
		var center = CabinLoungeRoom.center(0).above();
		helper.assertTrue(PocketDimension.cellIndexAt(center).isEmpty() && !CabinLoungeRoom.shell(0, center),
			"Shared building space is outside every private cabin");
		helper.succeed();
	}

	@GameTest
	public void loungePurchasePersistsAndEastDoorMovesWithExpansion(GameTestHelper helper) {
		var registry = new CabinRegistry();
		UUID owner = UUID.randomUUID();
		var cabin = registry.create(owner);
		registry.beginDeployment(cabin.uuid(), owner, new CabinExterior(Level.OVERWORLD, new BlockPos(0, 100, 0), Direction.NORTH));
		registry.markInteriorGenerated(cabin.uuid());
		registry.finishDeployment(cabin.uuid());
		var target = CabinUpgradeState.Target.lounge();
		var attunement = new WorldAttunement(1, CabinPalette.DEFAULT.walls().profileId());
		var defs = CabinUpgradeDefinitions.current();
		helper.assertTrue(CabinUpgradeCatalog.offer(cabin, target, attunement, defs).isEmpty(), "First expand to 5x5");
		cabin = registry.expandGeneralSpace(cabin.uuid(), owner, 3, 5, 21);
		var requirements = CabinUpgradeCatalog.offer(cabin, target, attunement, defs).orElseThrow().requirements();
		var stacks = requirements.stream().map(r -> new ItemStack(BuiltInRegistries.ITEM.getOptional(r.itemId()).orElseThrow(), r.count())).toList();
		var install = new CabinUpgradeState.Installation(UUID.randomUUID(), target, 0, 1);
		registry.updateUpgradeState(cabin.uuid(), cabin.upgrades().withFund(new CabinUpgradeState.Fund(target, requirements, stacks)).withInstallation(install));
		cabin = registry.completeUpgradeInstallation(cabin.uuid(), install.operationId());
		var door = CabinLoungeRoom.wingDoor(cabin);
		helper.assertTrue(CabinCorridorLayout.isShell(cabin, door) && CabinCorridorLayout.isShell(cabin, door.above()),
			"Both door halves lie in the protected east wall");
		helper.assertTrue(CabinCorridors.expansionDestinations(cabin).get(door).equals(door.east()), "Expansion moves the door with the corridor");
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored = CabinRegistry.CODEC.parse(ops, CabinRegistry.CODEC.encodeStart(ops, registry).getOrThrow()).getOrThrow();
		cabin = restored.expandGeneralSpace(cabin.uuid(), owner, 5, 7, 21);
		helper.assertTrue(cabin.progression().lounge() && CabinLoungeRoom.wingDoor(cabin).equals(door.east())
			&& CabinUpgradeCatalog.offer(cabin, target, attunement, defs).orElseThrow().complete(),
			"The connection upgrade is permanent through saves and growth");
		helper.succeed();
	}
}
