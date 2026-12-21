package com.omnispell.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.omnispell.net.OmniNet;
import com.omnispell.waypoint.Waypoints;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * A summoned waypoint: where should it go? The colours in use stand boxed with their names above them (a colour
 * no waypoint wears cannot be chosen); below, the realms it can open onto.
 */
public class SummonedScreen extends Screen {
	private static final int PW = 236, COLS = 5, CW = 44, CH = 30;
	private final String where;
	private final int[] counts = new int[Waypoints.COLORS.length];
	private final String[] names = new String[Waypoints.COLORS.length];
	private final String[] realmNames, realmWhy;
	private final int[] realmIndex;
	private final boolean[] realmOk;
	private int px, py, ph;
	private String hover = "";

	public SummonedScreen(String json) {
		super(Component.literal("Summoned waypoint"));
		JsonObject o = JsonParser.parseString(json).getAsJsonObject();
		where = o.get("x").getAsInt() + " " + o.get("y").getAsInt() + " " + o.get("z").getAsInt();
		JsonArray colours = o.getAsJsonArray("colours");
		for (int i = 0; i < counts.length && i < colours.size(); i++) {
			JsonObject c = colours.get(i).getAsJsonObject();
			counts[i] = c.get("count").getAsInt();
			String n = c.get("name").getAsString();
			names[i] = n.isEmpty() ? Waypoints.COLOR_NAMES[i] : n;
		}
		JsonArray realms = o.getAsJsonArray("realms");
		realmNames = new String[realms.size()];
		realmWhy = new String[realms.size()];
		realmOk = new boolean[realms.size()];
		realmIndex = new int[realms.size()];
		for (int i = 0; i < realms.size(); i++) {
			JsonObject r = realms.get(i).getAsJsonObject();
			realmNames[i] = r.get("name").getAsString();
			realmIndex[i] = r.get("index").getAsInt();
			realmOk[i] = r.get("ok").getAsBoolean();
			realmWhy[i] = r.get("why").getAsString();
		}
	}

	private int rows() {
		return (Waypoints.COLORS.length + COLS - 1) / COLS;
	}

	private int realmTop() {
		return py + 28 + rows() * CH + 16;
	}

	@Override
	protected void init() {
		ph = 28 + rows() * CH + 16 + ((realmNames.length + 1) / 2) * 20 + 26;
		px = (width - PW) / 2;
		py = Math.max(4, (height - ph) / 2);
		for (int i = 0; i < realmNames.length; i++) {
			int realm = realmIndex[i];
			int bx = px + 10 + (i % 2) * 110, by = realmTop() + (i / 2) * 20;
			Button b = Button.builder(Component.literal(realmNames[i]), x -> choose("r", realm)).bounds(bx, by, 106, 18).build();
			b.active = realmOk[i];
			addRenderableWidget(b);
		}
	}

	private void choose(String kind, int index) {
		ClientPlayNetworking.send(new OmniNet.BookAction("summoned", where + "|" + kind + "|" + index));
		onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int cellX(int i) {
		return px + 10 + (i % COLS) * CW;
	}

	private int cellY(int i) {
		return py + 28 + (i / COLS) * CH + 9;
	}

	@Override
	public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
		Font font = Minecraft.getInstance().font;
		g.fill(px, py, px + PW, py + ph, 0xF0141824);
		g.omni$outline(px, py, PW, ph, 0xFFB48CFF);
		g.omni$text(font, "Where should it go?", px + 10, py + 10, 0xFFD8E0F0, false);
		hover = "";
		for (int i = 0; i < Waypoints.COLORS.length; i++) {
			int cx = cellX(i), cy = cellY(i);
			boolean used = counts[i] > 0;
			int colour = Waypoints.COLORS[i];
			if (used) {
				String label = names[i];
				while (font.width(label) > CW - 4 && label.length() > 1) label = label.substring(0, label.length() - 1);
				if (!label.equals(names[i]) && label.length() > 1) label = label.substring(0, label.length() - 1) + ".";
				g.omni$text(font, label, cx + (CW - 6 - font.width(label)) / 2, cy - 9, 0xFF000000 | colour, false);
				g.fill(cx, cy, cx + CW - 6, cy + 16, 0xFF000000 | colour);
				g.omni$outline(cx - 1, cy - 1, CW - 4, 18, 0xFFFFFFFF);
			} else {
				int dim = ((colour >> 16 & 0xFF) / 4) << 16 | ((colour >> 8 & 0xFF) / 4) << 8 | (colour & 0xFF) / 4;
				g.fill(cx + 4, cy + 3, cx + CW - 10, cy + 13, 0xFF000000 | dim);
			}
			if (mouseX >= cx && mouseX < cx + CW - 6 && mouseY >= cy && mouseY < cy + 16) {
				hover = used ? names[i] + " (" + counts[i] + (counts[i] == 1 ? " waypoint)" : " waypoints, one at random)") : "No waypoint wears " + Waypoints.COLOR_NAMES[i] + ".";
			}
		}
		g.omni$text(font, "Or open a way to a realm (twenty seconds):", px + 10, realmTop() - 12, 0xFF9AA4C0, false);
		for (int i = 0; i < realmNames.length; i++) {
			int bx = px + 10 + (i % 2) * 110, by = realmTop() + (i / 2) * 20;
			if (!realmOk[i] && mouseX >= bx && mouseX < bx + 106 && mouseY >= by && mouseY < by + 18) hover = realmWhy[i];
		}
		if (!hover.isEmpty()) g.omni$text(font, hover, px + 10, py + ph - 14, 0xFFD8E0F0, false);
		super.render(g, mouseX, mouseY, partial);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		for (int i = 0; i < Waypoints.COLORS.length; i++) {
			int cx = cellX(i), cy = cellY(i);
			if (counts[i] > 0 && mouseX >= cx && mouseX < cx + CW - 6 && mouseY >= cy && mouseY < cy + 16) {
				choose("c", i);
				return true;
			}
		}
		return super.mouseClicked(mouseX, mouseY, button);
	}
}
