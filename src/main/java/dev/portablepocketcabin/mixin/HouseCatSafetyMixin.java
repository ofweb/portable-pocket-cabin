package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.HouseCats;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
abstract class HouseCatSafetyMixin {
	@Inject(method = {"canUsePortal", "startRiding(Lnet/minecraft/world/entity/Entity;ZZ)Z"}, at = @At("HEAD"), cancellable = true)
	private void ppc$keepCatHome(CallbackInfoReturnable<Boolean> ci) {
		if (HouseCats.protectedCat(this)) ci.setReturnValue(false);
	}
}
