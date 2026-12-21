package com.omnispell.client;

import com.omnispell.Omnispell;
import com.omnispell.spell.Spell;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

import java.util.List;

/** The small marks for kinds of spell and kinds of word, tinted as they are drawn (made by tools/icons.py). */
public final class Icons {
	public static final int SIZE = 9;
	private static final ResourceLocation SHEET = Omnispell.id("textures/gui/icons.png");
	private static final List<String> ORDER = List.of("attack", "defense", "conjuration", "exploration", "ritual",
			"base", "command", "intention", "charge", "source", "attribute");

	private Icons() {
	}

	public static void draw(GuiGraphics g, String name, int x, int y, int rgb) {
		int at = ORDER.indexOf(name);
		if (at < 0) at = ORDER.indexOf("exploration");
		com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		g.setColor((rgb >> 16 & 255) / 255f, (rgb >> 8 & 255) / 255f, (rgb & 255) / 255f, 1f);
		g.blit(SHEET, x, y, at * 10, 0, SIZE, SIZE, 128, 16);
		g.setColor(1f, 1f, 1f, 1f);
	}

	/** With the game's own kind of shadow under it. */
	public static void shadowed(GuiGraphics g, String name, int x, int y, int rgb) {
		draw(g, name, x + 1, y + 1, (rgb & 0xFCFCFC) >> 2);
		draw(g, name, x, y, rgb);
	}

	public static String of(Spell spell) {
		return spell.isRitual() ? "ritual" : spell.type;
	}

	/** A spell's colour as ink: darkened where it would be too pale to read on the page. */
	public static int ink(int rgb) {
		int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
		double light = (0.3 * r + 0.59 * g + 0.11 * b) / 255;
		double k = light > 0.45 ? 0.45 / light : 1;
		return (int) (r * k) << 16 | (int) (g * k) << 8 | (int) (b * k);
	}
}
