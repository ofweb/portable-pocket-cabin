package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.MountCare;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.nautilus.AbstractNautilus;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin({Camel.class,AbstractNautilus.class})
abstract class StableDashMixin {
	@Shadow(remap=false) private int dashCooldown;
	@Inject(remap=false,method="executeRidersJump",at=@At("TAIL"))
	private void ppcDash(CallbackInfo ci){
		var mount=(Entity)(Object)this;
		int skill=MountCare.skill(mount);
		if(skill==0)return;
		dashCooldown=Math.max(1,dashCooldown-skill);
		double factor=1+skill*.025;
		mount.setDeltaMovement(mount.getDeltaMovement().multiply(factor,mount instanceof Camel?1:factor,factor));
	}
}
