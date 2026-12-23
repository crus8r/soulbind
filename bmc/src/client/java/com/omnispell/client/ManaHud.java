package com.omnispell.client;

import com.omnispell.item.WandItem;
import com.omnispell.player.ManaPool;
import com.omnispell.spell.Spell;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * What shows while a wand is held, in the game's own pieces: five slots cut from the hotbar above the hearts, one per
 * spell, each with its kind and its key; the spell's name when its key is pressed; the usual pale cover on a slot
 * whose spell is cooling down; and (optionally) the five mana reserves as small boss bars.
 */
public final class ManaHud {
	/** A slot of the hotbar, and how far apart they are. */
	public static final int SLOT = 20, BAR_W = WandItem.SLOTS * SLOT + 2, BAR_H = 22;
	private static final ResourceLocation HOTBAR = ResourceLocation.withDefaultNamespace("hud/hotbar");
	private static final ResourceLocation CHOSEN = ResourceLocation.withDefaultNamespace("hud/hotbar_selection");

	private ManaHud() {
	}

	public static void extract(GuiGraphics g, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (client.player == null || client.options.hideGui) return;
		flash(g);
		if (ClientSettings.get().showCoords && !client.getDebugOverlay().showDebugScreen()) {
			String at = client.player.getBlockX() + "  " + client.player.getBlockY() + "  " + client.player.getBlockZ();
			g.omni$text(client.font, at, 4, 4, 0xC0E8ECF8, true);
		}
		locator(g, client);
		ItemStack wand = WandItem.heldWand(client.player);
		if (com.omnispell.costume.OwlForm.is(client.player)) { // her wings draw on Phase
			phase(g, client.font, g.guiHeight());
			return;
		}
		if (wand.isEmpty()) {
			if (LeapMotion.recent()) phase(g, client.font, g.guiHeight());
			return;
		}
		Font font = client.font;
		int w = g.guiWidth();
		int h = g.guiHeight();

		spellBar(g, client, font, wand, w, h);
		mana(g, font, h, ClientSettings.get().showMana);
	}

	/**
	 * The Reliquary's mark on the experience bar: a small diamond, where the locator bar would put a
	 * player's dot. Pinned to the edge, and dimmed, when it lies behind you; a small arrow shows when it
	 * is well above or below.
	 */
	private static void locator(GuiGraphics g, Minecraft client) {
		if (!ClientState.cacheActive) return;
		double dx = ClientState.cacheX - client.player.getX();
		double dz = ClientState.cacheZ - client.player.getZ();
		double dy = ClientState.cacheY - client.player.getY();
		float toward = (float) Math.toDegrees(Math.atan2(-dx, dz));
		float rel = net.minecraft.util.Mth.wrapDegrees(toward - client.player.getYRot());
		boolean ahead = Math.abs(rel) <= 90;
		int cx = g.guiWidth() / 2;
		int x = cx + Math.round(Math.max(-90f, Math.min(90f, rel)) / 90f * 87f);
		int y = g.guiHeight() - 27;
		int fill = ahead ? 0xFFE8B84A : 0xFF8C7038;
		for (int r = -4; r <= 4; r++) {
			int half = 4 - Math.abs(r);
			g.fill(x - half, y + r, x + half + 1, y + r + 1, 0xFF2A1A08); // a dark rim
		}
		for (int r = -3; r <= 3; r++) {
			int half = 3 - Math.abs(r);
			g.fill(x - half, y + r, x + half + 1, y + r + 1, fill);
		}
		g.fill(x, y - 2, x + 1, y - 1, 0xFFFFF4C8); // a glint
		if (Math.abs(dy) > 4 && ahead) {
			int ay = dy > 0 ? y - 8 : y + 6;
			int dir = dy > 0 ? 1 : -1;
			for (int i = 0; i < 3; i++) g.fill(x - i, ay + (dir > 0 ? i : 2 - i), x + i + 1, ay + (dir > 0 ? i : 2 - i) + 1, fill);
		}
	}

	/** When the held wand changes, its name shows above the spell bar for a moment, as the usual item name would. */
	private static String lastWandName = "";
	private static int lastSlot = -1;
	private static long wandNameAt = -1000;

	private static void wandName(GuiGraphics g, Minecraft client, Font font, ItemStack wand, int x0, int y0) {
		String name = wand.getHoverName().getString();
		int slot = client.player.getInventory().selected;
		if (!name.equals(lastWandName) || slot != lastSlot) {
			lastWandName = name;
			lastSlot = slot;
			wandNameAt = ClientState.clientTick;
		}
		long age = ClientState.clientTick - wandNameAt;
		if (age < 0 || age > 60) return;
		int alpha = age < 40 ? 255 : Math.max(16, 255 - (int) ((age - 40) * 12));
		int tw = font.width(name);
		int tx = Math.max(x0, x0 + (BAR_W - tw) / 2);
		g.drawStringWithBackdrop(font, wand.getHoverName(), tx, y0 - 22, tw, (alpha << 24) | 0xFFFFFF);
	}

