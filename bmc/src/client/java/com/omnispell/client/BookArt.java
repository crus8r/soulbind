package com.omnispell.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * The page and its pieces, shared by the Book of Words and the waypoint screens: the Aether's lore book and buttons,
 * drawn from that mod's own files as the game runs, or plain ones drawn here where it is not installed.
 */
final class BookArt {
	static final int PAGE = 0xFFEDEDED, LINE = 0xFFC8C8C8;
	static final int TEXT = 0xFF404040, DIM = 0xFF757575, FAINT = 0xFF9E9E9E, STRONG = 0xFF3C5461, ACCENT = 0xFF4B55A0;
	static final ResourceLocation BOOK = ResourceLocation.fromNamespaceAndPath("aether", "textures/gui/menu/lore_book.png");
	private static final ResourceLocation BUTTON = ResourceLocation.fromNamespaceAndPath("aether", "menu/lore_button");
	private static final ResourceLocation BUTTON_LIT = ResourceLocation.fromNamespaceAndPath("aether", "menu/lore_button_highlighted");

	private BookArt() {
	}

	/** Is the Aether's art there to use? Asked once as a screen opens. */
	static boolean installed() {
		var files = Minecraft.getInstance().getResourceManager();
		return files.getResource(BOOK).isPresent() && files.getResource(ResourceLocation.fromNamespaceAndPath("aether", "textures/gui/sprites/menu/lore_button.png")).isPresent();
	}

	static String fit(String text, int width) {
		Font f = Minecraft.getInstance().font;
		if (f.width(text) <= width) return text;
		return f.plainSubstrByWidth(text, Math.max(4, width - f.width("…"))) + "…";
	}

	static void button(GuiGraphics g, boolean art, int x, int y, int w, int h, String label, boolean enabled, boolean lit, boolean hover) {
		if (art) {
			com.mojang.blaze3d.systems.RenderSystem.enableBlend();
			if (!enabled) g.setColor(1f, 1f, 1f, 0.4f);
			g.blitSprite(lit ? BUTTON_LIT : BUTTON, x, y, w, h);
			g.setColor(1f, 1f, 1f, 1f);
		} else {
			int a = enabled ? 0xFF000000 : 0x66000000;
			g.fill(x, y, x + w, y + h, a | 0xFFFFFF);
			g.fill(x, y, x + w - 1, y + h - 1, a | 0x373737);
			g.fill(x + 1, y + 1, x + w - 1, y + h - 1, a | (lit ? 0x8B8BB9 : 0x8B8B8B));
		}
		// lit is the one chosen; under the pointer the label turns the pale yellow of the game's own buttons
		g.drawCenteredString(Minecraft.getInstance().font, fit(label, w - 2), x + w / 2, y + (h - 8) / 2, !enabled ? 0xFFF4F4F4 : hover ? 0xFFFFFFA0 : 0xFFFFFFFF);
	}

	/** A picked row: the Aether's lit button, stretched along the line. */
	static void picked(GuiGraphics g, boolean art, int x1, int y1, int x2, int y2) {
		if (art) {
			g.blitSprite(BUTTON_LIT, x1, y1, x2 - x1, y2 - y1);
			return;
		}
		g.fill(x1, y1, x2, y2, 0xFFFFFFFF);
		g.fill(x1, y1, x2 - 1, y2 - 1, 0xFF373758);
		g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, 0xFF8B8BB9);
	}

	/** A hollow pressed into the page: the slot printed in the Aether's book, cut so its one-pixel edge keeps its size. */
	static void inset(GuiGraphics g, boolean art, int x1, int y1, int x2, int y2) {
		int w = x2 - x1, h = y2 - y1;
		if (w < 3 || h < 3) return;
		if (!art) {
			g.fill(x1, y1, x2, y2, 0xFFF8F8F8);
			g.fill(x1, y1, x2 - 1, y2 - 1, 0xFFBDBDBD);
			g.fill(x1 + 1, y1 + 1, x2 - 1, y2 - 1, 0xFFDEDEDE);
			return;
		}
		int u = 70, v = 60;
		int[][] cols = {{x1, 1, u, 1}, {x1 + 1, w - 2, u + 1, 16}, {x2 - 1, 1, u + 17, 1}};
		int[][] rows = {{y1, 1, v, 1}, {y1 + 1, h - 2, v + 1, 16}, {y2 - 1, 1, v + 17, 1}};
		for (int[] r : rows) for (int[] c : cols) g.blit(BOOK, c[0], r[0], c[1], r[1], c[2], r[2], c[3], r[3], 256, 256);
	}

	/** A single page in its cover, for the small screens. x, y, w and h are of the page itself. */
	static void page(GuiGraphics g, boolean art, int px, int py, int pw, int ph) {
		int x = px - 7, y = py - 6, w = pw + 14, h = ph + 19;
		if (!art) {
			g.fill(x, y + 2, x + w, y + h, 0xFF1C2C36);
			g.fill(x + 1, y + 3, x + w - 1, y + h - 1, 0xFF486575);
			g.fill(x + 6, y + 2, x + w - 6, y + h - 6, 0xFF9E9E9E);
			g.fill(x + 7, y + 2, x + w - 7, y + h - 12, PAGE);
			return;
		}
		int[][] rows = {{y, 10, 0, 10}, {y + 10, h - 27, 10, 78}, {y + h - 17, 17, 88, 17}};
		for (int[] r : rows) {
			g.blit(BOOK, x, r[0], 12, r[1], 0, r[2], 12, r[3], 256, 256);
			int half = (w - 24) / 2; // its top and foot rise to the middle, as a page's do
			g.blit(BOOK, x + 12, r[0], half, r[1], 12, r[2], 50, r[3], 256, 256);
			g.blit(BOOK, x + 12 + half, r[0], w - 24 - half, r[1], 172, r[2], 50, r[3], 256, 256);
			g.blit(BOOK, x + w - 12, r[0], 12, r[1], 222, r[2], 12, r[3], 256, 256);
		}
	}
}
