package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatStretch;
import dev.portablepocketcabin.CatMotion;
import dev.portablepocketcabin.PocketDimension;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Cat.class)
abstract class CatRestMixin implements CatStretch, CatMotion.Landing {
	@Unique private int ppc$landing = 10;
	@Unique private boolean ppc$descending;
	@Override public int ppc$landingAge() { return ppc$landing; }

	@Unique private static final boolean PPC_PREVIEW = Boolean.getBoolean("ppc.catStretchEverywhere");
	@Unique private int ppc$restTicks;
	@Unique private int ppc$elapsed = DURATION;

	@Inject(method = "tick", at = @At("TAIL"))
	private void ppc$observeRest(CallbackInfo ci) {
		Cat cat = (Cat)(Object)this;
		if (!cat.level().isClientSide()) return;
		// Track the actual end of a drop, including short steps down from furniture.
		if (ppc$descending && cat.onGround()) ppc$landing = 0;
		else if (ppc$landing < 10) ppc$landing++;
		ppc$descending = !cat.onGround() && cat.yo - cat.getY() > .025;
		if ((!PPC_PREVIEW && cat.level().dimension() != PocketDimension.LEVEL_KEY)
			|| !cat.isTame() || cat.isBaby() || !cat.isAlive() || cat.hurtTime > 0
			|| cat.isPassenger() || cat.isInWater() || cat.isSprinting()
			|| cat.walkAnimation.speed() > .1f) {
			ppc$restTicks = 0;
			ppc$elapsed = DURATION;
		} else if (cat.isLying() || cat.isInSittingPose()) {
			ppc$restTicks = Math.min(20, ppc$restTicks + 1);
			ppc$elapsed = DURATION;
		} else if (ppc$restTicks > 0) {
			// Let the existing roll back to standing finish before the bow.
			if (cat.getLieDownAmount(1) > 0 || cat.getLieDownAmountTail(1) > 0) return;
			// Stationary remote mobs can spawn without a ground flag until their next movement update.
			if (ppc$restTicks == 20 && (cat.onGround() || !cat.level().noCollision(cat, cat.getBoundingBox().move(0, -.05, 0))))
				ppc$elapsed = 0;
			ppc$restTicks = 0;
		} else if (ppc$elapsed < DURATION) {
			ppc$elapsed++;
		}
	}

	@Override
	public float ppc$stretchTime(float partialTick) {
		return ppc$elapsed + partialTick;
	}
}
