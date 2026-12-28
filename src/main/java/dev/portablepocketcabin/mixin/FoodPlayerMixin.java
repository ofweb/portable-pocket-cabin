package dev.portablepocketcabin.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.world.entity.player.Player;

import static dev.portablepocketcabin.FoodEffects.fraction;
import static dev.portablepocketcabin.FoodFamily.*;

@Mixin(Player.class)
abstract class FoodPlayerMixin {
	@ModifyVariable(method = "causeFoodExhaustion", at = @At("HEAD"), argsOnly = true)
	private float ppcReduceExhaustion(float amount) {
		if (!((Object) this instanceof ServerPlayer player)) return amount;
		float saved = fraction(player, GRAIN) + fraction(player, PORK);
		if (player.isSprinting()) saved += fraction(player, LEGUME);
		return amount * (1 - Math.min(.8f, saved));
	}
}
