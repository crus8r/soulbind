package com.omnispell.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** A small screen on one page of the book: the waypoint screens. */
abstract class PaperScreen extends Screen {
	private record Spot(int x, int y, int w, int h, Runnable action) {
		boolean has(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Spot> spots = new ArrayList<>();
	protected boolean art;
	protected int px, py, pw, ph;
	protected int mouseX, mouseY;
	protected Component tip;

	PaperScreen(String title) {
		super(Component.literal(title));
	}

	/** Sets the page in the middle of the screen. */
	protected void page(int w, int h) {
		art = BookArt.installed();
		pw = w;
		ph = h;
		px = (width - pw) / 2;
		py = Math.max(8, (height - ph) / 2 - 3);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** The world is dimmed and blurred first; the page is then drawn sharp over it. */
	@Override
	public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
		super.renderBackground(g, mx, my, partial);
		mouseX = mx;
		mouseY = my;
		tip = null;
		spots.clear();
		BookArt.page(g, art, px, py, pw, ph);
		Font font = Minecraft.getInstance().font;
		String name = title.getString();
		g.omni$text(font, name, px + (pw - font.width(name)) / 2, py + 4, BookArt.STRONG, false);
		g.fill(px + 8, py + 15, px + pw - 8, py + 16, BookArt.LINE);
		draw(g, font);
	}

	protected abstract void draw(GuiGraphics g, Font font);

	@Override
	public void render(GuiGraphics g, int mx, int my, float partial) {
		super.render(g, mx, my, partial);
		if (tip != null) g.renderTooltip(Minecraft.getInstance().font, Minecraft.getInstance().font.split(tip, 200), mx, my);
	}

	protected boolean over(int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	protected void hit(int x, int y, int w, int h, Runnable action) {
		spots.add(new Spot(x, y, w, h, action));
	}

	protected void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean enabled, Runnable action) {
		BookArt.button(g, art, x, y, w, h, label, enabled, false, enabled && over(x, y, w, h));
		if (enabled) hit(x, y, w, h, action);
	}

	@Override
	public boolean mouseClicked(double mx, double my, int button) {
		for (Spot spot : List.copyOf(spots)) {
			if (!spot.has(mx, my)) continue;
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
			spot.action.run();
			return true;
		}
		return super.mouseClicked(mx, my, button);
	}
}
