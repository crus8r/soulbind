package com.omnispell.client;

import com.omnispell.block.MageLichenBlock;
import com.omnispell.item.OmniItems;
import net.fabricmc.fabric.api.blockrenderlayer.v1.BlockRenderLayerMap;
import net.fabricmc.fabric.api.client.rendering.v1.ColorProviderRegistry;
import net.minecraft.client.renderer.RenderType;

/** Which of our blocks are see-through (this version of the game has to be told), and the lichen's colours. */
public final class BlockLooks {
	private BlockLooks() {
	}

	public static void register() {
		BlockRenderLayerMap.INSTANCE.putBlocks(RenderType.translucent(), OmniItems.HARDENED_AIR, OmniItems.UNMADE_LAVA, OmniItems.UNMADE_WATER, OmniItems.UNMADE_STONE, OmniItems.FOREST_PORTAL, OmniItems.MAGE_LICHEN);
		ColorProviderRegistry.BLOCK.register((state, level, pos, index) -> MageLichenBlock.color(state), OmniItems.MAGE_LICHEN);
	}
}
