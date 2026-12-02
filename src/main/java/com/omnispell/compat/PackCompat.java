package com.omnispell.compat;

import com.omnispell.Omnispell;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Small mends for the content pack's mods, where one would otherwise crash a world. Each only acts if its mod is
 * installed, and only touches what that mod would have done itself a moment later.
 */
public final class PackCompat {
	private PackCompat() {
	}

	public static void register() {
		// The world's threats grow with the player: blood moons weighed by power (with the data pack that asks for it).
		if (FabricLoader.getInstance().isModLoaded("enhancedcelestials2core")) LunarPower.register();
		net.fabricmc.fabric.api.resource.v1.ResourceLoader.registerBuiltinPack(Omnispell.id("threat_scaling"), FabricLoader.getInstance().getModContainer(Omnispell.MOD_ID).orElseThrow(),
				net.fabricmc.fabric.api.resource.v1.pack.PackActivationType.ALWAYS_ENABLED);
		if (FabricLoader.getInstance().isModLoaded("undeadnights")) {
			// Undead Nights reads its saved state when the server has fully started, but creatures can unload before
			// that (while a new world's spawn is made), and it then crashes looking for that state. It is given the same
			// state as soon as the overworld exists.
			ServerLevelEvents.LOAD.register((server, level) -> {
				if (level.dimension() == Level.OVERWORLD) undeadNightsState(level);
			});
		}
	}

	private static void undeadNightsState(ServerLevel overworld) {
		try {
			Class<?> mod = Class.forName("net.petemc.undeadnights.UndeadNights");
			var field = mod.getField("serverState");
			if (field.get(null) != null) return;
			Class<?> state = Class.forName("net.petemc.undeadnights.util.StateSaverAndLoader");
			Object type = state.getMethod("createStateType").invoke(null);
			Object data = overworld.getDataStorage().computeIfAbsent((net.minecraft.world.level.saveddata.SavedDataType<?>) type);
			field.set(null, data);
		} catch (ReflectiveOperationException | RuntimeException e) {
			Omnispell.LOG.warn("Could not prepare Undead Nights' state early: {}", e.toString());
		}
	}
}
