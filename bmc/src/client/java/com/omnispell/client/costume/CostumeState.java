package com.omnispell.client.costume;

import com.omnispell.Omnispell;
import com.omnispell.costume.Costumes;
import java.util.WeakHashMap;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

/**
 * Which costume a player is wearing: a renamed amulet in the necklace slot (with the Accessories mod, as in Better MC),
 * or held in the off hand. Looked up at most once a tick per player, since the skin is asked for many times a frame.
 */
public final class CostumeState {
	private CostumeState() {
	}

	private static final boolean ACCESSORIES = FabricLoader.getInstance().isModLoaded("accessories");
	private static final WeakHashMap<Player, Object[]> CACHE = new WeakHashMap<>();

	public static String worn(Player player) {
		if (player == null) return null;
		Object[] cached = CACHE.get(player);
		int tick = player.tickCount;
		if (cached != null && (int) cached[0] == tick) return (String) cached[1];
		String found = look(player);
		CACHE.put(player, new Object[]{tick, found});
		return found;
	}

	private static String look(Player player) {
		if (ACCESSORIES) {
			try {
				String c = AccessoriesHook.costume(player);
				if (c != null) return c;
			} catch (Throwable t) {
				// An Accessories version without this API: fall back to the off hand.
			}
		}
		return Costumes.of(player.getOffhandItem());
	}

	public static ResourceLocation skin(String costume) {
		return Omnispell.id("textures/entity/costume/" + costume + ".png");
	}

	/** Kept apart so nothing loads Accessories' classes when it is not installed. */
	private static final class AccessoriesHook {
		static String costume(Player player) {
			var cap = io.wispforest.accessories.api.AccessoriesCapability.get(player);
			if (cap == null) return null;
			String[] found = new String[1];
			cap.isEquipped(stack -> {
				String c = Costumes.of(stack);
				if (c != null && found[0] == null) found[0] = c;
				return c != null;
			});
			return found[0];
		}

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
