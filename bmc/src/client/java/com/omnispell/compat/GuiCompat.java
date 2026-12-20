package com.omnispell.compat;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/** The newer names for GuiGraphics' drawing calls, so the screens read as they do in the newer version. */
public interface GuiCompat {
	private GuiGraphics self() {
		return (GuiGraphics) this;
	}

	default int omni$text(Font font, String text, int x, int y, int color, boolean shadow) {
		return self().drawString(font, text, x, y, color, shadow);
	}

	default int omni$text(Font font, Component text, int x, int y, int color, boolean shadow) {
		return self().drawString(font, text, x, y, color, shadow);
	}

	default int omni$text(Font font, FormattedCharSequence text, int x, int y, int color, boolean shadow) {
		return self().drawString(font, text, x, y, color, shadow);
	}

	default void omni$centeredText(Font font, String text, int x, int y, int color) {
		self().drawCenteredString(font, text, x, y, color);
	}

	default void omni$centeredText(Font font, Component text, int x, int y, int color) {
		self().drawCenteredString(font, text, x, y, color);
	}

	default void omni$outline(int x, int y, int width, int height, int color) {
		self().renderOutline(x, y, width, height, color);
	}

	default void omni$horizontalLine(int x1, int x2, int y, int color) {
		self().hLine(x1, x2, y, color);
	}

	default void omni$setComponentTooltipForNextFrame(Font font, List<Component> lines, int x, int y) {
		self().renderComponentTooltip(font, lines, x, y);
	}
}
