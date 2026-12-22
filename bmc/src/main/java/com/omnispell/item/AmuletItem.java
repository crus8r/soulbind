package com.omnispell.item;

import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/**
 * An amulet: worn at the neck. Two string over a wand core makes one that gives half the core's numbers and its power
 * in full (Amulets). Renamed at an anvil to a character's name, it dresses its wearer as them as well (Costumes).
 */
public class AmuletItem extends Item {
	public AmuletItem(Properties properties) {
		super(properties);
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
		boolean slot = FabricLoader.getInstance().isModLoaded("accessories");
		String coreId = Amulets.coreId(stack);
		if (coreId != null) {
			WandParts.Core core = WandParts.CORES.get(coreId);
			tooltip.add(Component.literal(core.label + " core").withStyle(s -> s.withColor(core.color).withItalic(false)));
			List<String> gifts = Amulets.describe(core);
			if (gifts.isEmpty()) tooltip.add(Component.literal("This core does nothing in an amulet.").withStyle(ChatFormatting.DARK_GRAY));
			for (String line : gifts) tooltip.add(Component.literal(line + ".").withStyle(ChatFormatting.GRAY));
			tooltip.add(Component.literal(slot ? "Worn in the necklace slot" : "Held in the off hand").withStyle(ChatFormatting.DARK_GRAY));
		} else {
			tooltip.add(Component.literal("No core").withStyle(ChatFormatting.GRAY));
		}
		String costume = com.omnispell.costume.Costumes.of(stack);
		if (costume != null) {
			tooltip.add(Component.literal(slot ? "Makes you look like " : "Makes you look like ")
					.append(stack.getHoverName().getString()).append(".").withStyle(ChatFormatting.LIGHT_PURPLE));
		} else {
			tooltip.add(Component.literal("Rename to " + com.omnispell.costume.Costumes.namesForText() + " to look like them").withStyle(ChatFormatting.DARK_GRAY));
		}
	}
}
