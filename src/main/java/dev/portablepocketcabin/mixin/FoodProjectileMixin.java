package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.FoodEffects;
import dev.portablepocketcabin.FoodFamily;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Projectile;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Projectile.class)
abstract class FoodProjectileMixin {
	@ModifyVariable(method = "getMovementToShoot", at = @At("HEAD"), argsOnly = true, ordinal = 1)
	private float ppcReduceSpread(float spread) {
		if (((Projectile) (Object) this).getOwner() instanceof ServerPlayer player)
			return spread * (1 - Math.min(.8f, FoodEffects.fraction(player, FoodFamily.NUT)));
		return spread;
	}
}
