package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.MountCare;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.equine.*;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractHorse.class)
abstract class StableHorseMixin {
	@Inject(method="handleStartJump",at=@At("HEAD"))
	private void ppcJump(int power,org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci){
		if(power>0)MountCare.jump((AbstractHorse)(Object)this);
	}
	@Inject(method="getControllingPassenger",at=@At("HEAD"),cancellable=true)
	private void ppcSteer(CallbackInfoReturnable<LivingEntity> result){
		if((Object)this instanceof Llama llama && MountCare.skill(llama)>0 && llama.getFirstPassenger() instanceof Player rider)
			result.setReturnValue(rider);
	}
}
