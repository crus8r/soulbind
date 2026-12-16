package com.omnispell.mixin;

import com.omnispell.player.CreativeLedger;
import net.minecraft.network.protocol.game.ServerboundSetCreativeModeSlotPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The creative menu puts things in a player's inventory: the creative ledger counts what is new. */
@Mixin(ServerGamePacketListenerImpl.class)
public abstract class LedgerSlotMixin {
	@Shadow
	public ServerPlayer player;

	@Inject(method = "handleSetCreativeModeSlot", at = @At("HEAD"))
	private void omnispell$ledger(ServerboundSetCreativeModeSlotPacket packet, CallbackInfo ci) {
		if (!player.level().getServer().isSameThread() || !player.hasInfiniteMaterials()) return;
		ItemStack stack = packet.itemStack();
		int slot = packet.slotNum();
		boolean validData = stack.isEmpty() || stack.getCount() <= stack.getMaxStackSize();
		if (!validData) return;
		if (slot >= 1 && slot <= 45) {
			CreativeLedger.creativeSlot(player, player.inventoryMenu.getSlot(slot).getItem().copy(), stack, false);
		} else if (slot < 0 && !stack.isEmpty()) {
			CreativeLedger.creativeSlot(player, ItemStack.EMPTY, stack, true);
		}
	}
}
