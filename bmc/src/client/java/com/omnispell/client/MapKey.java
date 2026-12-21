package com.omnispell.client;

import com.omnispell.Omnispell;
import net.fabricmc.loader.api.FabricLoader;

/**
 * One key for Xaero's minimap: the first press shows it, the second makes it large, the third puts it away. Xaero's
 * Minimap is reached by name at run time, so Omnispell runs the same without it (the key is then not offered).
 */
public final class MapKey {
	public static final boolean XAERO = FabricLoader.getInstance().isModLoaded("xaerominimap");
	private static boolean failed;

	private MapKey() {
	}

	/** 0 while the minimap is hidden, 1 while it is shown, 2 while it is shown large; -1 if Xaero cannot be read. */
	public static int state() {
		try {
			if (!shown()) return 0;
			Object processor = processor();
			return processor != null && (boolean) processor.getClass().getMethod("isEnlargedMap").invoke(processor) ? 2 : 1;
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			fail(e);
			return -1;
		}
	}

	/** Moves on to the next of hidden, shown and large. */
	public static void press() {
		if (!XAERO || failed) return;
		try {
			int state = state();
			if (state < 0) return;
			if (state == 0) {
				enlarge(false);
				toggle();
			} else if (state == 1) {
				enlarge(true);
			} else {
				enlarge(false);
				toggle();
			}
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			fail(e);
		}
	}

	private static void fail(Throwable e) {
		if (!failed) Omnispell.LOG.warn("The map key could not reach Xaero's Minimap", e);
		failed = true;
	}

	private static Object settings() throws ReflectiveOperationException {
		Object mod = Class.forName("xaero.common.HudMod").getField("INSTANCE").get(null);
		return mod.getClass().getMethod("getSettings").invoke(mod);
	}

	private static Object option() throws ReflectiveOperationException {
		return Class.forName("xaero.common.settings.ModOptions").getField("MINIMAP").get(null);
	}

	private static boolean shown() throws ReflectiveOperationException {
		Object settings = settings();
		return (boolean) settings.getClass().getMethod("getClientBooleanValue", option().getClass()).invoke(settings, option());
	}

	private static void toggle() throws ReflectiveOperationException {
		Object settings = settings();
		settings.getClass().getMethod("toggleBooleanOptionValue", option().getClass()).invoke(settings, option());
	}

	private static Object processor() throws ReflectiveOperationException {
		Object module = Class.forName("xaero.hud.minimap.BuiltInHudModules").getField("MINIMAP").get(null);
		Object session = module.getClass().getMethod("getCurrentSession").invoke(module);
		return session == null ? null : session.getClass().getMethod("getProcessor").invoke(session);
	}

	private static void enlarge(boolean large) throws ReflectiveOperationException {
		Object processor = processor();
		if (processor == null) return;
		Class<?> type = processor.getClass();
		if ((boolean) type.getMethod("isEnlargedMap").invoke(processor) == large) return;
		type.getMethod("setEnlargedMap", boolean.class).invoke(processor, large);
		type.getMethod("setToResetImage", boolean.class).invoke(processor, true);
		type.getMethod("instantZoom").invoke(processor);
	}
}
