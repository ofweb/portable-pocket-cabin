package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.FoodEffects;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import java.util.Map;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import static dev.portablepocketcabin.FoodEffects.fraction;
import static dev.portablepocketcabin.FoodFamily.*;

@Mixin(LivingEntity.class)
abstract class FoodLivingMixin {
	@Inject(method = "handleHandSwap", at = @At("HEAD"))
	private void ppcToolSpeed(Map<EquipmentSlot, ItemStack> changes, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player && changes.containsKey(EquipmentSlot.MAINHAND))
			FoodEffects.toolSpeed(player, fraction(player, SHELLFISH));
	}

	@Inject(method = "setAbsorptionAmount", at = @At("HEAD"))
	private void ppcSpendChocolate(float amount, CallbackInfo ci) {
		if ((Object) this instanceof ServerPlayer player)
			FoodEffects.spent(player, player.getAbsorptionAmount() - Math.max(0, Math.min(amount, player.getMaxAbsorption())));
	}

	@ModifyVariable(method = "getDamageAfterMagicAbsorb", at = @At("HEAD"), argsOnly = true)
	private float ppcRootResistance(float amount, DamageSource source, float original) {
		if (!((Object) this instanceof ServerPlayer player) || source.is(DamageTypeTags.BYPASSES_EFFECTS)
			|| source.is(DamageTypeTags.BYPASSES_RESISTANCE)) return amount;
		return amount * (1 - Math.min(.5f, fraction(player, ROOT)));
	}

	@ModifyVariable(method = "heal", at = @At("HEAD"), argsOnly = true)
	private float ppcRecovery(float amount) {
		if (!((Object) this instanceof ServerPlayer player) || amount <= 0) return amount;
		float bonus = fraction(player, FRUIT);
		if (fraction(player, EGG) > 0 && player.getLastDamageSource() != null) bonus += fraction(player, EGG);
		return amount * (1 + bonus);
	}

	@ModifyVariable(method = "addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",
		at = @At("HEAD"), argsOnly = true)
	private MobEffectInstance ppcShorterHarm(MobEffectInstance effect) {
		if (!((Object) this instanceof ServerPlayer player) || effect.isInfiniteDuration() || effect.getDuration() <= 1
			|| effect.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) return effect;
		float reduction = fraction(player, VEGETABLE);
		if (effect.getEffect().equals(MobEffects.MINING_FATIGUE)) reduction += fraction(player, CAFFEINE);
		return reduction > 0 ? effect.withScaledDuration(1 - Math.min(.8f, reduction)) : effect;
	}
}
