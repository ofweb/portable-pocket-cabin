package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.FoodDiet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Consumable.class)
abstract class FoodConsumptionMixin {
	// After vanilla food listeners, before the final item in a stack disappears.
	@Inject(method = "onConsume", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/item/ItemStack;consume(ILnet/minecraft/world/entity/LivingEntity;)V"))
	private void ppc$eat(Level level, LivingEntity eater, ItemStack stack, CallbackInfoReturnable<ItemStack> cir) {
		if (eater instanceof ServerPlayer player) FoodDiet.consume(player, stack);
	}
}
