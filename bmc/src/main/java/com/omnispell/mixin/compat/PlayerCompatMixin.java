package com.omnispell.mixin.compat;

import com.omnispell.compat.PlayerCompat;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(net.minecraft.world.entity.player.Player.class)
public abstract class PlayerCompatMixin implements PlayerCompat {
}
