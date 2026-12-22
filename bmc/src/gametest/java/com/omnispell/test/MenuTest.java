package com.omnispell.test;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.TitleScreen;

import java.util.ArrayList;
import java.util.List;

/** The title screen and the pause menu as the pack lays them out: no button lies over another, at each interface size. */
public class MenuTest implements FabricClientGameTest {
	private final List<String> faults = new ArrayList<>();

	@Override
	public void runTest(ClientGameTestContext context) {
		int was = context.computeOnClient(c -> c.options.guiScale().get());
		context.runOnClient(c -> c.setScreen(new TitleScreen()));
		context.waitTicks(60); // a mod may look for updates before it adds its button
		sizes(context, "title");
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			context.waitTicks(20);
			context.runOnClient(c -> c.setScreen(new PauseScreen(true)));
			sizes(context, "pause");
			context.runOnClient(c -> {
				c.options.guiScale().set(was);
				c.resizeDisplay();
				c.setScreen(null);
			});
		}
		if (!faults.isEmpty()) throw new AssertionError("FAILED: " + String.join(" | ", faults));
	}

	private void sizes(ClientGameTestContext context, String name) {
		for (int scale : new int[]{3, 4, 2}) {
			context.runOnClient(c -> {
				c.options.guiScale().set(scale);
				c.resizeDisplay();
			});
			context.waitTicks(20);
			context.takeScreenshot("menu-" + name + "-" + scale);
			String wrong = context.computeOnClient(c -> overlaps(c, name + " at size " + scale));
			System.out.println("[omnispell-test] " + (wrong.isEmpty() ? "ok: no button lies over another, " : "FAILED: ") + name + " at size " + scale + " " + wrong);
			if (!wrong.isEmpty()) faults.add(name + " at size " + scale + ": " + wrong);
		}
	}

	private static String overlaps(Minecraft c, String where) {
		List<AbstractWidget> shown = new ArrayList<>();
		for (GuiEventListener child : c.screen.children()) {
			if (!(child instanceof AbstractWidget w)) continue;
			System.out.println("[menu] " + where + ": " + w.getClass().getName() + " \"" + w.getMessage().getString() + "\" " + w.getX() + "," + w.getY() + " " + w.getWidth() + "x" + w.getHeight() + (w.visible ? "" : " hidden"));
			// only what can be pressed; the Aether's two menu switches share a corner and are not drawn while its menus are off
			if (w instanceof AbstractButton && w.visible && w.getWidth() > 0 && w.getHeight() > 0 && !w.getClass().getName().contains("cumulus")) shown.add(w);
		}
		StringBuilder wrong = new StringBuilder();
		if (shown.size() < 5) wrong.append("only ").append(shown.size()).append(" buttons; ");
		for (int i = 0; i < shown.size(); i++) for (int j = i + 1; j < shown.size(); j++) {
			AbstractWidget a = shown.get(i), b = shown.get(j);
			boolean over = a.getX() < b.getX() + b.getWidth() && b.getX() < a.getX() + a.getWidth() && a.getY() < b.getY() + b.getHeight() && b.getY() < a.getY() + a.getHeight();
			if (over) wrong.append('"').append(a.getMessage().getString()).append("\" and \"").append(b.getMessage().getString()).append("\" overlap; ");
		}
		return wrong.toString();
	}
}
