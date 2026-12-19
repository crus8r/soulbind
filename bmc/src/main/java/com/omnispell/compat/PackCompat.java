package com.omnispell.compat;

/**
 * Small mends for the pack's mods. On 1.21.1 the world's threats are weighed by power through mixins alone:
 * Undead Nights' hordes (HordeGateMixin) and Enhanced Celestials' blood moons (LunarGateMixin), each acting only
 * when its mod is installed.
 */
public final class PackCompat {
	private PackCompat() {
	}

	public static void register() {
	}
}
