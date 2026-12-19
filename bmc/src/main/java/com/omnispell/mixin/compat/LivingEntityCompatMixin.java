package com.omnispell.mixin.compat;

import com.omnispell.compat.LivingCompat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(net.minecraft.world.entity.LivingEntity.class)
public abstract class LivingEntityCompatMixin implements LivingCompat {
}
