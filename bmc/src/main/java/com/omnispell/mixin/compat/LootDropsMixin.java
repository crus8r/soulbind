package com.omnispell.mixin.compat;

import com.omnispell.compat.LootDrops;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.Consumer;

/** Raises LootDrops.MODIFY_DROPS for every roll of a named loot table: chests, block drops and mob drops alike. */
@Mixin(LootTable.class)
public abstract class LootDropsMixin implements LootDrops.Named {
	@Unique
	private static final ThreadLocal<Boolean> omnispell$rolling = ThreadLocal.withInitial(() -> false);
	/** Set while a chest, barrel or other box is being filled from this table: how a found chest is told from any other roll. */
	@Unique
	private static final ThreadLocal<Boolean> omnispell$filling = ThreadLocal.withInitial(() -> false);
	@Unique
	private String omnispell$name;

	@Inject(method = "fill(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/storage/loot/LootParams;J)V", at = @At("HEAD"))
	private void omnispell$fillStart(net.minecraft.world.Container container, net.minecraft.world.level.storage.loot.LootParams params, long seed, CallbackInfo ci) {
		omnispell$filling.set(!(container instanceof net.minecraft.world.level.block.entity.DecoratedPotBlockEntity)
				&& !(container instanceof net.minecraft.world.level.block.entity.DispenserBlockEntity));
	}

	@Inject(method = "fill(Lnet/minecraft/world/Container;Lnet/minecraft/world/level/storage/loot/LootParams;J)V", at = @At("RETURN"))
	private void omnispell$fillEnd(net.minecraft.world.Container container, net.minecraft.world.level.storage.loot.LootParams params, long seed, CallbackInfo ci) {
		omnispell$filling.set(false);
	}

	@Override
	public void omnispell$setName(String name) {
		omnispell$name = name;
	}

	@Override
	public String omnispell$name() {
		return omnispell$name;
	}

	@Inject(method = "getRandomItemsRaw(Lnet/minecraft/world/level/storage/loot/LootContext;Ljava/util/function/Consumer;)V", at = @At("HEAD"), cancellable = true)
	private void omnispell$modifyDrops(LootContext context, Consumer<ItemStack> output, CallbackInfo ci) {
		if (omnispell$name == null || omnispell$rolling.get()) return;
		boolean filling = omnispell$filling.get();
		omnispell$filling.set(false); // one roll a fill: nothing later on this thread is taken for it
		ObjectArrayList<ItemStack> drops = new ObjectArrayList<>();
		omnispell$rolling.set(true);
		try {
			((LootTable) (Object) this).getRandomItemsRaw(context, drops::add);
		} finally {
			omnispell$rolling.set(false);
		}
		LootDrops.MODIFY_DROPS.invoker().modifyLootTableDrops(new LootDrops.Table(omnispell$name, filling), context, drops);
		for (ItemStack stack : drops) output.accept(stack);
		ci.cancel();
	}
}
