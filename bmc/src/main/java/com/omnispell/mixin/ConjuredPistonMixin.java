package com.omnispell.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No piston shifts conjured masonry: pushed out of its place it would outlast its spell, or drop what it is made of. */
@Mixin(PistonBaseBlock.class)
public abstract class ConjuredPistonMixin {
	@Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
	private static void omnispell$conjuredStays(BlockState state, Level level, BlockPos pos, Direction direction, boolean allowDestroy, Direction pistonFacing, CallbackInfoReturnable<Boolean> cir) {
		if (com.omnispell.spell.Masonry.isConjured(level, pos)) cir.setReturnValue(false);
	}
}