	/** Left edge and top of the spell bar: directly above the hearts (and the armor row, when there is one). */
	public static int barX(int w) {
		return w / 2 - 91;
	}

	public static int barY(Minecraft client, int h) {
		int y = h - 39 - BAR_H - 2;
		if (client.player.getArmorValue() > 0) y -= 10;
		if (client.player.getAbsorptionAmount() > 0 || client.player.getMaxHealth() > 20) y -= 10;
		if (client.player.getAbilities().instabuild) y = h - 22 - BAR_H - 4;
		return y;
	}

	private static void spellBar(GuiGraphics g, Minecraft client, Font font, ItemStack wand, int w, int h) {
		int x0 = barX(w);
		int y0 = barY(client, h);
		if (WandItem.isWand(client.player.getMainHandItem())) wandName(g, client, font, wand, x0, y0);
		int selected = WandItem.selected(wand);
		com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		g.blitSprite(HOTBAR, 182, 22, 0, 0, x0, y0, BAR_W - 1, BAR_H);
		g.blitSprite(HOTBAR, 182, 22, 181, 0, x0 + BAR_W - 1, y0, 1, BAR_H);
		for (int i = 0; i < WandItem.SLOTS; i++) {
			int x = x0 + 3 + i * SLOT, y = y0 + 3;
			Spell spell = WandItem.spell(wand, i);
			if (spell != null) {
				Icons.shadowed(g, Icons.of(spell), x, y, SpellLook.color(spell));
				ManaPool pool = com.omnispell.spell.Casting.poolOf(spell); // which reserve this spell draws on
				if (pool != null) {
					g.fill(x + 12, y, x + 16, y + 4, 0xFF000000 | (pool.color & 0xFCFCFC) >> 2);
					g.fill(x + 12, y, x + 15, y + 3, 0xFF000000 | pool.color);
				}
				float cd = ClientState.cooldownFraction(i);
				if (cd > 0) g.fill(x, y + 16 - net.minecraft.util.Mth.ceil(16 * cd), x + 16, y + 16, 0x80FFFFFF);
			}
			String key = keyLabel(i);
			g.omni$text(font, key, x + 17 - font.width(key), y + 9, spell == null ? 0xFF808080 : 0xFFFFFFFF, true); // where a stack's count would be
			if (i == selected && spell != null) g.blitSprite(CHOSEN, x - 4, y - 4, 24, 23);
		}

		// The name appears only after a key press, and fades.
		long age = ClientState.clientTick - ClientState.shownAtTick;
		int slot = ClientState.shownSlot;
		if (!ClientState.hideName && slot >= 0 && slot < WandItem.SLOTS && age >= 0 && age < 50) {
			Spell spell = WandItem.spell(wand, slot);
			int alpha = age < 35 ? 255 : Math.max(16, 255 - (int) ((age - 35) * 16));
			String text = spell == null ? "Empty" : spell.label();
			int color = spell == null ? 0x8090B0 : (SpellLook.tierColor(spell.tier) & 0xFFFFFF);
			int tw = font.width(text);
			int tx = Math.max(x0, x0 + (BAR_W - tw) / 2);
			g.drawStringWithBackdrop(font, net.minecraft.network.chat.Component.literal(text), tx, y0 - 11, tw, (alpha << 24) | color);
		}
	}

	/** A short label for a spell key: "Z", "F4", "M4" for a mouse button, "·" when unbound. */
	public static String keyLabel(int slot) {
		if (OmnispellClient.CAST[slot].isUnbound()) return "·";
		String name = OmnispellClient.CAST[slot].getTranslatedKeyMessage().getString();
		if (name.length() <= 2) return name.toUpperCase();
		String compact = name.replace("Button ", "M").replace("Keypad ", "K").replace("Left ", "L").replace("Right ", "R");
		return compact.length() <= 3 ? compact : compact.substring(0, 2);
	}

	/** How far the game's action-bar messages must rise to clear the spell bar and the names over it. */
	public static int overlayRise(Minecraft client, int h) {
		if (client.player == null || WandItem.heldWand(client.player).isEmpty()) return 0;
		return Math.max(0, h - 72 - (barY(client, h) - 34));
	}

