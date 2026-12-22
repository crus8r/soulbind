package com.omnispell.client;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;
import org.slf4j.LoggerFactory;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Better MC lays out the pause menu with FancyMenu, and its buttons lie over the game's own. Its layout is switched
 * off before FancyMenu reads it, so the game's normal menu shows. Only the file as Better MC ships it is touched:
 * one edited since carries another time. It runs before the game loads, so it uses no class of the game or of Omnispell.
 */
public final class PauseLayout implements PreLaunchEntrypoint {
	private static final String SHIPPED = "last_edited_time = 1734095905623";

	@Override
	public void onPreLaunch() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("fancymenu/customization/menu.txt");
		try {
			if (!Files.isRegularFile(file)) return;
			String text = Files.readString(file);
			if (!text.contains("identifier = pause_screen") || !text.contains(SHIPPED) || !text.contains("is_enabled = true")) return;
			Files.writeString(file, text.replaceFirst("is_enabled = true", "is_enabled = false"));
		} catch (Exception e) {
			LoggerFactory.getLogger("omnispell").warn("Could not switch off Better MC's pause menu layout", e);
		}
	}
}
