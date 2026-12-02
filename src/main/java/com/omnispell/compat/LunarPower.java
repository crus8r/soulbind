package com.omnispell.compat;

import com.mojang.serialization.MapCodec;
import dev.corgitaco.enhancedcelestials2core.api.EnhancedCelestialsRegistry;
import dev.corgitaco.enhancedcelestials2core.api.lunarevent.spawnrule.LunarEventSpawnRule;
import dev.corgitaco.enhancedcelestials2core.api.lunarevent.spawnrule.LunarEventSpawnRuleType;
import dev.corgitaco.enhancedcelestials2core.api.lunarevent.spawnrule.SpawnRuleContext;
import net.minecraft.core.Registry;

/**
 * Enhanced Celestials' blood moons rise only as often as the world's power allows: a rule ("omnispell:power") that the
 * blood moons' own chances are given in Omnispell's threat-scaling data pack. Only loaded when Enhanced Celestials is.
 */
public final class LunarPower implements LunarEventSpawnRule {
	public static final LunarPower INSTANCE = new LunarPower();
	public static final MapCodec<LunarPower> CODEC = MapCodec.unit(INSTANCE);
	public static final LunarEventSpawnRuleType<LunarPower> TYPE = () -> CODEC;

	public static void register() {
		Registry.register(EnhancedCelestialsRegistry.LUNAR_EVENT_SPAWN_RULE_TYPE, com.omnispell.Omnispell.id("power"), TYPE);
	}

	@Override
	public boolean passes(SpawnRuleContext context) {
		return com.omnispell.world.ThreatScale.lunarTonight(context.day());
	}

	@Override
	public LunarEventSpawnRuleType<?> type() {
		return TYPE;
	}
}
