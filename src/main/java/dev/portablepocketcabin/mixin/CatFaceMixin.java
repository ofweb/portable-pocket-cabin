package dev.portablepocketcabin.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.portablepocketcabin.CatFaceLayer;
import net.minecraft.client.model.animal.feline.AbstractFelineModel;
import net.minecraft.client.model.animal.feline.AdultFelineModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.state.CatRenderState;
import net.minecraft.client.renderer.entity.state.FelineRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AdultFelineModel.class)
abstract class CatFaceMixin extends AbstractFelineModel<FelineRenderState> {
	protected CatFaceMixin(ModelPart root) {
		super(root);
	}

	// Give each existing ear a hinge where it meets the skull. Preserve the supplied
	// deformation, UVs and neutral position on all variants, including collar layers.
	@WrapOperation(method = "createBodyMesh", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/client/model/geom/builders/CubeListBuilder;addBox(Ljava/lang/String;FFFIIILnet/minecraft/client/model/geom/builders/CubeDeformation;II)Lnet/minecraft/client/model/geom/builders/CubeListBuilder;"))
	private static CubeListBuilder ppc$hingeEar(CubeListBuilder cubes, String name, float x, float y, float z,
			int width, int height, int depth, CubeDeformation grow, int u, int v,
			Operation<CubeListBuilder> add, @Share("ears") LocalRef<PartDefinition> ears) {
		if (!"ear1".equals(name) && !"ear2".equals(name))
			return add.call(cubes, name, x, y, z, width, height, depth, grow, u, v);
		if (ears.get() == null) ears.set(new MeshDefinition().getRoot());
		float dx = width * .5f, dz = depth * .5f;
		var ear = add.call(CubeListBuilder.create(), name, -dx, (float)-height, -dz, width, height, depth, grow, u, v);
		ears.get().addOrReplaceChild("ppc_" + name, ear, PartPose.offset(x + dx, y + height, z + dz));
		return cubes;
	}

	@Inject(method = "createBodyMesh", at = @At("RETURN"))
	private static void ppc$attachEars(CubeDeformation grow, CallbackInfoReturnable<MeshDefinition> ci,
			@Share("ears") LocalRef<PartDefinition> ears) {
		if (ears.get() == null) return;
		var head = ci.getReturnValue().getRoot().getChild("head");
		for (var child : ears.get().getChildren()) head.addOrReplaceChild(child.getKey(), child.getValue());
	}

	@Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/FelineRenderState;)V", at = @At("TAIL"))
	private void ppc$listen(FelineRenderState state, CallbackInfo ci) {
		if (state instanceof CatRenderState cat) CatFaceLayer.ears(head, cat);
	}
}
