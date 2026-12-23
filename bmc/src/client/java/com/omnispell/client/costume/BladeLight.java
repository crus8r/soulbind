package com.omnispell.client.costume;

import com.omnispell.item.OmniItems;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;

/** With Sodium Dynamic Lights (part of Better MC), the Aegis Blade lights the ground around its holder a little. */
public final class BladeLight {
	private BladeLight() {
	}

	private static final int LIGHT = 7;

	public static void register() {
		if (!FabricLoader.getInstance().isModLoaded("sodiumdynamiclights")) return;
		try {
			Class<?> handler = Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandler");
			Object ours = Proxy.newProxyInstance(handler.getClassLoader(), new Class<?>[]{handler}, (self, method, args) -> switch (method.getName()) {
				case "getLuminance" -> args[0] instanceof LivingEntity holder ? of(holder) : 0;
				case "isWaterSensitive" -> false;
				case "equals" -> self == args[0];
				case "hashCode" -> System.identityHashCode(self);
				default -> "Aegis Blade light";
			});
			Method add = Class.forName("dev.lambdaurora.lambdynlights.api.DynamicLightHandlers").getMethod("registerDynamicLightHandler", EntityType.class, handler);
			add.invoke(null, EntityType.PLAYER, ours);
		} catch (ReflectiveOperationException | LinkageError e) {
			// A version without this API: the blade itself still shines.
		}
	}

	public static int of(LivingEntity holder) {
		boolean shines = HeldBlade.shown(holder, holder.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).is(OmniItems.AEGIS_BLADE)
				|| HeldBlade.shown(holder, holder.getOffhandItem(), ItemDisplayContext.THIRD_PERSON_LEFT_HAND).is(OmniItems.AEGIS_BLADE);
		return shines ? LIGHT : 0;
	}
}
