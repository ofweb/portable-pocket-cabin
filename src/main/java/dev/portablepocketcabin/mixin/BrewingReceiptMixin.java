package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.ReceiptStation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalBooleanRef;
import net.minecraft.world.item.Items;
import dev.portablepocketcabin.BrewingWork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.UUIDUtil;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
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

/** A stand remembers its automation batch and the last manual transfer. */
@Mixin(BrewingStandBlockEntity.class)
abstract class BrewingReceiptMixin implements ReceiptStation, BrewingWork {
	// In 26.2 doBrew shrinks the final ingredient to air before consulting its crafting remainder.
	// Keep the physical bottle for a paid, single-dose batch. Never interfere with other stands.
	@Inject(method = "doBrew", at = @At("HEAD"))
	private static void portablePocketCabin$rememberBottle(Level level, BlockPos pos, NonNullList<ItemStack> contents,
			CallbackInfo ci, @Share("bottle") LocalBooleanRef bottle) {
		if (contents.get(3).is(Items.DRAGON_BREATH) && contents.get(3).getCount()==1
			&& level.getBlockEntity(pos) instanceof BrewingWork work && work.cabinBatch()!=null) bottle.set(true);
	}

	@Inject(method = "doBrew", at = @At("RETURN"))
	private static void portablePocketCabin$keepBottle(Level level, BlockPos pos, NonNullList<ItemStack> contents,
			CallbackInfo ci, @Share("bottle") LocalBooleanRef bottle) {
		if (bottle.get() && contents.get(3).isEmpty()) contents.set(3,new ItemStack(Items.GLASS_BOTTLE));
	}

	@Shadow private int brewTime;
	@Shadow private int fuel;
	@Unique private UUID portablePocketCabin$batch;
	@Override public UUID cabinBatch() { return portablePocketCabin$batch; }
	@Override public int cabinTime() { return brewTime; }
	@Override public int cabinFuel() { return fuel; }
	@Override public void cabinBatch(UUID id) {
		portablePocketCabin$batch = id;
		((BlockEntity)(Object)this).setChanged();
	}

	@Shadow private NonNullList<ItemStack> items;
	@Unique private UUID portablePocketCabin$lastTransfer;

	@Override public BlockPos receiptPos() { return ((BlockEntity) (Object) this).getBlockPos(); }

	@Override public Level receiptLevel() { return ((BlockEntity) (Object) this).getLevel(); }

	@Override public List<ItemStack> receiptContents() { return items.stream().map(ItemStack::copy).toList(); }

	@Override
	public void applyReceipt(UUID operation, List<ItemStack> contents) {
		if (contents.size() != items.size()) throw new IllegalArgumentException("Transfer contents do not match the stand");
		for (int slot = 0; slot < items.size(); slot++) ((Container) this).setItem(slot, contents.get(slot).copy());
		portablePocketCabin$lastTransfer = operation;
		((BlockEntity) (Object) this).setChanged();
	}

	@Override public Optional<UUID> receiptOperation() { return Optional.ofNullable(portablePocketCabin$lastTransfer); }

	@Inject(method = "loadAdditional", at = @At("TAIL"))
	private void portablePocketCabin$loadTransfer(ValueInput input, CallbackInfo ci) {
		portablePocketCabin$batch = input.read("portable_pocket_cabin_batch", UUIDUtil.STRING_CODEC).orElse(null);
		portablePocketCabin$lastTransfer = input.read("portable_pocket_cabin_last_transfer", UUIDUtil.STRING_CODEC).orElse(null);
	}

	@Inject(method = "saveAdditional", at = @At("TAIL"))
	private void portablePocketCabin$saveTransfer(ValueOutput output, CallbackInfo ci) {
		output.storeNullable("portable_pocket_cabin_batch", UUIDUtil.STRING_CODEC, portablePocketCabin$batch);
		output.storeNullable("portable_pocket_cabin_last_transfer", UUIDUtil.STRING_CODEC, portablePocketCabin$lastTransfer);
	}
}
