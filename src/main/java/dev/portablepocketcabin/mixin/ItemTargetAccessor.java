package dev.portablepocketcabin.mixin;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.UUID;

@Mixin(ItemEntity.class)
public interface ItemTargetAccessor {
	@Accessor("target") UUID ppcTarget();
}
