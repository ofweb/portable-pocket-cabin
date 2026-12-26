package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatCuriosity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class CatPlacementMixin {
	@Inject(method = "gameEvent", at = @At("HEAD"))
	private void ppc$noticeFurniture(Holder<GameEvent> event, Vec3 point, GameEvent.Context context, CallbackInfo ci) {
		if (event == GameEvent.BLOCK_PLACE && context.sourceEntity() instanceof ServerPlayer player)
			CatCuriosity.placed((ServerLevel)(Object)this, player, BlockPos.containing(point));
	}
}
