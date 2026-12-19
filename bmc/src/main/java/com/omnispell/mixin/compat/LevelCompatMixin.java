package com.omnispell.mixin.compat;

import com.omnispell.compat.LevelCompat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(net.minecraft.world.level.Level.class)
public abstract class LevelCompatMixin implements LevelCompat {
}
