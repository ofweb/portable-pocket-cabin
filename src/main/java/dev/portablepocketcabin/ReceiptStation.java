package dev.portablepocketcabin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * A block entity whose slots central storage fills through a receipt (ADR-0012): the kitchen's cooking stations, and
 * the smelting room's furnaces and blast furnaces (B-0040). It remembers the last transfer applied to it, so recovery
 * can tell whether the transfer reached the saved world.
 */
public interface ReceiptStation {
	BlockPos receiptPos();

	Level receiptLevel();

	/** Every slot's contents, copied. */
	List<ItemStack> receiptContents();

	/** Sets every slot for a confirmed transfer and records its operation. */
	void applyReceipt(UUID operation, List<ItemStack> contents);

	Optional<UUID> receiptOperation();
}
