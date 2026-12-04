package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CabinSmeltingStation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.RecipeBookMenu;
import net.minecraft.world.item.crafting.RecipeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A smelting room furnace's vanilla recipe book fills from storage like its panel (B-0040). */
@Mixin(AbstractFurnaceMenu.class)
abstract class CabinSmeltingRecipeMixin {
	@Inject(method = "handlePlacement", at = @At("HEAD"), cancellable = true)
	private void cabin$fill(boolean all, boolean creative, RecipeHolder<?> recipe, ServerLevel level, Inventory inventory,
		CallbackInfoReturnable<RecipeBookMenu.PostPlaceAction> ci) {
		if (CabinSmeltingStation.place((AbstractContainerMenu) (Object) this, recipe)) ci.setReturnValue(RecipeBookMenu.PostPlaceAction.NOTHING);
	}
}
