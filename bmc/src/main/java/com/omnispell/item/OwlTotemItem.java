package com.omnispell.item;

import com.omnispell.costume.OwlForm;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** The owl totem: Ava's, while she wears her amulet. Used in the main hand, it turns her into an owl and back. */
public class OwlTotemItem extends Item {
	public OwlTotemItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
		ItemStack stack = player.getItemInHand(hand);
		if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.pass(stack);
		player.getCooldowns().addCooldown(this, 20);
		if (player instanceof ServerPlayer server) OwlForm.use(server);
		return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		tooltip.add(Component.literal("Ava's. Hold it and use it to become an owl, and again to turn back.").withStyle(ChatFormatting.LIGHT_PURPLE));
		tooltip.add(Component.literal("An owl flies, but cannot fight, mine or cast. Holding anything else turns you back.").withStyle(ChatFormatting.GRAY));
		tooltip.add(Component.literal("It is gone when the amulet comes off.").withStyle(ChatFormatting.DARK_GRAY));
	}
}
