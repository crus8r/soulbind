package com.omnispell.client.costume;

import com.omnispell.Omnispell;
import com.omnispell.costume.Costumes;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Which costume a player is wearing: a renamed amulet in the necklace slot (with the Accessories mod, as in Better MC),
 * or held in the off hand (see {@link Costumes#worn}).
 */
public final class CostumeState {
	private CostumeState() {
	}

	private static final boolean ACCESSORIES = FabricLoader.getInstance().isModLoaded("accessories");

	public static String worn(Player player) {
		return Costumes.worn(player);
	}

	public static ResourceLocation skin(String costume) {
		return Omnispell.id("textures/entity/costume/" + costume + ".png");
	}

	/** Kept apart so nothing loads Accessories' classes when it is not installed. */
	private static final class AccessoriesHook {
		static void noRenderer() {
			io.wispforest.accessories.api.client.AccessoriesRendererRegistry.registerNoRenderer(com.omnispell.item.OmniItems.AMULET);
		}
	}

	/** The amulet is drawn by the costume itself, not as a trinket on the chest. */
	public static void registerRendering() {
		if (!ACCESSORIES) return;
		try {
			AccessoriesHook.noRenderer();
		} catch (Throwable t) {
			Omnispell.LOG.warn("Accessories did not take the amulet's renderer: {}", t.toString());
		}
	}
}
