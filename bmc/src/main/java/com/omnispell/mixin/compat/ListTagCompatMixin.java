package com.omnispell.mixin.compat;

import com.omnispell.compat.ListTagCompat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(net.minecraft.nbt.ListTag.class)
public abstract class ListTagCompatMixin implements ListTagCompat {
}
