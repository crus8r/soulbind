package com.omnispell.compat;

import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

/** Newer-Minecraft player calls, answered by 1.21.1's own (injected into Player). */
public interface PlayerCompat {
	default void omni$sendOverlayMessage(Component message) {
		((Player) this).displayClientMessage(message, true);
	}

	default void omni$sendSystemMessage(Component message, boolean overlay) {
		((Player) this).displayClientMessage(message, overlay);
	}
}
