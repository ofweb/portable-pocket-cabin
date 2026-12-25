package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.BookVendors;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.villager.Villager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Villager.class)
abstract class BookVendorMixin {
	@Inject(method = "updateTrades", at = @At("RETURN"))
	private void cabin$bookTrades(ServerLevel level, CallbackInfo ci) {
		BookVendors.updateTrades((Villager) (Object) this);
	}
}
