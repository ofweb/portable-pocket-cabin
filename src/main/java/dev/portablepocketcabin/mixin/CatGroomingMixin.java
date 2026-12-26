package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatGrooming;
import dev.portablepocketcabin.PocketDimension;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Cat.class)
abstract class CatGroomingMixin implements CatGrooming {
	@Unique private static final boolean PPC_GROOM_PREVIEW = Boolean.getBoolean("ppc.catGroomEverywhere");
	@Unique private int ppc$seatedTicks;
	@Unique private int ppc$groomElapsed = DURATION;

	@Inject(method = "tick", at = @At("TAIL"))
	private void ppc$observeGrooming(CallbackInfo ci) {
		Cat cat = (Cat)(Object)this;
		if (!cat.level().isClientSide()) return;
		if ((!PPC_GROOM_PREVIEW && cat.level().dimension() != PocketDimension.LEVEL_KEY)
			|| !cat.isInSittingPose() || !cat.isTame() || cat.isBaby() || !cat.isAlive()
			|| cat.isLying() || cat.getLieDownAmount(1) > 0 || cat.getRelaxStateOneAmount(1) > 0
			|| cat.hurtTime > 0 || cat.isPassenger() || cat.isInWater() || cat.isSprinting()
			|| cat.walkAnimation.speed() > .01f || cat.position().distanceToSqr(cat.xo, cat.yo, cat.zo) > .0001) {
			ppc$seatedTicks = 0;
			ppc$groomElapsed = DURATION;
			return;
		}

		// Stagger resting cats without consuming the entity's gameplay RNG.
		int delay = PPC_GROOM_PREVIEW ? 40 : 120 + Math.floorMod(cat.getUUID().hashCode(), 121);
		if (++ppc$seatedTicks == delay) ppc$groomElapsed = 0;
		else if (ppc$groomElapsed < DURATION) ppc$groomElapsed++;
		if (ppc$seatedTicks >= delay + DURATION + 720) ppc$seatedTicks = 0;
	}

	@Override
	public float ppc$groomTime(float partialTick) {
		return ppc$groomElapsed + partialTick;
	}
}
