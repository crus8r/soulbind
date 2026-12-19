package com.omnispell.mixin.compat;

import com.omnispell.compat.EntityCompat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(net.minecraft.world.entity.Entity.class)
public abstract class EntityCompatMixin implements EntityCompat {
}