	/** A short boss bar in any colour: the white one tinted, its two ends and as much of the middle as fits. */
	private static void bar(GuiGraphics g, int tint, int x, int y, int w, float fraction) {
		com.mojang.blaze3d.systems.RenderSystem.enableBlend();
		g.setColor((tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f, 1f);
		ResourceLocation back = ResourceLocation.withDefaultNamespace("boss_bar/white_background");
		ResourceLocation front = ResourceLocation.withDefaultNamespace("boss_bar/white_progress");
		g.blitSprite(back, 182, 5, 0, 0, x, y, w - 2, 5);
		g.blitSprite(back, 182, 5, 180, 0, x + w - 2, y, 2, 5);
		int full = Math.round(w * fraction);
		if (full > 0) g.blitSprite(front, 182, 5, 0, 0, x, y, Math.min(full, w - 2), 5);
		if (full > w - 2) g.blitSprite(front, 182, 5, 180, 0, x + w - 2, y, full - (w - 2), 5);
		g.setColor(1f, 1f, 1f, 1f);
	}

	/** The Phase reserve alone, where it stands among the others. */
	private static void phase(GuiGraphics g, Font font, int h) {
		int i = ManaPool.PHASE.ordinal(), x = 5, w = 50;
		int by = h / 2 - ManaPool.values().length * 10 / 2 + i * 10;
		float fraction = (float) Math.max(0, Math.min(1, ClientState.mana[i] / ClientState.manaMax[i]));
		bar(g, ManaPool.PHASE.color, x, by + 2, w, fraction);
		g.omni$text(font, ManaPool.PHASE.label, x + w + 4, by, fraction < 0.2f ? 0xFFFF5555 : 0xFFAAAAAA, true);
	}

	/** The mana reserves. With them switched off, one still shows for a moment whenever it is drawn on. */
	private static void mana(GuiGraphics g, Font font, int h, boolean all) {
		int x = 5, w = 50;
		ManaPool[] pools = ManaPool.values();
		int y = h / 2 - pools.length * 10 / 2;
		if (all) g.omni$text(font, "✦ " + ClientState.essence + " / " + ClientState.essenceCap, x, y - 12, 0xFFFFFFFF, true);
		for (int i = 0; i < pools.length; i++) {
			long sinceSpent = ClientState.clientTick - ClientState.manaSpentAt[i];
			boolean flashing = ClientState.manaSpentAt[i] > 0 && sinceSpent >= 0 && sinceSpent < 12 && sinceSpent / 3 % 2 == 0;
			boolean recent = ClientState.manaSpentAt[i] > 0 && sinceSpent >= 0 && sinceSpent < 50;
			if (!all && !recent) continue;
			int by = y + i * 10;
			float fraction = (float) Math.max(0, Math.min(1, ClientState.mana[i] / ClientState.manaMax[i]));
			bar(g, pools[i].color, x, by + 2, w, fraction);
			g.omni$text(font, pools[i].label, x + w + 4, by, flashing ? 0xFFFFFFFF : fraction < 0.2f ? 0xFFFF5555 : 0xFFAAAAAA, true);
		}
		// Corruption: shown whenever a forbidden spell is on the wand in hand, or any corruption is left.
		boolean forbiddenOnWand = false;
		var self = net.minecraft.client.Minecraft.getInstance().player;
		if (self != null) {
			var wand = WandItem.heldWand(self);
			for (int i = 0; i < WandItem.SLOTS && !wand.isEmpty(); i++) {
				Spell spell = WandItem.spell(wand, i);
				if (spell != null && spell.forbidden()) forbiddenOnWand = true;
			}
		}
		if (forbiddenOnWand || ClientState.corruption >= 1) {
			int by = y + pools.length * 10 + 3;
			float fraction = (float) Math.max(0, Math.min(1, ClientState.corruption / 100.0));
			boolean pulse = fraction >= 0.995f && ClientState.clientTick / 5 % 2 == 0;
			bar(g, pulse ? 0xE8A8FF : 0x9A3FE0, x, by + 2, w, fraction);
			g.omni$text(font, "Corruption", x + w + 4, by, fraction >= 0.6f ? 0xFFFF55FF : 0xFFAA66CC, true);
		}
	}

	/** A brief tint of the whole screen for spells whose visuals call for a flash, pulse or darkening. */
	private static void flash(GuiGraphics g) {
		long age = ClientState.clientTick - ClientState.flashAtTick;
		if (age < 0 || age > 8 || ClientState.flashKind.equals("none")) return;
		float strength = (1f - age / 8f) * (0.08f + 0.04f * ClientState.flashIntensity);
		int color = ClientState.flashKind.equals("darken") ? 0x000000 : ClientState.flashColor;
		if (ClientState.flashKind.equals("darken")) strength *= 2f;
		int alpha = Math.min(160, Math.round(255 * strength));
		g.fill(0, 0, g.guiWidth(), g.guiHeight(), (alpha << 24) | (color & 0xFFFFFF));
	}
}
