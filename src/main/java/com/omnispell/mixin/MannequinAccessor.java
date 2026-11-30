package com.omnispell.mixin;

import net.minecraft.world.entity.decoration.Mannequin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Lets a statue of you stand fast and show only your name (a mannequin's own label and its pushing about are private). */
@Mixin(Mannequin.class)
public interface MannequinAccessor {
	@Invoker("setImmovable")
	void omnispell$setImmovable(boolean immovable);

	@Invoker("setHideDescription")
	void omnispell$setHideDescription(boolean hide);
}
