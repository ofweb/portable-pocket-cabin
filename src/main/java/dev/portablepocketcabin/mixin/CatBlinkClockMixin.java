package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatBlink;
import dev.portablepocketcabin.PocketDimension;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Cat.class)
abstract class CatBlinkClockMixin implements CatBlink {
	@Unique private static final boolean PPC_BLINK_PREVIEW = Boolean.getBoolean("ppc.catBlinkPreview");
	@Unique private int ppc$blink = DURATION;

	@Inject(method = "tick", at = @At("TAIL"))
	private void ppc$restEyes(CallbackInfo ci) {
		Cat cat = (Cat)(Object)this;
		if (!cat.level().isClientSide()) return;
		if ((!PPC_BLINK_PREVIEW && cat.level().dimension() != PocketDimension.LEVEL_KEY)
			|| !cat.isTame() || cat.isBaby() || !cat.isAlive() || cat.isInvisible()
			|| cat.isLying() || cat.hurtTime > 0 || cat.isPassenger() || cat.isInWater()
			|| cat.isSprinting() || cat.walkAnimation.speed() > .1f) {
			ppc$blink = DURATION;
		} else if (ppc$blink >= DURATION) {
			// Vary the pause per cat without consuming any gameplay randomness.
			int seed = cat.getUUID().hashCode() ^ (cat.tickCount * 0x9E3779B9);
			ppc$blink = PPC_BLINK_PREVIEW ? -40 : -120 - Math.floorMod(seed, 201);
		} else {
			ppc$blink++;
		}
	}

	@Override
	public int ppc$blinkTick() {
		return ppc$blink;
	}
}
