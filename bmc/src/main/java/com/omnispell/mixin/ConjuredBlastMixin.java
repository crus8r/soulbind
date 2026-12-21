package com.omnispell.mixin;

import java.util.function.BiConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Conjured masonry blown up simply goes, as it does when broken: an iron bridge is no mine of iron. */
@Mixin(BlockBehaviour.class)
public abstract class ConjuredBlastMixin {
	@Inject(method = "onExplosionHit", at = @At("HEAD"), cancellable = true)
	private void omnispell$conjuredGivesNothing(BlockState state, net.minecraft.world.level.Level world, BlockPos pos, Explosion explosion, BiConsumer<ItemStack, BlockPos> drops, CallbackInfo ci) {
		if (world instanceof ServerLevel level && com.omnispell.spell.Masonry.isConjured(level, pos)) {
			com.omnispell.spell.Masonry.breakBlock(level, pos);
			ci.cancel();
		}
	}
}
