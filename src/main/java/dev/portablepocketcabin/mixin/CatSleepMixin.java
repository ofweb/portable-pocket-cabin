package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatBedtime;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerLevel.class)
abstract class CatSleepMixin {
	@Inject(method = "wakeUpAllPlayers", at = @At("HEAD"))
	private void ppc$completedSleep(CallbackInfo ci) {
		CatBedtime.completed((ServerLevel)(Object)this);
	}
}
