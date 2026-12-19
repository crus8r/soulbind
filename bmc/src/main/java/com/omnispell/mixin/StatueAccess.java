package com.omnispell.mixin;

import net.minecraft.world.entity.decoration.ArmorStand;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** A statue shows its arms and stands without a base plate. */
@Mixin(ArmorStand.class)
public interface StatueAccess {
	@Invoker("setShowArms")
	void omnispell$setShowArms(boolean show);

	@Invoker("setNoBasePlate")
	void omnispell$setNoBasePlate(boolean none);
}
