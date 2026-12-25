package dev.portablepocketcabin.mixin;

import dev.portablepocketcabin.BookVillageSites;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.structures.JigsawStructure;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

/** Add a single saved piece while assembling the village, before any chunks are decorated. */
@Mixin(JigsawStructure.class)
abstract class BookVillageMixin {
	@Inject(method = "findGenerationPoint", at = @At("RETURN"), cancellable = true)
	private void portablePocketCabin$bookSite(Structure.GenerationContext context,
		CallbackInfoReturnable<Optional<Structure.GenerationStub>> result) {
		if (result.getReturnValue().isEmpty()) return;
		var pool = ((JigsawStructure) (Object) this).getStartPool().unwrapKey();
		if (pool.isEmpty()) return;
		var original = result.getReturnValue().get();
		var updated = BookVillageSites.extend(pool.get().identifier(), context, original);
		if (updated != original) result.setReturnValue(Optional.of(updated));
	}
}
