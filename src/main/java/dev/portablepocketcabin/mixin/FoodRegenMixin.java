package dev.portablepocketcabin.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.portablepocketcabin.FoodEffects;
import dev.portablepocketcabin.FoodFamily;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.food.FoodData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(FoodData.class)
abstract class FoodRegenMixin {
	@ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerPlayer;heal(F)V"), index = 0)
	private float ppcNaturalRegeneration(float amount, @Local(argsOnly = true) ServerPlayer player) {
		return amount * (1 + FoodEffects.fraction(player, FoodFamily.LEAF));
	}

	@ModifyArg(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/food/FoodData;addExhaustion(F)V"), index = 0)
	private float ppcHealingExhaustion(float amount, @Local(argsOnly = true) ServerPlayer player) {
		return amount * (1 - Math.min(.8f, FoodEffects.fraction(player, FoodFamily.GRAIN) + FoodEffects.fraction(player, FoodFamily.PORK)));
	}
}
