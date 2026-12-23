package com.omnispell.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.omnispell.Omnispell;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Another mod's key that lands on one of Omnispell's out of the box (Field Guide opens on B, the fifth spell's key)
 * would swallow it. Once, and only while it is still on its own default, such a key is moved to a free one. A key
 * the player has set themselves is never touched, and one moved once is never moved again.
 */
public final class KeyClash {
	private static final int[] FREE = {InputConstants.KEY_J, InputConstants.KEY_K, InputConstants.KEY_U, InputConstants.KEY_Y,
			InputConstants.KEY_N, InputConstants.KEY_M, InputConstants.KEY_O, InputConstants.KEY_I, InputConstants.KEY_P};

	/** Where a key goes when it has to move, if that key is free: Xaero's world map gives M to the minimap. */
	private static final java.util.Map<String, Integer> PREFERRED = java.util.Map.of("gui.xaero_open_map", InputConstants.KEY_COMMA);

	/** Just Zoom holds C, the third spell's key: every such cast zoomed the view. It is left without a key. */
	private static final String ZOOM = "justzoom.keybinds.keybind.zoom";

	private KeyClash() {
	}

	public static void settle(Minecraft client) {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("omnispell_moved_keys.txt");
		Set<String> moved = new LinkedHashSet<>();
		try {
			if (Files.exists(file)) moved.addAll(Files.readAllLines(file));
		} catch (Exception ignored) {
		}
		List<KeyMapping> ours = new ArrayList<>(List.of(OmnispellClient.CAST));
		ours.add(OmnispellClient.HUD);
		ours.add(OmnispellClient.BOOK);
		if (OmnispellClient.MAP != null) ours.add(OmnispellClient.MAP); // Xaero's world map opens on M out of the box
		boolean changed = false;
		for (KeyMapping other : client.options.keyMappings) {
			// Better MC's own settings put it on C, so it does not count as on its default. Once is enough: it can be given a key again.
			if (other.getName().equals(ZOOM) && !other.isUnbound() && !moved.contains(ZOOM) && on(ours, other)) {
				other.setKey(InputConstants.UNKNOWN);
				moved.add(ZOOM);
				changed = true;
				Omnispell.LOG.info("Took {} off its key", ZOOM);
				continue;
			}
			if (ours.contains(other) || other.isUnbound() || !other.isDefault() || moved.contains(other.getName())) continue;
			if (other.getCategory().startsWith("key.categories.")) continue; // the game's own keys are left alone
			KeyMapping clash = null;
			for (KeyMapping mine : ours) if (!mine.isUnbound() && other.same(mine)) clash = mine;
			if (clash == null) continue;
			Integer wanted = PREFERRED.get(other.getName());
			InputConstants.Key free = wanted == null ? null : freeKey(client, new int[]{wanted});
			if (free == null) free = freeKey(client, FREE);
			if (free == null) continue;
			other.setKey(free);
			moved.add(other.getName());
			changed = true;
			Omnispell.LOG.info("Moved {} from {} (Omnispell's {}) to {}", other.getName(), clash.saveString(), clash.getName(), free.getName());
		}
		if (!changed) return;
		KeyMapping.resetMapping();
		client.options.save();
		try {
			Files.write(file, moved);
		} catch (Exception e) {
			Omnispell.LOG.warn("Could not note which keys were moved", e);
		}
	}

	private static boolean on(List<KeyMapping> ours, KeyMapping other) {
		for (KeyMapping mine : ours) if (!mine.isUnbound() && other.same(mine)) return true;
		return false;
	}

	private static InputConstants.Key freeKey(Minecraft client, int[] codes) {
		outer:
		for (int code : codes) {
			InputConstants.Key key = InputConstants.Type.KEYSYM.getOrCreate(code);
			for (KeyMapping m : client.options.keyMappings) if (key.getName().equals(m.saveString())) continue outer;
			return key;
		}
		return null;
	}
}
