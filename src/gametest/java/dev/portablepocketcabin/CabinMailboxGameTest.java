package dev.portablepocketcabin;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class CabinMailboxGameTest {
	@GameTest
	public void mailAndPlayerQuantitiesChangeTogether(GameTestHelper helper) {
		var player = new ArrayList<>(Collections.nCopies(41, ItemStack.EMPTY));
		var paper = new ItemStack(Items.PAPER, 7);
		paper.set(DataComponents.CUSTOM_NAME, Component.literal("To the cabin owner"));
		player.set(35, paper);
		var sent = CabinMail.EMPTY.transfer(player, false, 35, 5).orElseThrow();
		helper.assertTrue(sent.inventory().get(35).getCount() == 2 && paper.getCount() == 7, "Planning leaves the source untouched");
		var storage = new CabinStorageState(true, 1, List.of()).withMail(sent.mail());
		storage = storage.deposit(new ItemStack(Items.PAPER), 1).state().upgrade(2);
		var ops = helper.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
		var restored = CabinStorageState.CODEC.parse(ops, CabinStorageState.CODEC.encodeStart(ops, storage).getOrThrow()).getOrThrow();
		helper.assertTrue(restored.stacks().size() == 1 && ItemStack.matches(restored.mail().contents().getFirst(),
			paper.copyWithCount(5)), "Mail survives storage upgrades and save without mixing with storage");
		var collected = restored.mail().transfer(sent.inventory(), true, 0, 1).orElseThrow();
		helper.assertTrue(collected.mail().contents().getFirst().getCount() == 4 && collected.inventory().get(35).getCount() == 3,
			"The owner can collect exactly one");
		helper.assertTrue(collected.mail().transfer(collected.inventory(), true, 0, 5).isEmpty(),
			"A stale request cannot overdraw an earlier delivery");
		helper.succeed();
	}

	@GameTest
	public void aFullDestinationRejectsTheWholeTransfer(GameTestHelper helper) {
		var stacks = new ArrayList<>(Collections.nCopies(27, new ItemStack(Items.COBBLESTONE, 64)));
		stacks.set(0, new ItemStack(Items.PAPER, 63));
		var mail = new CabinMail(stacks);
		var inventory = new ArrayList<>(Collections.nCopies(36, new ItemStack(Items.DIRT, 64)));
		inventory.set(0, new ItemStack(Items.PAPER, 63));
		helper.assertTrue(mail.transfer(inventory, false, 0, 2).isEmpty() && mail.transfer(inventory, true, 0, 2).isEmpty(),
			"No partial transfer if only one item would fit");
		helper.assertTrue(mail.contents().getFirst().getCount() == 63 && inventory.getFirst().getCount() == 63, "No items lost");
		helper.assertTrue(mail.transfer(inventory, false, 0, 1).orElseThrow().mail().contents().getFirst().getCount() == 64,
			"Matching items can still merge into an occupied stack");
		helper.succeed();
	}

	@GameTest
	public void exteriorMailboxTravelsWithTheCabin(GameTestHelper helper) {
		var level = helper.getLevel();
		var site = new CabinExterior(level.dimension(), helper.absolutePos(BlockPos.ZERO).above(60), Direction.WEST);
		var pos = CabinMailbox.exterior(site);
		ExteriorCabin.place(level, site);
		level.setBlockAndUpdate(pos, Blocks.COPPER_BLOCK.waxed().unaffected().defaultBlockState());
		helper.assertTrue(ExteriorCabin.owns(site, pos) && ExteriorCabin.projectionValid(level, site), "Copper post stays inside the protected projection");
		ExteriorCabin.upgradeLegacyExterior(level, site, CabinPalette.DEFAULT);
		helper.assertTrue(level.getBlockState(pos).is(Blocks.COPPER_BLOCK.waxed().unaffected()), "Reconciliation retains the mailbox");
		ExteriorCabin.removeProjection(level, site);
		helper.assertTrue(level.isEmptyBlock(pos), "Packing removes the access point");
		helper.succeed();
	}
}
