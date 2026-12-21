package com.omnispell.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.omnispell.net.OmniNet;
import com.omnispell.waypoint.Waypoints;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * A summoned waypoint: where should it go? The colours in use stand boxed with their names above them (a colour
 * no waypoint wears cannot be chosen); below, the realms it can open onto.
 */
public class SummonedScreen extends PaperScreen {
	private static final int PW = 284, COLS = 5, CW = 53, CH = 25;
	private final String where;
	private final int[] counts = new int[Waypoints.COLORS.length];
	private final String[] names = new String[Waypoints.COLORS.length];
	private final String[] realmNames, realmWhy;
	private final int[] realmIndex;
	private final boolean[] realmOk;

	public SummonedScreen(String json) {
		super("Where should it go?");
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

	private int realmTop() {
		return py + 22 + ((Waypoints.COLORS.length + COLS - 1) / COLS) * CH + 18;
	}

	@Override
	protected void init() {
		page(PW, 22 + ((Waypoints.COLORS.length + COLS - 1) / COLS) * CH + 18 + ((realmNames.length + 2) / 3) * 16 + 3);
	}

	private void choose(String kind, int index) {
		ClientPlayNetworking.send(new OmniNet.BookAction("summoned", where + "|" + kind + "|" + index));
		onClose();
	}

	@Override
	protected void draw(GuiGraphics g, Font font) {
		for (int i = 0; i < Waypoints.COLORS.length; i++) {
			int index = i, cx = px + 10 + (i % COLS) * CW, cy = py + 20 + (i / COLS) * CH;
			int w = CW - 4, colour = 0xFF000000 | Waypoints.COLORS[i];
			if (counts[i] == 0) { // no waypoint has it: only a dab of the colour
				g.fill(cx + w / 2 - 3, cy + 12, cx + w / 2 + 3, cy + 18, 0x50000000 | Waypoints.COLORS[i]);
				continue;
			}
			String label = BookArt.fit(names[i], w);
			g.omni$text(font, label, cx + (w - font.width(label)) / 2, cy, BookArt.TEXT, false);
			boolean hover = over(cx, cy, w, 21);
			BookArt.inset(g, art, cx, cy + 9, cx + w, cy + 21);
			g.fill(cx + 2, cy + 11, cx + w - 2, cy + 19, colour);
			if (hover) {
				g.omni$outline(cx, cy + 9, w, 12, BookArt.TEXT);
				tip = Component.literal(names[i] + (counts[i] == 1 ? "" : " (" + counts[i] + " waypoints, one at random)"));
			}
			hit(cx, cy, w, 21, () -> choose("c", index));
		}
		int top = realmTop();
		g.fill(px + 8, top - 15, px + pw - 8, top - 14, BookArt.LINE);
		g.omni$text(font, "Open a way to a realm for 20 seconds", px + 10, top - 11, BookArt.DIM, false);
		int bw = (pw - 20 - 4) / 3;
		for (int i = 0; i < realmNames.length; i++) {
			int realm = realmIndex[i], bx = px + 10 + (i % 3) * (bw + 2), by = top + (i / 3) * 16;
			button(g, bx, by, bw, 14, realmNames[i], realmOk[i], () -> choose("r", realm));
			if (!realmOk[i] && over(bx, by, bw, 14)) tip = Component.literal(realmWhy[i]);
			else if (font.width(realmNames[i]) > bw - 2 && over(bx, by, bw, 14)) tip = Component.literal(realmNames[i]);
		}
	}
}
