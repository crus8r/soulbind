package com.omnispell.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.omnispell.client.ClientSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Dark sight with shaders on: a shader pack does its own lighting, and learns of Night Vision only through this number of Iris's. */
@Pseudo
@Mixin(targets = "net.irisshaders.iris.uniforms.CommonUniforms", remap = false)
public abstract class ShaderDarkSightMixin {
	@ModifyReturnValue(method = "getNightVision", at = @At("RETURN"), require = 0, remap = false)
	private static float omnispell$darkSight(float nightVision) {
		return Math.max(nightVision, Math.min(1, ClientSettings.get().darkSight));
	}
}
