package com.omnispell.client;

import com.omnispell.spell.Fx;
import com.omnispell.spell.Spell;

/** Colours for a spell, for the HUD and the book. */
public final class SpellLook {
	private SpellLook() {
	}

	public static int color(Spell spell) {
		return Fx.color(spell.visual.color1);
	}

	public static int tierColor(int tier) {
		return switch (tier) {
			case 1 -> 0xFFB0B8C8;
			case 2 -> 0xFF6FCF7F;
			case 3 -> 0xFF5FA8FF;
			case 4 -> 0xFFC080FF;
			default -> 0xFFFFC040;
		};
	}
}
