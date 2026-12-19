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
				&& c.levelRenderer.countRenderedSections() > 0, 20 * 300);
		var server = Threads.computeOnClient(c -> c.getSingleplayerServer());
		return new TestSingleplayerContext(new TestServerContext(server));
	}
}
