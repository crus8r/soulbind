package com.omnispell.mixin.compat;

import com.omnispell.compat.TagCompat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(net.minecraft.nbt.CompoundTag.class)
public abstract class CompoundTagCompatMixin implements TagCompat {
}
