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
			if (gifts.isEmpty()) tooltip.add(Component.literal("This core lends an amulet nothing of its own.").withStyle(ChatFormatting.DARK_GRAY));
			for (String line : gifts) tooltip.add(Component.literal(line + ".").withStyle(ChatFormatting.GRAY));
			tooltip.add(Component.literal(slot ? "Works while worn in your necklace slot." : "Works while held in your off hand.").withStyle(ChatFormatting.DARK_GRAY));
		} else {
			tooltip.add(Component.literal("A bare amulet. Two string over a wand core, in a column, makes one with that core's gifts.").withStyle(ChatFormatting.GRAY));
		}
		String costume = com.omnispell.costume.Costumes.of(stack);
		if (costume != null) {
			tooltip.add(Component.literal(slot ? "Worn at the neck, it dresses you as " : "Held in your off hand, it dresses you as ")
					.append(stack.getHoverName().getString()).append(".").withStyle(ChatFormatting.LIGHT_PURPLE));
		} else {
			tooltip.add(Component.literal("Renamed at an anvil to " + com.omnispell.costume.Costumes.namesForText() + ", it gives you their look.").withStyle(ChatFormatting.DARK_GRAY));
		}
	}
}
