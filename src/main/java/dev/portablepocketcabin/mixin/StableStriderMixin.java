package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.MountCare;
import net.minecraft.world.entity.monster.Strider;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;

@Mixin(Strider.class)
abstract class StableStriderMixin {
	@Unique private int ppcWarmUntil;
	@ModifyVariable(method="setSuffocating",at=@At("HEAD"),argsOnly=true)
	private boolean ppcHeat(boolean cold){
		var strider=(Strider)(Object)this;
		if(!strider.level().isClientSide() && MountCare.registered(strider)){
			if(!cold)ppcWarmUntil=strider.tickCount+600;
			if(strider.tickCount<ppcWarmUntil)return false;
		}
		return cold;
	}
}
