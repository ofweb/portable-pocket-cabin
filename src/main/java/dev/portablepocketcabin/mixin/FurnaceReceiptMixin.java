package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.ReceiptStation;
import dev.portablepocketcabin.FurnaceWork;
import net.minecraft.world.item.crafting.RecipeHolder;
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
abstract class FurnaceReceiptMixin implements ReceiptStation, FurnaceWork {
	@Shadow private int cookingTimer;
	@Shadow private int litTimeRemaining;
	@Unique private UUID portablePocketCabin$batch;
	@Unique private boolean portablePocketCabin$finished;

	@Override public UUID cabinBatch() { return portablePocketCabin$batch; }
	@Override public int cabinHeat() { return litTimeRemaining; }
	@Override public int cabinProgress() { return cookingTimer; }
	@Override public boolean cabinFinished() { return portablePocketCabin$finished; }
	@Override public void cabinBatch(UUID id) {
		portablePocketCabin$batch = id;
		portablePocketCabin$finished = false;
		((BlockEntity)(Object)this).setChanged();
	}

	@Inject(method = "setRecipeUsed", at = @At("HEAD"))
	private void portablePocketCabin$smelted(RecipeHolder<?> recipe, CallbackInfo ci) {
		if (portablePocketCabin$batch != null) portablePocketCabin$finished = true;
	}

	// A player replacing the input takes over the furnace. Never collect their output.
	@Inject(method = "setItem", at = @At("HEAD"))
	private void portablePocketCabin$manual(int slot, ItemStack stack, CallbackInfo ci) {
		if (slot == 0 && portablePocketCabin$batch != null && !ItemStack.matches(items.get(0),stack)) cabinBatch(null);
	}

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
		portablePocketCabin$batch = input.read("portable_pocket_cabin_batch", UUIDUtil.STRING_CODEC).orElse(null);
		portablePocketCabin$finished = input.getBooleanOr("portable_pocket_cabin_finished", false);
		portablePocketCabin$lastTransfer = input.read("portable_pocket_cabin_last_transfer", UUIDUtil.STRING_CODEC).orElse(null);
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void portablePocketCabin$saveTransfer(ValueOutput output, CallbackInfo ci) {
		output.storeNullable("portable_pocket_cabin_batch", UUIDUtil.STRING_CODEC, portablePocketCabin$batch);
		if (portablePocketCabin$finished) output.putBoolean("portable_pocket_cabin_finished", true);
		output.storeNullable("portable_pocket_cabin_last_transfer", UUIDUtil.STRING_CODEC, portablePocketCabin$lastTransfer);
	}
}
