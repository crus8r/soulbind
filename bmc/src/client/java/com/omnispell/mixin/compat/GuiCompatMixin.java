package com.omnispell.mixin.compat;

import com.omnispell.compat.GuiCompat;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GuiGraphics.class)
public abstract class GuiCompatMixin implements GuiCompat {
}
