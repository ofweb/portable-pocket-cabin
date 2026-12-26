package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.CatKneading;
import dev.portablepocketcabin.CatStretch;
import dev.portablepocketcabin.PocketDimension;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.animal.feline.Cat;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Cat.class)
abstract class CatKneadingMixin implements CatKneading {
	@Unique private static final boolean PPC_KNEAD_PREVIEW = Boolean.getBoolean("ppc.catKneadingEverywhere");
	@Unique private int ppc$kneadTicks = -1;

	@Inject(method = "tick", at = @At("TAIL"))
	private void ppc$observeBedding(CallbackInfo ci) {
		Cat cat = (Cat)(Object)this;
		if (!cat.level().isClientSide()) return;
		if ((!PPC_KNEAD_PREVIEW && cat.level().dimension() != PocketDimension.LEVEL_KEY)
			|| !cat.isTame() || cat.isBaby() || !cat.isAlive() || cat.hurtTime > 0
			|| cat.isPassenger() || cat.isInWater() || cat.isSprinting() || cat.isCrouching()
			|| cat.isInSittingPose() || cat.isLying() || cat.getLieDownAmount(1) > 0
			|| cat.getLieDownAmountTail(1) > 0 || cat.walkAnimation.speed() > .05f
			|| ((CatStretch)cat).ppc$stretchTime(0) < CatStretch.DURATION
			|| !ppc$onBedding(cat)) {
			ppc$kneadTicks = -1;
		} else if (ppc$kneadTicks < SETTLE_TICKS + DURATION) {
			ppc$kneadTicks++;
		}
	}

	@Unique
	private static boolean ppc$onBedding(Cat cat) {
		// Beds and carpets are partial blocks, so sample just under the paw instead of one block below.
		var block = cat.level().getBlockState(BlockPos.containing(cat.getX(), cat.getY() - .02, cat.getZ()));
		if (!dev.portablepocketcabin.CatFurniture.soft(block)) return false;
		// A stationary remote cat can lack its onGround flag after spawning.
		return cat.onGround() || !cat.level().noCollision(cat, cat.getBoundingBox().move(0, -.03, 0));
	}

	@Override
	public float ppc$kneadingTime(float partialTick) {
		return ppc$kneadTicks < 0 ? DURATION : ppc$kneadTicks - SETTLE_TICKS + partialTick;
	}
}
