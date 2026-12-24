package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.ReceiptStation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Furnaces take storage transfers through receipts in the smelting room (B-0040), remembering the last one applied. */
@Mixin(AbstractFurnaceBlockEntity.class)
abstract class FurnaceReceiptMixin implements ReceiptStation {
	@Shadow protected NonNullList<ItemStack> items;
	@Unique private UUID portablePocketCabin$lastTransfer;

	@Override public BlockPos receiptPos() { return ((BlockEntity) (Object) this).getBlockPos(); }

	@Override public Level receiptLevel() { return ((BlockEntity) (Object) this).getLevel(); }

	@Override public List<ItemStack> receiptContents() { return items.stream().map(ItemStack::copy).toList(); }

	@Override
	public void applyReceipt(UUID operation, List<ItemStack> contents) {
		if (contents.size() != items.size()) throw new IllegalArgumentException("Transfer contents do not match the furnace");
		// Through setItem, so a new input restarts the furnace's cooking time as a player's click would.
		for (int slot = 0; slot < items.size(); slot++) ((Container) this).setItem(slot, contents.get(slot).copy());
		portablePocketCabin$lastTransfer = operation;
		((BlockEntity) (Object) this).setChanged();
	}

	@Override public Optional<UUID> receiptOperation() { return Optional.ofNullable(portablePocketCabin$lastTransfer); }

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void portablePocketCabin$loadTransfer(ValueInput input, CallbackInfo ci) {
		portablePocketCabin$lastTransfer = input.read("portable_pocket_cabin_last_transfer", UUIDUtil.STRING_CODEC).orElse(null);
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void portablePocketCabin$saveTransfer(ValueOutput output, CallbackInfo ci) {
		output.storeNullable("portable_pocket_cabin_last_transfer", UUIDUtil.STRING_CODEC, portablePocketCabin$lastTransfer);
	}
}
