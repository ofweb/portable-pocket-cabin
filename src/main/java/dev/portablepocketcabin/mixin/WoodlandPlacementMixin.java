package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CabinWoodland;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Records the blocks players place in the arboretum's woodland, which reclamation slowly takes back (B-0023 S5). */
@Mixin(BlockItem.class)
abstract class WoodlandPlacementMixin {
	@Inject(method = "place(Lnet/minecraft/world/item/context/BlockPlaceContext;)Lnet/minecraft/world/InteractionResult;", at = @At("RETURN"))
	private void portablePocketCabin$recordWoodlandBuild(BlockPlaceContext context, CallbackInfoReturnable<InteractionResult> result) {
		if (context.getLevel() instanceof ServerLevel level && context.getPlayer() != null && result.getReturnValue().consumesAction())
			CabinWoodland.placed(level, context.getClickedPos());
	}
}
