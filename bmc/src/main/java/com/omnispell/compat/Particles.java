package com.omnispell.compat;

import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;

/** Coloured dust from a packed 0xRRGGBB colour, as newer Minecraft takes it. A character's spell takes that character's colours (see Tint). */
public final class Particles {
	private Particles() {}

	public static Vector3f rgb(int color) {
		return new Vector3f(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f);
	}

	public static DustParticleOptions dust(int color, float size) {
		return new DustParticleOptions(rgb(com.omnispell.costume.Tint.of(color & 0xFFFFFF)), Math.max(0.01f, Math.min(4f, size)));
	}

	public static DustColorTransitionOptions dust(int from, int to, float size) {
		return new DustColorTransitionOptions(rgb(com.omnispell.costume.Tint.of(from & 0xFFFFFF)), rgb(com.omnispell.costume.Tint.of(to & 0xFFFFFF)), Math.max(0.01f, Math.min(4f, size)));
	}
}
