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
 * Another mod's key that lands on a spell key out of the box (Field Guide opens on B, the fifth spell's key) would
 * swallow that spell. Once, and only while it is still on its own default, such a key is moved to a free one. A key
 * the player has set themselves is never touched, and one moved once is never moved again.
 */
public final class KeyClash {
	private static final int[] FREE = {InputConstants.KEY_J, InputConstants.KEY_K, InputConstants.KEY_U, InputConstants.KEY_Y,
			InputConstants.KEY_N, InputConstants.KEY_M, InputConstants.KEY_O, InputConstants.KEY_I, InputConstants.KEY_P};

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
		boolean changed = false;
		for (KeyMapping other : client.options.keyMappings) {
			if (ours.contains(other) || other.isUnbound() || !other.isDefault() || moved.contains(other.getName())) continue;
			if (other.getCategory().id().getNamespace().equals("minecraft")) continue; // the game's own keys are left alone
			KeyMapping clash = null;
			for (KeyMapping mine : ours) if (!mine.isUnbound() && other.same(mine)) clash = mine;
			if (clash == null) continue;
			InputConstants.Key free = freeKey(client);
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

	private static InputConstants.Key freeKey(Minecraft client) {
		outer:
		for (int code : FREE) {
			InputConstants.Key key = InputConstants.Type.KEYBOARD.getOrCreate(code);
			for (KeyMapping m : client.options.keyMappings) if (key.getName().equals(m.saveString())) continue outer;
			return key;
		}
		return null;
	}
}
