package com.omnispell.item;

import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** An amulet: worn at the neck. Renamed at an anvil to a character's name, it dresses its wearer as them. */
public class AmuletItem extends Item {
	public AmuletItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		String costume = com.omnispell.costume.Costumes.of(stack);
		boolean slot = FabricLoader.getInstance().isModLoaded("accessories");
		if (costume != null) {
			tooltip.add(Component.literal(slot ? "Worn at the neck, it dresses you as " : "Held in your off hand, it dresses you as ")
					.append(stack.getHoverName().getString()).append(".").withStyle(ChatFormatting.LIGHT_PURPLE));
		} else {
			tooltip.add(Component.literal("Rename it at an anvil to " + com.omnispell.costume.Costumes.namesForText() + ", then " + (slot ? "wear it in your necklace slot." : "hold it in your off hand."))
					.withStyle(ChatFormatting.GRAY));
		}
	}
}
