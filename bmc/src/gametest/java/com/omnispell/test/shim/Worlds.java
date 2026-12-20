package com.omnispell.test.shim;

import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Opens a fresh singleplayer world as Fabric's test world builder does. */
public final class Worlds {
	private static int made;

	private Worlds() {
	}

	public static TestSingleplayerContext create(boolean consistent) {
		String name = "omnispell-test-" + (made++);
		// Every test world starts fresh, as Fabric's do: a folder left from an earlier run goes first.
		java.nio.file.Path folder = net.minecraft.client.Minecraft.getInstance().gameDirectory.toPath().resolve("saves").resolve(name);
		if (java.nio.file.Files.exists(folder)) {
			try (var walk = java.nio.file.Files.walk(folder)) {
				walk.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
			} catch (java.io.IOException e) {
				throw new java.io.UncheckedIOException(e);
			}
		}
		Threads.runOnClient(c -> {
			GameRules rules = new GameRules();
			if (consistent) {
				rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
				rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
				rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
				rules.getRule(GameRules.RULE_SPAWN_RADIUS).set(0, null);
			}
			LevelSettings settings = new LevelSettings(name, GameType.SURVIVAL, false, Difficulty.NORMAL, true, rules,
					net.fabricmc.fabric.impl.resource.loader.ModResourcePackUtil.createDefaultDataConfiguration());
			WorldOptions options = consistent ? new WorldOptions(1L, false, false) : new WorldOptions(WorldOptions.randomSeed(), true, false);
			var preset = consistent ? WorldPresets.FLAT : WorldPresets.NORMAL;
			c.createWorldOpenFlows().createFreshLevel(name, settings, options,
					registries -> registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(preset).value().createWorldDimensions(),
					new TitleScreen());
		});
		Threads.waitUntilClient(c -> c.player != null && c.level != null && c.getSingleplayerServer() != null && c.screen == null
				&& c.getOverlay() == null && drawn(c), 20 * 300);
		// Sodium draws the world itself, so give its first chunks a moment to appear.
		if (net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("sodium")) Threads.waitTicks(40);
		var server = Threads.computeOnClient(c -> c.getSingleplayerServer());
		return new TestSingleplayerContext(new TestServerContext(server));
	}

	/** Whether the world around the player has started to draw. Sodium replaces the vanilla renderer, whose count stays 0. */
	private static boolean drawn(net.minecraft.client.Minecraft c) {
		try {
			if (c.levelRenderer.countRenderedSections() > 0) return true;
		} catch (RuntimeException e) {
			// Sodium's renderer is not set up yet
		}
		return net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("sodium")
				&& c.level.hasChunk(c.player.getBlockX() >> 4, c.player.getBlockZ() >> 4);
	}
}
