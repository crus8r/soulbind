package com.omnispell.compat;

import net.minecraft.core.particles.DustColorTransitionOptions;
import net.minecraft.core.particles.DustParticleOptions;
import org.joml.Vector3f;

/** Coloured dust from a packed 0xRRGGBB colour, as newer Minecraft takes it. */
public final class Particles {
	private Particles() {}

	public static Vector3f rgb(int color) {
		return new Vector3f(((color >> 16) & 0xFF) / 255f, ((color >> 8) & 0xFF) / 255f, (color & 0xFF) / 255f);
	}

	public static DustParticleOptions dust(int color, float size) {
		return new DustParticleOptions(rgb(color), Math.max(0.01f, Math.min(4f, size)));
	}

	public static DustColorTransitionOptions dust(int from, int to, float size) {
		return new DustColorTransitionOptions(rgb(from), rgb(to), Math.max(0.01f, Math.min(4f, size)));
	}
}
