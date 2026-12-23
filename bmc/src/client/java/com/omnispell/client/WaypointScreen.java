package com.omnispell.client;

import com.omnispell.net.OmniNet;
import com.omnispell.waypoint.Waypoints;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Rename a waypoint pair and pick its colour. Both ends change together. A colour other pairs have is marked with their sets. */
public class WaypointScreen extends PaperScreen {
	private static final int CELL = 20;
	private final String pairId;
	private String name;
	private int color;
	private final int wasColor;
	private EditBox nameBox;
	/** For each colour, the names of the other pairs that have it. */
	private final String[][] taken;

	public WaypointScreen(String pairId, String name, int color, String taken) {
		super("Waypoint pair");
		this.pairId = pairId;
		this.name = name;
		this.color = Math.floorMod(color, Waypoints.COLORS.length);
		wasColor = this.color;
		String[][] read = com.omnispell.data.WordBank.GSON.fromJson(taken, String[][].class);
		this.taken = read != null && read.length == Waypoints.COLORS.length ? read : new String[Waypoints.COLORS.length][0];
	}

	@Override
	protected void init() {
		page(232, 131);
		nameBox = new EditBox(font, px + 18, py + 27, pw - 36, 12, Component.literal("Name"));
		nameBox.setBordered(false);
		nameBox.setMaxLength(32);
		nameBox.setValue(name);
		nameBox.setResponder(text -> name = text); // kept if the window changes size
		addWidget(nameBox); // it takes the typing; the words are drawn as ink on the page
		setInitialFocus(nameBox);
	}

	private String tooltip(int i) {
		if (taken[i].length == 0) return Waypoints.COLOR_NAMES[i];
		java.util.List<String> names = java.util.Arrays.stream(taken[i]).filter(n -> !n.isBlank()).toList();
		return Waypoints.COLOR_NAMES[i] + ": taken" + (names.isEmpty() ? "" : " by " + String.join(", ", names));
	}

	private void done() {
		ClientPlayNetworking.send(new OmniNet.EditWaypoint(pairId, name, color));
		onClose();
	}

	@Override
	protected void draw(GuiGraphics g, Font font) {
		BookArt.inset(g, art, px + 14, py + 23, px + pw - 14, py + 39);
		String tail = font.plainSubstrByWidth(name, pw - 42, true);
		g.omni$text(font, tail, px + 18, py + 27, BookArt.TEXT, false);
		if (nameBox.isFocused() && net.minecraft.Util.getMillis() / 300 % 2 == 0) g.fill(px + 18 + font.width(tail), py + 26, px + 19 + font.width(tail), py + 36, BookArt.TEXT);
		for (int i = 0; i < Waypoints.COLORS.length; i++) {
			int index = i, cx = px + 17 + (i % 10) * CELL, cy = py + 47 + (i / 10) * CELL;
			BookArt.inset(g, art, cx, cy, cx + 18, cy + 18);
			g.fill(cx + 2, cy + 2, cx + 16, cy + 16, 0xFF000000 | Waypoints.COLORS[i]);
			if (i == color) g.omni$outline(cx, cy, 18, 18, BookArt.TEXT);
			int others = taken[i].length;
			if (others > 0) { // the sets it already has
				String mark = others > 2 ? "\u00D7" + others : others == 2 ? "AB" : "A";
				g.omni$text(font, mark, cx + 9 - font.width(mark) / 2, cy + 5, 0xFFFFFFFF, true);
			}
			if (over(cx, cy, 18, 18)) tip = Component.literal(tooltip(i));
			hit(cx, cy, 18, 18, () -> color = index);
		}
		if (taken[color].length > 0) {
			String joins = "Becomes " + Waypoints.COLOR_NAMES[color] + " " + Waypoints.letter(taken[color].length) + ", in the same loop";
			if (color == wasColor) joins = "Looped with other " + Waypoints.COLOR_NAMES[color] + " pairs";
			g.omni$text(font, joins, px + pw / 2 - font.width(joins) / 2, py + 92, BookArt.TEXT, false);
		}
		button(g, px + pw / 2 - 35, py + 107, 70, 15, "Done", true, this::done);
	}

	@Override
	public boolean keyPressed(int key, int scan, int modifiers) {
		if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || key == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER) {
			done();
			return true;
		}
		return super.keyPressed(key, scan, modifiers);
	}
}
