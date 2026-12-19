package com.omnispell.mixin;

import dev.corgitaco.enhancedcelestials.lunarevent.LunarEventInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.List;

/**
 * Enhanced Celestials' blood moons rise only as often as the world's power allows (see ThreatScale): a blood moon the
 * forecast draws for a night the world has not earned is left out, and that night is an ordinary one. Does nothing
 * without the mod.
 */
@Pseudo
@Mixin(targets = "dev.corgitaco.enhancedcelestials.lunarevent.EnhancedCelestialsLunarForecastWorldData", remap = false)
public abstract class LunarGateMixin {
	@Redirect(method = "createOrUpdateForecast", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z"), require = 0)
	private boolean omnispell$earnedBloodMoon(List<Object> forecast, Object entry) {
		if (entry instanceof LunarEventInstance event && event.getLunarEventKey().location().getPath().contains("blood")
				&& !com.omnispell.world.ThreatScale.lunarTonight(event.scheduledDay())) {
			return false;
		}
		return forecast.add(entry);
	}
}
