package com.omnispell.client;

import com.omnispell.data.Word;
import com.omnispell.data.WordBank;
import com.omnispell.item.WandItem;
import com.omnispell.net.OmniNet;
import com.omnispell.spell.Spell;
import com.omnispell.spell.SpellCrafting;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Book of Words. Five tabs: Dictionary (the words you know), Craft (build a
 * spell), Spellbook (your spells and the wand's five slots), Guide and Bosses.
 */
public class BookScreen extends Screen {
	private static final String[] TABS = {"Dictionary", "Craft", "Spellbook", "Guide", "Lore", "Bosses"};
	private static final String[] ADDABLE = {"intention", "charge", "source", "attribute"};

	// Colours (ARGB)
	private static final int PANEL = 0xF0141824, PANEL_EDGE = 0xFF3A4670, INSET = 0xFF0E111A, LINE = 0xFF2A3350;
	private static final int TEXT = 0xFFD8E0F0, DIM = 0xFF7A86A6, ACCENT = 0xFF7FB4FF, GOLD = 0xFFFAD66E, BAD = 0xFFFF7070, GOOD = 0xFF7FE0A0;

	// Remembered between openings of the book.
	private static int tab = 1;
	private static String craftType = "attack";
	private static boolean craftOthers = false; // a defense cast on others
	private static List<String> slotTypes = new ArrayList<>();
	private static List<String> slotWords = new ArrayList<>();
	private static int activeSlot = 0;
	private static String dictFilter = "base";
	private static String selectedSpell;
	/** Which folder the spellbook list shows: null is the main list. */
	private static String viewFolder;
	/** What the text box is naming: "spell", "folder" (renaming the viewed folder) or "new" (a new folder). */
	private String naming = "spell";
	/** True while the Move list is open; the list itself is drawn last so it sits on top. */
	private boolean moving;
	private Runnable moveMenu;
	private boolean renaming;
	private static String guideSection = "Getting started";

	// The ritual being put together on the Craft tab: its kind and its two to four parts.
	private static final String[] RITUAL_KINDS = {"attack", "defense", "conjuration", "exploration"};
	private static final String[] PART_SLOTS = {"base", "command", "intention", "attribute", "charge"};
	private static String ritualKind = "attack";

	/** One part of a ritual: words chosen slot by slot, or a spell from the book. */
	private static final class RPart {
		final Map<String, List<String>> words = new java.util.LinkedHashMap<>();
		String book;          // a spell's id, when the part is a spell from the book
		boolean bookMode;     // choosing from the book rather than words
		String folder;        // the folder being looked through (null: the main list)
		boolean allFolders;   // showing every folder to choose from

		boolean empty() {
			return book == null && ids().isEmpty();
		}

		List<String> ids() {
			List<String> out = new ArrayList<>();
			for (String t : PART_SLOTS) out.addAll(words.getOrDefault(t, List.of()));
			return out;
		}

		void clear() {
			words.clear();
			book = null;
			bookMode = false;
		}
	}

	private static final List<RPart> rparts = new ArrayList<>(List.of(new RPart(), new RPart()));
	private static int rActive = 0;
	private static String rSub = "base";
	private static String loreSection = "Enchantments";

	private record Region(int x, int y, int w, int h, Runnable action, Runnable alt) {
		boolean has(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private final List<Region> regions = new ArrayList<>();
	private EditBox search;
	private int px, py, pw, ph;
	private int listScroll, detailScroll;
	private boolean addMenu;
	/** The spell slot whose key is being chosen, or -1. */
	private int capturing = -1;
	private int mouseX, mouseY;
	private List<Component> tooltip;

	public BookScreen() {
		super(Component.literal("Book of Words"));
		if (slotTypes.isEmpty()) resetSlots();
	}

	/** Opens the book on a given tab (0 Dictionary, 1 Craft, 2 Spellbook, 3 Guide, 4 Lore, 5 Bosses). */
	public static BookScreen onTab(int index) {
		tab = Math.max(0, Math.min(TABS.length - 1, index));
		return new BookScreen();
	}

	public static int currentTab() {
		return tab;
	}

	public static void showGuide(String section) {
		guideSection = section;
	}

	/** Fills the Craft tab with a formula. Used by the automated tests and handy for "craft again". */
	public static void preset(String spellType, List<String> wordIds) {
		craftType = spellType;
		resetSlots();
		for (String id : wordIds) {
			Word word = WordBank.word(id);
			if (word == null) continue;
			int slot = -1;
			for (int s = 0; s < slotTypes.size(); s++) {
				if (slotTypes.get(s).equals(word.type) && slotWords.get(s) == null) slot = s;
			}
			if (slot < 0) {
				slotTypes.add(word.type);
				slotWords.add(null);
				slot = slotTypes.size() - 1;
			}
			slotWords.set(slot, id);
		}
	}

	private static Font font() {
		return Minecraft.getInstance().font;
	}

	@Override
	protected void init() {
		pw = Math.min(400, width - 20);
		ph = Math.min(236, height - 20);
		px = (width - pw) / 2;
		py = (height - ph) / 2;
		search = new EditBox(font(), px + pw - 128, py + 30, 120, 14, Component.literal("Search"));
		search.setHint(Component.literal("Search words..."));
		search.setMaxLength(32);
		search.setResponder(text -> listScroll = 0);
		addRenderableWidget(search);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	// ------------------------------------------------------------------ drawing helpers

	private void hit(int x, int y, int w, int h, Runnable action) {
		regions.add(new Region(x, y, w, h, action, null));
	}

	private void hit(int x, int y, int w, int h, Runnable action, Runnable alt) {
		regions.add(new Region(x, y, w, h, action, alt));
	}

	private boolean over(int x, int y, int w, int h) {
		return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
	}

	private void button(GuiGraphics g, int x, int y, int w, int h, String label, boolean enabled, boolean lit, Runnable action) {
		boolean hover = enabled && over(x, y, w, h);
		g.fill(x, y, x + w, y + h, lit ? 0xFF2A3E78 : hover ? 0xFF222C4A : INSET);
		g.omni$outline(x, y, w, h, lit ? ACCENT : hover ? 0xFF5A6AA0 : LINE);
		g.omni$centeredText(font(), fit(label, w - 4), x + w / 2, y + (h - 8) / 2, enabled ? (lit ? 0xFFFFFFFF : TEXT) : 0xFF4A5268);
		if (enabled && action != null) hit(x, y, w, h, action);
	}

	private static String fit(String text, int width) {
		Font f = font();
		if (f.width(text) <= width) return text;
		return f.plainSubstrByWidth(text, Math.max(4, width - f.width("…"))) + "…";
	}

	private int wrapped(GuiGraphics g, String text, int x, int y, int width, int color) {
		for (FormattedCharSequence line : font().split(Component.literal(text), width)) {
			g.omni$text(font(), line, x, y, color, false);
			y += 10;
		}
		return y;
	}

	private static String label(String wordType) {
		return Character.toUpperCase(wordType.charAt(0)) + wordType.substring(1);
	}

	private static int typeColor(String wordType) {
		return switch (wordType) {
			case "base" -> 0xFF6FA8FF;
			case "command" -> 0xFF9A8CFF;
			case "intention" -> 0xFF6FCF8F;
			case "charge" -> 0xFFFF8A60;
			case "source" -> 0xFFFAD66E;
			default -> 0xFF60D0D0;
		};
	}

	private static void send(String action, String arg) {
		ClientPlayNetworking.send(new OmniNet.BookAction(action, arg));
	}

	// ------------------------------------------------------------------ frame

	@Override
	public void render(GuiGraphics g, int mx, int my, float partial) {
		mouseX = mx;
		mouseY = my;
		regions.clear();
		tooltip = null;

		g.fill(px, py, px + pw, py + ph, PANEL);
		g.omni$outline(px, py, pw, ph, PANEL_EDGE);
		g.omni$outline(px - 1, py - 1, pw + 2, ph + 2, 0xFF0A0C14);

		// Tabs
		int tw = 55;
		for (int i = 0; i < TABS.length; i++) {
			int index = i;
			button(g, px + 6 + i * (tw + 3), py + 6, tw, 16, TABS[i], true, tab == i, () -> {
				tab = index;
				renaming = false;
				listScroll = 0;
				detailScroll = 0;
				addMenu = false;
				search.setValue("");
			});
		}
		g.omni$text(font(), "✦ " + ClientState.essence, px + pw - 44, py + 10, 0xFF7FD4FF, false);
		g.omni$horizontalLine(px + 4, px + pw - 5, py + 25, LINE);

		search.visible = tab == 0 || (tab == 2 && renaming) || (tab == 1 && ClientState.pending == null);
		search.setHint(Component.literal(tab != 2 ? "Search words..." : naming.equals("spell") ? "Nickname..." : "Folder name..."));

		switch (tab) {
			case 0 -> dictionary(g);
			case 1 -> craft(g);
			case 2 -> spellbook(g);
			case 3 -> guide(g, Guide.withLedger(Guide.sections()), false);
			case 4 -> guide(g, Guide.lore(), true);
			default -> bosses(g);
		}

		// Message line
		if (!ClientState.message.isEmpty() && ClientState.clientTick - ClientState.messageAtTick < 160) {
			g.omni$text(font(), fit(ClientState.message, pw - 16), px + 8, py + ph - 12, ClientState.messageOk ? GOOD : BAD, false);
		}

		super.render(g, mx, my, partial);
		if (tooltip != null) g.omni$setComponentTooltipForNextFrame(font(), tooltip, mx, my);
	}

	// ------------------------------------------------------------------ dictionary

	private void dictionary(GuiGraphics g) {
		search.setY(py + 30);
		int x = px + 8, y = py + 30;
		int bw = 37;
		List<String> filters = WordBank.WORD_TYPES;
		for (int i = 0; i < filters.size(); i++) {
			String type = filters.get(i);
			button(g, x + i * (bw + 2), y, bw, 14, label(type).substring(0, Math.min(6, type.length())), true, dictFilter.equals(type), () -> {
				dictFilter = type;
				listScroll = 0;
			});
		}

		List<Word> all = WordBank.wordsOfType(dictFilter);
		String query = search.getValue().trim().toLowerCase();
		List<Word> known = new ArrayList<>();
		for (Word word : WordBank.allOfType(dictFilter)) {
			if (!ClientState.words.contains(word.id)) continue;
			if (!query.isEmpty() && !word.english.toLowerCase().contains(query) && !word.spelling.toLowerCase().contains(query)) continue;
			known.add(word);
		}
		known.sort((a, b) -> a.spelling.compareToIgnoreCase(b.spelling));
		int knownOfType = 0;
		for (Word word : all) if (ClientState.words.contains(word.id)) knownOfType++; // moderator-only words are not counted

		int top = py + 50, bottom = py + ph - 28;
		int cols = 3, cw = (pw - 16) / cols, rh = 12;
		int rows = (bottom - top) / rh;
		int maxScroll = Math.max(0, (known.size() + cols - 1) / cols - rows);
		listScroll = Math.max(0, Math.min(listScroll, maxScroll));
		g.fill(px + 6, top - 2, px + pw - 6, bottom, INSET);
		for (int i = listScroll * cols; i < known.size() && i < (listScroll + rows) * cols; i++) {
			Word word = known.get(i);
			int cx = px + 10 + (i % cols) * cw;
			int cy = top + (i / cols - listScroll) * rh;
			g.omni$text(font(), word.spelling, cx, cy, typeColor(word.type), false);
			g.omni$text(font(), fit(word.shortName(), cw - font().width(word.spelling) - 10), cx + font().width(word.spelling) + 5, cy, DIM, false);
			if (over(cx, cy, cw - 4, rh)) tooltip = wordTooltip(word);
		}
		if (known.isEmpty()) g.omni$centeredText(font(), query.isEmpty() ? "You know no " + dictFilter + " words yet." : "No match.", px + pw / 2, top + 30, DIM);

		int total = 0;
		for (Word word : WordBank.words()) if (!word.excluded) total++;
		g.omni$text(font(), label(dictFilter) + " words: " + knownOfType + " of " + all.size() + " known   ·   All words: " + ClientState.words.size() + " of " + total,
				px + 8, py + ph - 24, DIM, false);
	}

	private static List<Component> wordTooltip(Word word) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(word.spelling + " — " + word.english));
		String info = label(word.type) + (word.category != null ? " · " + word.category : "") + (word.tier != null ? " · power " + word.tier : "");
		lines.add(Component.literal(info).withStyle(net.minecraft.ChatFormatting.GRAY));
		if (word.description != null && !word.description.isBlank()) lines.add(Component.literal(word.description).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
		return lines;
	}

	// ------------------------------------------------------------------ craft

	private static void resetSlots() {
		slotTypes = new ArrayList<>();
		slotWords = new ArrayList<>();
		WordBank.SpellType type = WordBank.spellType(craftType);
		if (type != null) {
			for (WordBank.Slot slot : type.wordSlots) {
				if (!slotTypes.contains(slot.type)) {
					slotTypes.add(slot.type);
					slotWords.add(null);
				}
			}
		}
		// The charge slot (Maxima, Minima and the rest) is always on show; it may be left empty.
		for (String extra : new String[]{"charge", "attribute"}) {
			if (!slotTypes.contains(extra)) {
				slotTypes.add(extra);
				slotWords.add(null);
			}
		}
		activeSlot = 0;
	}

	private static int filled() {
		int n = 0;
		for (String w : slotWords) if (w != null) n++;
		return n;
	}

	private static boolean required(String wordType) {
		WordBank.SpellType type = WordBank.spellType(craftType);
		if (type == null) return false;
		for (WordBank.Slot slot : type.wordSlots) if (slot.type.equals(wordType) && slot.required) return true;
		return false;
	}

	private static boolean canAdd(String wordType) {
		if (craftType.equals("exploration") && !wordType.equals("charge") && !wordType.equals("attribute")) return false;
		int have = 0;
		for (String t : slotTypes) if (t.equals(wordType)) have++;
		if (wordType.equals("charge")) return have < 1; // charges do not count against the wand's word limit
		return have < (wordType.equals("attribute") ? 2 : 1); // empty slots cost nothing: the wand's limit is on the words actually used
	}

	private void craft(GuiGraphics g) {
		if (ClientState.pending != null) {
			pending(g);
			return;
		}
		// Spell type chips
		search.setY(py + 48);
		int x = px + 8, y = py + 30;
		int i = 0;
		int chipW = (pw - 16 - 7 * 2) / 8;
		for (WordBank.SpellType type : WordBank.spellTypes()) {
			boolean unlocked = ClientState.spellTypes.contains(type.id);
			String name = switch (type.id) {
				case "enchantment" -> "Enchant";
				case "conjuration" -> "Conjure";
				case "exploration" -> "Explore";
				default -> type.name.replace(" Spells", "");
			};
			int bx = x + i * (chipW + 2);
			button(g, bx, y, chipW, 14, name, unlocked, craftType.equals(type.id), () -> {
				craftType = type.id;
				resetSlots();
				listScroll = 0;
				addMenu = false;
			});
			if (over(bx, y, chipW, 14)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(type.name));
				tooltip.add(Component.literal(type.description).withStyle(net.minecraft.ChatFormatting.GRAY));
				if (!unlocked) tooltip.add(Component.literal("Locked. Find the treatise.").withStyle(net.minecraft.ChatFormatting.RED));
			}
			i++;
		}
		boolean ritualsOpen = false;
		for (String k : RITUAL_KINDS) ritualsOpen |= ClientState.spellTypes.contains(k);
		int rx = x + i * (chipW + 2);
		button(g, rx, y, chipW, 14, "Ritual", ritualsOpen, craftType.equals("ritual"), () -> {
			craftType = "ritual";
			listScroll = 0;
			addMenu = false;
		});
		if (over(rx, y, chipW, 14)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("Rituals"));
			tooltip.add(Component.literal("Two to four parts read as one great spell: the first is the working, each after it adds to it.").withStyle(net.minecraft.ChatFormatting.GRAY));
			tooltip.add(Component.literal("A part is words of its own, or a spell from your book. Channelled, not cast.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		if (craftType.equals("ritual")) {
			ritual(g);
			return;
		}

		// Formula slots, left column
		int sx = px + 8, sy = py + 50, sw = 150, sh = 17;
		for (int s = 0; s < slotTypes.size(); s++) {
			int index = s;
			String wordType = slotTypes.get(s);
			Word word = slotWords.get(s) == null ? null : WordBank.word(slotWords.get(s));
			int by = sy + s * (sh + 3);
			boolean active = s == activeSlot;
			g.fill(sx, by, sx + sw, by + sh, active ? 0xFF1C2744 : INSET);
			g.omni$outline(sx, by, sw, sh, active ? typeColor(wordType) : LINE);
			g.fill(sx, by, sx + 3, by + sh, typeColor(wordType));
			String tag = label(wordType) + (required(wordType) ? " *" : "");
			if (word == null) {
				g.omni$text(font(), tag, sx + 7, by + 5, DIM, false);
			} else {
				g.omni$text(font(), word.spelling, sx + 7, by + 5, 0xFFFFFFFF, false);
				g.omni$text(font(), fit(word.shortName(), sw - font().width(word.spelling) - 30), sx + 12 + font().width(word.spelling), by + 5, DIM, false);
			}
			hit(sx, by, sw - 14, sh, () -> {
				activeSlot = index;
				listScroll = 0;
			}, () -> slotWords.set(index, null));
			// x: clear the word, or remove an optional empty slot
			g.omni$text(font(), "×", sx + sw - 10, by + 5, over(sx + sw - 14, by, 14, sh) ? BAD : DIM, false);
			hit(sx + sw - 14, by, 14, sh, () -> {
				if (slotWords.get(index) != null) slotWords.set(index, null);
				else if (!required(slotTypes.get(index))) {
					slotTypes.remove(index);
					slotWords.remove(index);
					activeSlot = Math.max(0, Math.min(activeSlot, slotTypes.size() - 1));
				}
			});
		}
		// [+] add an optional part
		int addY = sy + slotTypes.size() * (sh + 3);
		boolean anyAddable = false;
		for (String t : ADDABLE) anyAddable |= canAdd(t);
		if (anyAddable) {
			button(g, sx, addY, 18, 14, "+", true, addMenu, () -> addMenu = !addMenu);
			if (addMenu) {
				int ax = sx + 22;
				for (String t : ADDABLE) {
					if (!canAdd(t)) continue;
					int w = font().width(label(t)) + 8;
					button(g, ax, addY, w, 14, label(t), true, false, () -> {
						slotTypes.add(t);
						slotWords.add(null);
						activeSlot = slotTypes.size() - 1;
						addMenu = false;
						listScroll = 0;
					});
					ax += w + 2;
				}
			} else {
				g.omni$text(font(), "add a part", sx + 24, addY + 3, DIM, false);
			}
		}

		// Incantation and craft button, bottom left
		List<String> chosen = new ArrayList<>();
		for (String w : slotWords) if (w != null) chosen.add(w);
		int by = py + ph - 62;
		g.fill(sx, by, sx + sw, by + 30, INSET);
		g.omni$outline(sx, by, sw, 30, LINE);
		boolean defense = craftType.equals("defense");
		if (defense) {
			// Cast on yourself (most defenses) or on others: a wall that drives foes back, a foe locked away, a charm, a friend healed.
			g.omni$text(font(), "INCANTATION", sx + 4, by + 3, DIM, false);
			String on = craftOthers ? "on others" : "on self";
			int ow = font().width(on) + 8;
			button(g, sx + sw - ow - 2, by + 2, ow, 11, on, true, craftOthers, () -> craftOthers = !craftOthers);
			if (over(sx + sw - ow - 2, by + 2, ow, 11)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("Cast on: " + (craftOthers ? "others" : "yourself")));
				tooltip.add(Component.literal("Most defenses are cast on yourself. Cast on others, the Oracle shapes it for them:").withStyle(net.minecraft.ChatFormatting.GRAY));
				tooltip.add(Component.literal("a wall that drives foes back, a foe locked in an igloo, a charm, a friend healed.").withStyle(net.minecraft.ChatFormatting.GRAY));
				tooltip.add(Component.literal("A spell for yourself cast on others goes to the friend you look at.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		} else {
			g.omni$centeredText(font(), "INCANTATION", sx + sw / 2, by + 3, DIM);
		}
		String name = chosen.isEmpty() ? "…" : Spell.incantation(chosen);
		g.omni$centeredText(font(), fit(name, sw - 6), sx + sw / 2, by + 16, ACCENT);
		int cost = SpellCrafting.essenceCost(Math.max(1, chosen.size()));
		boolean ready = true;
		for (int s = 0; s < slotTypes.size(); s++) if (slotWords.get(s) == null && required(slotTypes.get(s))) ready = false;
		ready &= !chosen.isEmpty();
		int counted = 0;
		for (String id : chosen) if (!id.startsWith("charge:")) counted++;
		g.omni$text(font(), counted + " / " + ClientState.maxWords + " words", sx, by + 36, counted > ClientState.maxWords ? BAD : DIM, false);
		button(g, sx + 62, by + 33, sw - 62, 16, "CRAFT  ✦ " + cost, ready, false, () -> {
			ClientPlayNetworking.send(new OmniNet.CraftSpell(craftType, String.join(",", chosen), defense && craftOthers ? "others" : ""));
			ClientState.say(true, "...");
		});

		// Word list for the active slot, right column
		int lx = px + 166, lw = pw - 174, top = py + 68, bottom = py + ph - 28;
		g.fill(lx, top - 2, lx + lw, bottom, INSET);
		if (slotTypes.isEmpty()) return;
		activeSlot = Math.max(0, Math.min(activeSlot, slotTypes.size() - 1));
		String wordType = slotTypes.get(activeSlot);
		g.omni$text(font(), label(wordType) + " words", lx, py + 51, typeColor(wordType), false);

		String query = search.getValue().trim().toLowerCase();
		List<Word> fits = new ArrayList<>();
		List<Word> odd = new ArrayList<>();
		for (Word word : WordBank.allOfType(wordType)) {
			if (!ClientState.words.contains(word.id) || slotWords.contains(word.id)) continue;
			if (!query.isEmpty() && !word.english.toLowerCase().contains(query) && !word.spelling.toLowerCase().contains(query)) continue;
			boolean suits = wordType.equals("intention") ? WordBank.intentionFits(craftType, word) : !wordType.equals("attribute") || WordBank.attributeFits(craftType, word);
			(suits ? fits : odd).add(word);
		}
		fits.sort((a, b) -> a.spelling.compareToIgnoreCase(b.spelling));
		odd.sort((a, b) -> a.spelling.compareToIgnoreCase(b.spelling));
		List<Word> list = new ArrayList<>(fits);
		list.addAll(odd);

		int cols = 2, cw = lw / cols, rh = 12;
		int rows = (bottom - top) / rh;
		int maxScroll = Math.max(0, (list.size() + cols - 1) / cols - rows);
		listScroll = Math.max(0, Math.min(listScroll, maxScroll));
		for (int n = listScroll * cols; n < list.size() && n < (listScroll + rows) * cols; n++) {
			Word word = list.get(n);
			boolean suits = n < fits.size();
			int cx = lx + 4 + (n % cols) * cw;
			int cy = top + (n / cols - listScroll) * rh;
			boolean hover = over(cx - 2, cy - 1, cw - 2, rh);
			if (hover) g.fill(cx - 2, cy - 1, cx + cw - 4, cy + rh - 1, 0xFF222C4A);
			g.omni$text(font(), word.spelling, cx, cy, suits ? (hover ? 0xFFFFFFFF : typeColor(wordType)) : 0xFF505870, false);
			g.omni$text(font(), fit(word.shortName(), cw - font().width(word.spelling) - 12), cx + font().width(word.spelling) + 5, cy, suits ? DIM : 0xFF3E4458, false);
			if (hover) {
				tooltip = wordTooltip(word);
				if (!suits) tooltip.add(Component.literal("Unusual for this kind of spell. The Oracle will adapt.").withStyle(net.minecraft.ChatFormatting.GOLD));
			}
			hit(cx - 2, cy - 1, cw - 2, rh, () -> {
				slotWords.set(activeSlot, word.id);
				for (int s = 0; s < slotTypes.size(); s++) {
					if (slotWords.get(s) == null) {
						activeSlot = s;
						break;
					}
				}
				listScroll = 0;
				search.setValue("");
			});
		}
		if (list.isEmpty()) g.omni$centeredText(font(), query.isEmpty() ? "No " + wordType + " words left to use." : "No match.", lx + lw / 2, top + 30, DIM);
	}

	private static boolean inBook(Spell spell) {
		return spell != null && !spell.isRitual();
	}

	private static Spell bookSpell(String id) {
		for (Spell spell : ClientState.spells) if (spell.id.equals(id)) return spell;
		return null;
	}

	private static String partText(RPart part) {
		if (part.book != null) {
			Spell spell = bookSpell(part.book);
			return "\u2726 " + (spell == null ? "(forgotten spell)" : spell.label());
		}
		List<String> ids = part.ids();
		return ids.isEmpty() ? "" : Spell.incantation(ids);
	}

	/** The ritual screen: its kind, its parts on the left, and on the right the words or book spells for the part in hand. */
	private void ritual(GuiGraphics g) {
		int sx = px + 8, sw = 150;
		// the kind of ritual
		int kw = (sw - 6) / 4;
		for (int k = 0; k < RITUAL_KINDS.length; k++) {
			String kind = RITUAL_KINDS[k];
			boolean known = ClientState.spellTypes.contains(kind);
			String name = switch (kind) {
				case "conjuration" -> "Conjure";
				case "exploration" -> "Explore";
				default -> Character.toUpperCase(kind.charAt(0)) + kind.substring(1);
			};
			int bx = sx + k * (kw + 2);
			button(g, bx, py + 48, kw, 12, name, known, ritualKind.equals(kind), () -> ritualKind = kind);
			if (over(bx, py + 48, kw, 12)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(switch (kind) {
					case "attack" -> "Attack rituals: storms, meteors, black holes, armies. They scar the land they strike.";
					case "defense" -> "Defense rituals: armor of light for you and your friends, sanctuaries, wards, guardians.";
					case "conjuration" -> "Conjuration rituals: armies, titans, keeps and towers that stand 5 to 20 minutes.";
					default -> "Exploration rituals: houses, towers, bridges, tunnels and groves that stay for good.";
				}));
				if (!known) tooltip.add(Component.literal("Locked. Find the treatise.").withStyle(net.minecraft.ChatFormatting.RED));
			}
		}
		// the parts
		int top = py + 64, rh = 17;
		rActive = Math.max(0, Math.min(rActive, rparts.size() - 1));
		for (int n = 0; n < rparts.size(); n++) {
			int index = n;
			RPart part = rparts.get(n);
			int by = top + n * (rh + 3);
			boolean active = n == rActive;
			g.fill(sx, by, sx + sw, by + rh, active ? 0xFF1C2744 : INSET);
			g.omni$outline(sx, by, sw, rh, active ? ACCENT : LINE);
			g.omni$text(font(), (n + 1) + "", sx + 4, by + 5, n == 0 ? GOLD : DIM, false);
			String text = partText(part);
			if (text.isEmpty()) g.omni$text(font(), n == 0 ? "the working" : "adds to it", sx + 14, by + 5, 0xFF505870, false);
			else g.omni$text(font(), fit(text, sw - 30), sx + 14, by + 5, part.book != null ? GOLD : 0xFFFFFFFF, false);
			hit(sx, by, sw - 14, rh, () -> {
				rActive = index;
				listScroll = 0;
				if (rparts.get(index).book == null && rparts.get(index).ids().isEmpty()) rSub = "base";
			});
			g.omni$text(font(), "×", sx + sw - 10, by + 5, over(sx + sw - 14, by, 14, rh) ? BAD : DIM, false);
			hit(sx + sw - 14, by, 14, rh, () -> {
				RPart p = rparts.get(index);
				if (!p.empty() || p.bookMode) p.clear();
				else if (rparts.size() > 2) {
					rparts.remove(index);
					rActive = Math.max(0, Math.min(rActive, rparts.size() - 1));
				}
			});
		}
		int addY = top + rparts.size() * (rh + 3);
		if (rparts.size() < 4) {
			button(g, sx, addY, 18, 14, "+", true, false, () -> {
				rparts.add(new RPart());
				rActive = rparts.size() - 1;
				rSub = "base";
				listScroll = 0;
			});
			g.omni$text(font(), "add a part (up to 4)", sx + 24, addY + 3, DIM, false);
		}
		// the name, the cost and the craft button
		int by = py + ph - 62;
		g.fill(sx, by, sx + sw, by + 30, INSET);
		g.omni$outline(sx, by, sw, 30, LINE);
		g.omni$centeredText(font(), "RITUAL", sx + sw / 2, by + 3, DIM);
		List<String> names = new ArrayList<>();
		boolean ready = rparts.size() >= 2 && ClientState.spellTypes.contains(ritualKind);
		for (RPart part : rparts) {
			if (part.empty()) ready = false;
			else names.add(partText(part).replace("\u2726 ", ""));
		}
		g.omni$centeredText(font(), fit(names.isEmpty() ? "…" : String.join(" · ", names), sw - 6), sx + sw / 2, by + 16, ACCENT);
		int cost = com.omnispell.spell.Ritual.essence(rparts.size());
		g.omni$text(font(), (rparts.size() * 3) + "s channel", sx, by + 36, DIM, false);
		button(g, sx + 62, by + 33, sw - 62, 16, "CRAFT  ✦ " + cost, ready, false, () -> {
			List<String> lines = new ArrayList<>();
			for (RPart part : rparts) lines.add(part.book != null ? "@" + part.book : String.join(",", part.ids()));
			ClientPlayNetworking.send(new OmniNet.CraftSpell("ritual:" + ritualKind, String.join("\n", lines), ""));
			ClientState.say(true, "...");
		});
		if (over(sx + 62, by + 33, sw - 62, 16)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("Craft a ritual of " + rparts.size() + " parts for " + cost + " essence"));
			tooltip.add(Component.literal("Channelled " + rparts.size() * 3 + " seconds, a part every three. It takes a great share of one reserve, and comes again in minutes.").withStyle(net.minecraft.ChatFormatting.GRAY));
			tooltip.add(Component.literal("Order matters: the first part is the working; each after it counts for less.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}

		// the right column: what the part in hand is made of
		RPart part = rparts.get(rActive);
		int lx = px + 166, lw = pw - 174, listTop = py + 82, bottom = py + ph - 28;
		g.fill(lx, listTop - 2, lx + lw, bottom, INSET);
		String query = search.getValue().trim().toLowerCase();
		if (part.bookMode) {
			g.omni$text(font(), "Part " + (rActive + 1) + " · a spell from your book", lx, py + 51, GOLD, false);
			// the folders: the main list, the first few, and + for the rest
			List<String> folders = new ArrayList<>();
			folders.add(null);
			for (var f : ClientState.folders) folders.add(f.name);
			int fx = lx, fy = py + 64;
			int shown = Math.min(folders.size(), 4);
			for (int f = 0; f < shown; f++) {
				String name = folders.get(f);
				String label = name == null ? "Main" : name;
				int w = Math.min(70, font().width(label) + 8);
				button(g, fx, fy, w, 12, fit(label, w - 4), true, java.util.Objects.equals(part.folder, name) && !part.allFolders, () -> {
					part.folder = name;
					part.allFolders = false;
					listScroll = 0;
				});
				fx += w + 2;
			}
			if (folders.size() > shown) button(g, fx, fy, 14, 12, "+", true, part.allFolders, () -> {
				part.allFolders = !part.allFolders;
				listScroll = 0;
			});
			button(g, lx + lw - 40, fy, 40, 12, "Words", true, false, () -> {
				part.bookMode = false;
				part.book = null;
				listScroll = 0;
			});
			int lh = 12, rows = (bottom - listTop) / lh;
			if (part.allFolders) {
				int at = 0;
				for (int f = listScroll; f < folders.size() && at < rows; f++, at++) {
					String name = folders.get(f);
					int cy = listTop + at * lh;
					boolean hover = over(lx + 2, cy - 1, lw - 4, lh);
					if (hover) g.fill(lx + 2, cy - 1, lx + lw - 2, cy + lh - 1, 0xFF222C4A);
					g.omni$text(font(), "▸ " + (name == null ? "Main" : name), lx + 4, cy, hover ? 0xFFFFFFFF : TEXT, false);
					hit(lx + 2, cy - 1, lw - 4, lh, () -> {
						part.folder = name;
						part.allFolders = false;
						listScroll = 0;
					});
				}
				return;
			}
			List<Spell> list = new ArrayList<>();
			for (Spell spell : ClientState.spells) {
				if (!inBook(spell) || !java.util.Objects.equals(spell.folder, part.folder)) continue;
				if (!query.isEmpty() && !spell.label().toLowerCase().contains(query) && !spell.name.toLowerCase().contains(query)) continue;
				list.add(spell);
			}
			int maxScroll = Math.max(0, list.size() - rows);
			listScroll = Math.max(0, Math.min(listScroll, maxScroll));
			for (int n = listScroll; n < list.size() && n < listScroll + rows; n++) {
				Spell spell = list.get(n);
				int cy = listTop + (n - listScroll) * lh;
				boolean hover = over(lx + 2, cy - 1, lw - 4, lh);
				boolean chosen = spell.id.equals(part.book);
				if (hover || chosen) g.fill(lx + 2, cy - 1, lx + lw - 2, cy + lh - 1, chosen ? 0xFF2A3A20 : 0xFF222C4A);
				String kind = WordBank.spellType(spell.type) == null ? spell.type : WordBank.spellType(spell.type).name.replace(" Spells", "");
				g.omni$text(font(), fit(spell.label(), lw - 70), lx + 4, cy, SpellLook.tierColor(spell.tier), false);
				g.omni$text(font(), kind, lx + lw - 4 - font().width(kind), cy, DIM, false);
				if (hover) {
					tooltip = new ArrayList<>();
					tooltip.add(Component.literal(spell.label()));
					if (spell.description != null) for (String line : wrapPlain(spell.description, 220)) tooltip.add(Component.literal(line).withStyle(net.minecraft.ChatFormatting.GRAY));
				}
				hit(lx + 2, cy - 1, lw - 4, lh, () -> {
					part.book = spell.id;
					part.words.clear();
					for (int k = 0; k < rparts.size(); k++) if (rparts.get(k).empty() && !rparts.get(k).bookMode) {
						rActive = k;
						rSub = "base";
						break;
					}
					listScroll = 0;
				});
			}
			if (list.isEmpty()) g.omni$centeredText(font(), "No spells here.", lx + lw / 2, listTop + 30, DIM);
			return;
		}
		// words: a tab for each slot, showing what is chosen
		g.omni$text(font(), "Part " + (rActive + 1) + (rActive == 0 ? " · the working" : " · adds to it"), lx, py + 51, rActive == 0 ? GOLD : DIM, false);
		int tw = lw / PART_SLOTS.length;
		for (int t = 0; t < PART_SLOTS.length; t++) {
			String type = PART_SLOTS[t];
			List<String> chosen = part.words.getOrDefault(type, List.of());
			String label = chosen.isEmpty() ? switch (type) {
				case "command" -> "Cmd";
				case "intention" -> "Intent";
				case "attribute" -> "Attr";
				default -> label(type);
			} : WordBank.word(chosen.get(0)) == null ? "?" : WordBank.word(chosen.get(0)).spelling + (chosen.size() > 1 ? "+" : "");
			int bx = lx + t * tw;
			boolean active = type.equals(rSub);
			g.fill(bx, py + 64, bx + tw - 2, py + 76, active ? 0xFF1C2744 : INSET);
			g.omni$outline(bx, py + 64, tw - 2, 12, active ? typeColor(type) : LINE);
			g.omni$centeredText(font(), fit(label, tw - 6), bx + tw / 2 - 1, py + 66, chosen.isEmpty() ? DIM : typeColor(type));
			hit(bx, py + 64, tw - 2, 12, () -> {
				rSub = type;
				listScroll = 0;
			}, () -> part.words.remove(type));
		}
		List<Word> fits = new ArrayList<>();
		for (Word word : WordBank.allOfType(rSub)) {
			if (!ClientState.words.contains(word.id) || part.ids().contains(word.id)) continue;
			if (!query.isEmpty() && !word.english.toLowerCase().contains(query) && !word.spelling.toLowerCase().contains(query)) continue;
			fits.add(word);
		}
		fits.sort((a, b) -> a.spelling.compareToIgnoreCase(b.spelling));
		int cols = 2, cw = lw / cols, lh = 12;
		int offset = rSub.equals("base") ? 1 : 0; // the base slot's first choice: a spell from the book instead
		int rows = (bottom - listTop) / lh;
		int maxScroll = Math.max(0, (fits.size() + offset + cols - 1) / cols - rows);
		listScroll = Math.max(0, Math.min(listScroll, maxScroll));
		for (int n = listScroll * cols; n < fits.size() + offset && n < (listScroll + rows) * cols; n++) {
			int cx = lx + 4 + (n % cols) * cw;
			int cy = listTop + (n / cols - listScroll) * lh;
			boolean hover = over(cx - 2, cy - 1, cw - 2, lh);
			if (hover) g.fill(cx - 2, cy - 1, cx + cw - 4, cy + lh - 1, 0xFF222C4A);
			if (offset == 1 && n == 0) {
				g.omni$text(font(), "✦ Spellbook…", cx, cy, hover ? 0xFFFFFFFF : GOLD, false);
				if (hover) {
					tooltip = new ArrayList<>();
					tooltip.add(Component.literal("Use a spell from your book as this part"));
				}
				hit(cx - 2, cy - 1, cw - 2, lh, () -> {
					part.words.clear();
					part.bookMode = true;
					part.allFolders = false;
					listScroll = 0;
				});
				continue;
			}
			Word word = fits.get(n - offset);
			g.omni$text(font(), word.spelling, cx, cy, hover ? 0xFFFFFFFF : typeColor(rSub), false);
			g.omni$text(font(), fit(word.shortName(), cw - font().width(word.spelling) - 12), cx + font().width(word.spelling) + 5, cy, DIM, false);
			if (hover) tooltip = wordTooltip(word);
			hit(cx - 2, cy - 1, cw - 2, lh, () -> {
				List<String> list = part.words.computeIfAbsent(rSub, k -> new ArrayList<>());
				int max = rSub.equals("attribute") ? 2 : 1;
				if (list.size() >= max) list.remove(list.size() - 1);
				list.add(word.id);
				listScroll = 0;
				search.setValue("");
			});
		}
		if (fits.isEmpty() && offset == 0) g.omni$centeredText(font(), query.isEmpty() ? "No " + rSub + " words left to use." : "No match.", lx + lw / 2, listTop + 30, DIM);
	}

	private static List<String> wrapPlain(String text, int width) {
		List<String> out = new ArrayList<>();
		for (FormattedCharSequence line : font().split(Component.literal(text), width)) {
			StringBuilder sb = new StringBuilder();
			line.accept((index, style, cp) -> {
				sb.appendCodePoint(cp);
				return true;
			});
			out.add(sb.toString());
			if (out.size() >= 6) break;
		}
		return out;
	}

	private void pending(GuiGraphics g) {
		Spell spell = ClientState.pending;
		int x = px + 16, y = py + 34, w = pw - 32;
		g.omni$centeredText(font(), "A NEW SPELL", px + pw / 2, y, DIM);
		y = spellDetails(g, spell, x, y + 14, w, py + ph - 50);
		int bw = 110, by = py + ph - 44;
		button(g, px + pw / 2 - bw - 6, by, bw, 18, "Save to Spellbook", true, true, () -> send("save", ""));
		button(g, px + pw / 2 + 6, by, bw, 18, "Discard", true, false, () -> send("discard", ""));
		g.omni$centeredText(font(), "Discarding returns half the essence.", px + pw / 2, by + 22, DIM);
	}

	/** Draws a spell's name, tier line, description and effect. Returns the y below the text. */
	private int spellDetails(GuiGraphics g, Spell spell, int x, int y, int w, int maxY) {
		g.omni$text(font(), fit(spell.nickname == null || spell.nickname.isBlank() ? spell.name : spell.nickname + "  (" + spell.name + ")", w), x, y, SpellLook.tierColor(spell.tier), false);
		y += 12;
		String typeName = spell.isRitual() ? "Ritual · " + com.omnispell.spell.Ritual.kindName(com.omnispell.spell.Ritual.kind(spell))
				: WordBank.spellType(spell.type) == null ? spell.type : WordBank.spellType(spell.type).name.replace(" Spells", "");
		String line = "Tier " + spell.tier + " · " + typeName + (spell.school == null || spell.school.isBlank() || spell.isExploration() ? "" : " · " + spell.school);
		g.omni$text(font(), line, x, y, DIM, false);
		y += 12;
		if (spell.forbidden()) {
			g.omni$text(font(), "Forbidden magic: each cast fills your corruption.", x, y, 0xFFC080FF, false);
			y += 11;
		}
		if (spell.offline) {
			g.omni$text(font(), "Unstable: crafted without the Oracle.", x, y, GOLD, false);
			y += 11;
		}
		if (spell.legacy()) {
			g.omni$text(font(), fit("Legacy spell: made by the old Oracle.", w), x, y, 0xFFE0403A, false);
			y += 10;
			g.omni$text(font(), fit("Forget it and it is gone for good;", w), x, y, DIM, false);
			y += 10;
			g.omni$text(font(), fit("its words can then be crafted anew.", w), x, y, DIM, false);
			y += 11;
		}
		if (spell.fizzle) {
			g.omni$text(font(), "These words refuse each other. It will only fizzle.", x, y, BAD, false);
			y += 11;
		}
		g.enableScissor(x - 2, y, x + w + 2, maxY);
		int ty = y + 2 - detailScroll * 10;
		ty = wrapped(g, spell.description, x, ty, w, TEXT);
		if (spell.effect != null && !spell.effect.isBlank()) ty = wrapped(g, spell.effect, x, ty + 4, w, 0xFFA8B8D8);
		StringBuilder words = new StringBuilder();
		if (spell.isRitual() && spell.parts != null) {
			for (int n = 0; n < spell.parts.size(); n++) {
				Spell.RitualPart part = spell.parts.get(n);
				StringBuilder inner = new StringBuilder();
				if (part.spell != null) inner.append("✦ ").append(part.label);
				else for (String id : part.words) {
					Word word = WordBank.word(id);
					if (word != null) inner.append(inner.isEmpty() ? "" : " + ").append(word.shortName());
				}
				words.append(words.isEmpty() ? "" : "   ").append(n + 1).append(". ").append(inner);
			}
		} else for (String id : spell.words) {
			Word word = WordBank.word(id);
			if (word != null) words.append(words.isEmpty() ? "" : " + ").append(word.shortName());
		}
		ty = wrapped(g, words.toString(), x, ty + 4, w, DIM);
		g.disableScissor();
		return Math.min(ty, maxY);
	}

	// ------------------------------------------------------------------ spellbook

	/** The folder after this one, in order; "" (the main list) after the last. */
	private static String nextFolder(String current) {
		List<com.omnispell.player.PlayerData.Folder> folders = ClientState.folders;
		if (folders.isEmpty()) return "";
		if (current == null) return folders.get(0).name;
		for (int i = 0; i < folders.size(); i++) {
			if (folders.get(i).name.equalsIgnoreCase(current)) return i + 1 < folders.size() ? folders.get(i + 1).name : "";
		}
		return "";
	}

	/** Two rows under the spell list: which folder is shown, and what can be done with it. */
	private void folderBar(GuiGraphics g, int x, int y, int w, com.omnispell.player.PlayerData.Folder viewing) {
		String title = viewing == null ? "Spellbook" : viewing.name;
		button(g, x, y, 14, 12, "<", !ClientState.folders.isEmpty(), false, () -> {
			List<com.omnispell.player.PlayerData.Folder> folders = ClientState.folders;
			int at = -1;
			for (int i = 0; i < folders.size(); i++) if (folders.get(i).name.equalsIgnoreCase(viewFolder)) at = i;
			viewFolder = at < 0 ? folders.get(folders.size() - 1).name : at == 0 ? null : folders.get(at - 1).name;
			selectedSpell = null;
			listScroll = 0;
		});
		g.fill(x + 16, y, x + w - 34, y + 12, INSET);
		g.omni$centeredText(font(), fit(title, w - 54), x + 16 + (w - 50) / 2, y + 2, viewing == null ? TEXT : GOLD);
		button(g, x + w - 32, y, 14, 12, ">", !ClientState.folders.isEmpty(), false, () -> {
			viewFolder = nextFolder(viewFolder);
			if (viewFolder.isEmpty()) viewFolder = null;
			selectedSpell = null;
			listScroll = 0;
		});
		button(g, x + w - 16, y, 16, 12, "+", ClientState.folders.size() < com.omnispell.spell.SpellCrafting.MAX_FOLDERS, false, () -> {
			renaming = true;
			naming = "new";
			search.setValue("");
			setFocused(search);
			search.setFocused(true);
		});
		if (over(x + w - 16, y, 16, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("New folder: type its name above, then Save"));
		}
		int y2 = y + 14;
		if (viewing == null) {
			g.omni$text(font(), ClientState.folders.isEmpty() ? "+ makes a folder" : "< > to see each folder", x + 2, y2 + 2, DIM, false);
			return;
		}
		com.omnispell.player.PlayerData.Folder folder = viewing;
		button(g, x, y2, 62, 12, folder.shown ? "In main: on" : "In main: off", true, folder.shown, () -> send("folder_toggle", folder.name));
		if (over(x, y2, 62, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("Whether this folder's spells also show in the main list"));
		}
		button(g, x + 64, y2, 44, 12, "Rename", true, false, () -> {
			renaming = true;
			naming = "folder";
			search.setValue(folder.name);
			setFocused(search);
			search.setFocused(true);
		});
		button(g, x + 110, y2, w - 110, 12, "Delete", true, false, () -> {
			send("folder_delete", folder.name);
			viewFolder = null;
		});
		if (over(x + 110, y2, w - 110, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("Removes the folder. Its spells go back to the main list."));
		}
	}

	/** The legacy spell whose Forget was clicked once: a second click forgets it for good. */
	private String confirmForget;

	private void spellbook(GuiGraphics g) {
		moveMenu = null;
		spellbookPage(g);
		if (moveMenu != null) moveMenu.run();
	}

	private void spellbookPage(GuiGraphics g) {
		com.omnispell.player.PlayerData.Folder viewing = null;
		for (com.omnispell.player.PlayerData.Folder folder : ClientState.folders) if (folder.name.equalsIgnoreCase(viewFolder)) viewing = folder;
		if (viewing == null) viewFolder = null;
		List<Spell> spells = new ArrayList<>();
		for (Spell spell : ClientState.spells) {
			com.omnispell.player.PlayerData.Folder home = null;
			for (com.omnispell.player.PlayerData.Folder folder : ClientState.folders) if (folder.name.equalsIgnoreCase(spell.folder)) home = folder;
			boolean inView = viewing == null ? (home == null || home.shown) : home == viewing;
			if (inView) spells.add(spell);
		}
		int lx = px + 8, lw = 150, top = py + 32, bottom = py + ph - 74 - 28, rh = 13;
		folderBar(g, lx, bottom + 1, lw, viewing);
		g.fill(lx, top - 2, lx + lw, bottom, INSET);
		int rows = (bottom - top) / rh;
		listScroll = Math.max(0, Math.min(listScroll, Math.max(0, spells.size() - rows)));
		if (spells.isEmpty()) g.omni$text(font(), viewFolder == null ? "No spells yet." : "Empty. Use Move on a spell.", lx + 6, top + 4, DIM, false);
		Spell selected = null;
		for (Spell spell : spells) if (spell.id.equals(selectedSpell)) selected = spell;
		if (selected == null && !spells.isEmpty()) {
			selected = spells.get(0);
			selectedSpell = selected.id;
		}
		for (int i = listScroll; i < spells.size() && i < listScroll + rows; i++) {
			Spell spell = spells.get(i);
			int cy = top + (i - listScroll) * rh;
			boolean isSelected = spell.id.equals(selectedSpell);
			if (isSelected || over(lx, cy - 1, lw, rh)) g.fill(lx, cy - 1, lx + lw, cy + rh - 1, isSelected ? 0xFF2A3E78 : 0xFF222C4A);
			g.fill(lx + 2, cy + 1, lx + 9, cy + 8, 0xFF000000 | SpellLook.color(spell));
			g.omni$text(font(), SpellLook.glyph(spell), lx + 12, cy + 1, DIM, false);
			g.omni$text(font(), fit(spell.label(), lw - 26 - (spell.legacy() ? 6 : 0)), lx + 21, cy + 1, SpellLook.tierColor(spell.tier), false);
			if (spell.legacy()) {
				// A small red dot: a legacy spell, made by the old Oracle. It cannot be remade.
				g.fill(lx + lw - 6, cy + 3, lx + lw - 3, cy + 6, 0xFFE0403A);
				if (over(lx + lw - 8, cy, 8, 9)) {
					tooltip = new ArrayList<>();
					tooltip.add(Component.literal("Legacy spell").withStyle(net.minecraft.ChatFormatting.RED));
					tooltip.add(Component.literal("Made by the old Oracle. It cannot be remade.").withStyle(net.minecraft.ChatFormatting.GRAY));
				}
			}
			hit(lx, cy - 1, lw, rh, () -> {
				selectedSpell = spell.id;
				renaming = false;
				moving = false;
				detailScroll = 0;
			});
		}

		int dx = px + 166, dw = pw - 176;
		ItemStack wand = minecraft.player == null ? ItemStack.EMPTY : WandItem.heldWand(minecraft.player);
		if (selected != null) {
			Spell shown = selected;
			// Naming: type in the box at the top right, then press Name. An empty box takes the name away.
			// Renaming: press Rename, type in the box that appears, press Save. An empty box takes the name away.
			if (renaming) {
				button(g, px + pw - 128 - 40, py + 30, 36, 14, "Save", true, true, () -> {
					String text = search.getValue().replace("|", " ");
					switch (naming) {
						case "new" -> send("folder_new", text);
						case "folder" -> {
							send("folder_rename", viewFolder + "|" + text);
							if (!text.isBlank()) viewFolder = text.strip();
						}
						default -> send("rename", shown.id + "|" + text);
					}
					renaming = false;
					naming = "spell";
					search.setValue("");
				});
			} else {
				button(g, px + pw - 8 - 50, py + 30, 50, 14, "Rename", true, false, () -> {
					renaming = true;
					naming = "spell";
					search.setValue(shown.nickname == null ? "" : shown.nickname);
					setFocused(search);
					search.setFocused(true);
				});
			}
			spellDetails(g, shown, dx, top + 18, dw, bottom + 14 - 22);
			int by = bottom + 14 - 18;
			if (!wand.isEmpty()) {
				g.omni$text(font(), "Slot:", dx, by + 4, DIM, false);
				for (int s = 0; s < WandItem.SLOTS; s++) {
					int slot = s;
					Spell there = WandItem.spell(wand, s);
					boolean here = there != null && there.id.equals(shown.id);
					button(g, dx + 26 + s * 18, by, 16, 15, String.valueOf(s + 1), true, here, () -> send("equip", slot + ":" + (here ? "" : shown.id)));
				}
			} else {
				g.omni$text(font(), "Hold a wand to equip.", dx, by + 4, DIM, false);
			}
			// Move steps the spell through the folders and back to the main list.
			// Move: where else the spell could go. With one choice it simply goes; with more, a list opens to pick from.
			List<String> places = new ArrayList<>();
			if (shown.folder != null) places.add("");
			for (com.omnispell.player.PlayerData.Folder folder : ClientState.folders) if (!folder.name.equalsIgnoreCase(shown.folder)) places.add(folder.name);
			int mx = dx + dw - 44 - 52, my = by;
			button(g, mx, my, 48, 15, "Move", !places.isEmpty(), moving, () -> {
				if (places.size() == 1) send("move", shown.id + "|" + places.get(0));
				else moving = !moving;
			});
			if (!moving && !places.isEmpty() && over(mx, my, 48, 15)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("Now in: " + (shown.folder == null ? "main list" : shown.folder)));
				tooltip.add(Component.literal(places.size() == 1 ? "Click to move to: " + (places.get(0).isEmpty() ? "main list" : places.get(0)) : "Click to choose where it goes").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
			if (moving) {
				moveMenu = () -> {
					int w = 90, h = 13, top2 = my - 2 - places.size() * h;
					g.fill(mx - 1, top2 - 1, mx + w + 1, my - 1, 0xFF0A0C14);
					for (int k = 0; k < places.size(); k++) {
						String place = places.get(k);
						button(g, mx, top2 + k * h, w, h - 1, place.isEmpty() ? "Main list" : place, true, false, () -> {
							send("move", shown.id + "|" + place);
							moving = false;
						});
					}
				};
			}
			// A legacy spell cannot be remade, so forgetting it asks twice.
			boolean confirm = shown.legacy() && shown.id.equals(confirmForget);
			button(g, dx + dw - 44, by, 44, 15, confirm ? "Sure?" : "Forget", true, confirm, () -> {
				if (shown.legacy() && !shown.id.equals(confirmForget)) {
					confirmForget = shown.id;
					return;
				}
				confirmForget = null;
				send("forget", shown.id);
				selectedSpell = null;
			});
			if (shown.legacy() && over(dx + dw - 44, by, 44, 15)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(confirm ? "Click again to forget it for good" : "A legacy spell: once forgotten it cannot be remade").withStyle(net.minecraft.ChatFormatting.RED));
				tooltip.add(Component.literal("Its words can then be crafted again by the new Oracle.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		}

		// The held wand's five slots, each with its key
		int wy = py + ph - 68;
		g.omni$horizontalLine(px + 4, px + pw - 5, wy - 4, LINE);
		ClientSettings settings = ClientSettings.get();
		String tapLabel = "Double-tap: " + (settings.doubleTap ? "on" : "off");
		int tapW = font().width(tapLabel) + 10;
		button(g, px + pw - 8 - tapW, wy - 2, tapW, 12, tapLabel, true, settings.doubleTap, () -> {
			settings.doubleTap = !settings.doubleTap;
			ClientSettings.save();
		});
		String coordLabel = "Coords: " + (settings.showCoords ? "on" : "off");
		int coordW = font().width(coordLabel) + 10;
		button(g, px + pw - 8 - tapW - coordW - 3, wy - 2, coordW, 12, coordLabel, true, settings.showCoords, () -> {
			settings.showCoords = !settings.showCoords;
			ClientSettings.save();
		});
		String sightLabel = "Sight: " + (settings.darkSight <= 0 ? "off" : settings.darkSight < 0.45f ? "low" : "high");
		int sightW = font().width(sightLabel) + 10;
		button(g, px + pw - 8 - tapW - coordW - sightW - 6, wy - 2, sightW, 12, sightLabel, true, settings.darkSight > 0, () -> {
			settings.darkSight = settings.darkSight <= 0 ? 0.3f : settings.darkSight < 0.45f ? 0.6f : 0f;
			ClientSettings.save();
		});
		String sprintLabel = "Sprint: " + (ClientState.wandSprint ? "on" : "off");
		int sprintW = font().width(sprintLabel) + 10;
		button(g, px + pw - 8 - tapW - coordW - sightW - sprintW - 9, wy - 2, sprintW, 12, sprintLabel, true, ClientState.wandSprint, () -> {
			ClientState.wandSprint = !ClientState.wandSprint;
			send("wand_sprint", ClientState.wandSprint ? "on" : "off");
		});
		String eggLabel = "Egg: " + (ClientState.waypointSummon ? "on" : "off");
		int eggW = font().width(eggLabel) + 10;
		int eggX = px + pw - 8 - tapW - coordW - sightW - sprintW - eggW - 12;
		button(g, eggX, wy - 2, eggW, 12, eggLabel, true, ClientState.waypointSummon, () -> {
			ClientState.waypointSummon = !ClientState.waypointSummon;
			send("waypoint_summon", ClientState.waypointSummon ? "on" : "off");
		});
		// A Dragon Egg wand's double-clicks, once you have one: their switches sit just above the row.
		if (ClientState.hasEggWand()) {
			String blinkLabel = "Blink: " + (settings.eggBlink ? "on" : "off");
			int blinkW = font().width(blinkLabel) + 10;
			int blinkX = px + pw - 8 - blinkW;
			button(g, blinkX, wy - 20, blinkW, 12, blinkLabel, true, settings.eggBlink, () -> {
				settings.eggBlink = !settings.eggBlink;
				ClientSettings.save();
			});
			String digLabel = "Bite: " + (settings.eggDig ? "on" : "off");
			int digW = font().width(digLabel) + 10;
			int digX = blinkX - digW - 3;
			button(g, digX, wy - 20, digW, 12, digLabel, true, settings.eggDig, () -> {
				settings.eggDig = !settings.eggDig;
				ClientSettings.save();
			});
			g.omni$text(font(), "Dragon Egg:", digX - font().width("Dragon Egg:") - 5, wy - 18, 0xFF9C8AC8, false);
			if (over(digX, wy - 20, digW, 12)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("On: sneak and double-click with a Dragon Egg wand to bite through the plain blocks where you look (" + com.omnispell.spell.DragonEgg.DIG_COST + " Phase)."));
				tooltip.add(Component.literal("Ores and special blocks stay; harder stone, fewer blocks. A sneaking click then waits a moment to see if a second follows.").withStyle(net.minecraft.ChatFormatting.GRAY));
				tooltip.add(Component.literal("Off: a sneaking click switches spells at once.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
			if (over(blinkX, wy - 20, blinkW, 12)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("On: right-click with a Dragon Egg wand to blink up to " + (int) com.omnispell.spell.DragonEgg.BLINK_REACH + " blocks where you look ("
						+ com.omnispell.spell.DragonEgg.BLINK_COST + " Phase, " + com.omnispell.spell.DragonEgg.BLINK_COOLDOWN / 20 + "s to recharge)."));
				tooltip.add(Component.literal("Holding right-click still raises the ward. Off: right-click only raises the ward.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		}
		if (over(eggX, wy - 2, eggW, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("On: sneak and use a Dragon Egg wand on a block to summon a waypoint (" + (int) com.omnispell.waypoint.Summoning.COST + " Phase)."));
			tooltip.add(Component.literal("Off: the egg wand sneak-uses like any other wand.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		if (over(px + pw - 8 - tapW - coordW - sightW - sprintW - 9, wy - 2, sprintW, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("On: sprinting with a wand in hand runs a third faster, spending Phase mana."));
			tooltip.add(Component.literal("Off: you sprint like anyone else and keep the mana.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		if (over(px + pw - 8 - tapW - coordW - sightW - 6, wy - 2, sightW, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("Dark sight: how much you can see in the dark (off, low, high)."));
		}
		if (over(px + pw - 8 - tapW, wy - 2, tapW, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("On: the first press of a spell key shows the spell, the second casts it."));
			tooltip.add(Component.literal("Off: one press casts.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		if (wand.isEmpty()) {
			g.omni$text(font(), "No wand in hand.", px + 8, wy + 1, DIM, false);
			return;
		}
		g.omni$text(font(), wand.getHoverName().getString(), px + 8, wy + 1, ACCENT, false);
		int sw = (pw - 16 - 4 * 3) / 5;
		for (int s = 0; s < WandItem.SLOTS; s++) {
			int slot = s;
			Spell spell = WandItem.spell(wand, s);
			int sx = px + 8 + s * (sw + 3);
			boolean isSel = s == WandItem.selected(wand);
			g.fill(sx, wy + 13, sx + sw, wy + 41, INSET);
			g.omni$outline(sx, wy + 13, sw, 28, isSel ? ACCENT : LINE);
			g.omni$text(font(), spell == null ? "—" : fit(spell.label(), sw - 6), sx + 3, wy + 16, spell == null ? DIM : SpellLook.tierColor(spell.tier), false);
			hit(sx, wy + 13, sw, 14, () -> send("select", String.valueOf(slot)), () -> send("equip", slot + ":"));
			if (spell != null && over(sx, wy + 13, sw, 14)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(spell.label()));
				tooltip.add(Component.literal("Click to select · Right-click to clear").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
			// The key for this slot: click, then press the key you want.
			boolean waiting = capturing == s;
			String keyText = waiting ? "press a key" : "Key: " + OmnispellClient.CAST[s].getTranslatedKeyMessage().getString();
			int ky = wy + 28;
			boolean hoverKey = over(sx + 1, ky, sw - 2, 12);
			g.fill(sx + 1, ky, sx + sw - 1, ky + 12, waiting ? 0xFF3A2E10 : hoverKey ? 0xFF222C4A : 0xFF161B2A);
			g.omni$centeredText(font(), fit(keyText, sw - 6), sx + sw / 2, ky + 2, waiting ? GOLD : hoverKey ? 0xFFFFFFFF : DIM);
			hit(sx + 1, ky, sw - 2, 12, () -> capturing = waiting ? -1 : slot);
			if (hoverKey && !waiting) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("Click, then press the key for spell " + (slot + 1) + "."));
				tooltip.add(Component.literal("Escape cancels. Delete clears the key.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		}
	}

	// ------------------------------------------------------------------ guide

	/** How far the guide's (or the lore's) list of sections is scrolled: it is longer than the page. */
	private static int sectionScroll;

	private void guide(GuiGraphics g, Map<String, List<String>> sections, boolean lore) {
		String current = lore ? loreSection : guideSection;
		int lx = px + 8, top = py + 32, lw = 104;
		int bottom = py + ph - 16;
		int rows = Math.max(1, (bottom - top) / 14);
		List<String> names = new ArrayList<>(sections.keySet());
		sectionScroll = Math.max(0, Math.min(sectionScroll, names.size() - rows));
		for (int i = 0; i < rows && sectionScroll + i < names.size(); i++) {
			String name = names.get(sectionScroll + i);
			button(g, lx, top + i * 14, lw, 13, name, true, name.equals(current), () -> {
				if (lore) loreSection = name;
				else guideSection = name;
				detailScroll = 0;
			});
		}
		// more above or below: a mark, and the mouse wheel over the list moves it
		if (sectionScroll > 0) g.omni$centeredText(font(), "▲", lx + lw / 2, top - 9, DIM);
		if (sectionScroll + rows < names.size()) g.omni$centeredText(font(), "▼", lx + lw / 2, top + rows * 14, DIM);
		int dx = lx + lw + 10, dw = pw - lw - 30;
		g.fill(dx - 4, top - 2, px + pw - 6, bottom, INSET);
		List<String> paragraphs = sections.getOrDefault(current, List.of());
		g.enableScissor(dx - 4, top, px + pw - 6, bottom - 2);
		int y = top + 2 - detailScroll * 10;
		for (String p : paragraphs) {
			if (p.startsWith(Guide.MARKED)) { // a line of the creative ledger
				y = wrapped(g, p.substring(1), dx, y, dw, 0xFFFF7A6A) + 3;
				continue;
			}
			boolean heading = p.equals(p.toUpperCase()) && p.length() < 24;
			y = wrapped(g, p, dx, y, dw, heading ? GOLD : TEXT) + 5;
		}
		g.disableScissor();
		int contentHeight = y + detailScroll * 10 - top;
		if (contentHeight <= bottom - top && detailScroll > 0) detailScroll = Math.max(0, detailScroll - 1);
	}

	// ------------------------------------------------------------------ bosses

	private void bosses(GuiGraphics g) {
		int x = px + 10, top = py + 30, w = pw - 20, bottom = py + ph - 16;
		g.enableScissor(px + 4, top, px + pw - 4, bottom);
		int y = top + 2 - detailScroll * 10;

		// Razza stands apart, at the top.
		boolean razza = ClientState.bosses.contains("razza");
		g.fill(x, y, x + w, y + 30, 0xFF1A1020);
		g.omni$outline(x, y, w, 30, razza ? GOLD : 0xFF6A3A8A);
		g.omni$outline(x + 1, y + 1, w - 2, 28, razza ? 0xFF8A6A20 : 0xFF2A1838);
		g.omni$text(font(), razza ? "✔" : "?", x + 6, y + 11, razza ? GOLD : 0xFFC080FF, false);
		g.omni$text(font(), "Razza, the Unbound", x + 20, y + 5, razza ? GOLD : 0xFFE0B0FF, false);
		g.omni$text(font(), fit(razza ? "The seals are broken." : ClientState.bosses.contains("ender_dragon")
				? "The dragon is dead. Take a wand to its egg." : "He is not here. Not until the dragon falls.", w - 26), x + 20, y + 17, DIM, false);
		y += 36;

		g.omni$text(font(), "LAIRS  ·  the door tells you what waits inside", x, y, DIM, false);
		y += 12;
		int col = (w - 4) / 2;
		int i = 0;
		for (com.omnispell.boss.BossDef def : com.omnispell.boss.BossDef.ALL.values()) {
			if (def.tier >= 7) continue;
			boolean done = ClientState.bosses.contains(def.id);
			int bx = x + (i % 2) * (col + 4);
			int by = y + (i / 2) * 24;
			g.fill(bx, by, bx + col, by + 21, INSET);
			g.omni$outline(bx, by, col, 21, done ? GOOD : LINE);
			g.omni$text(font(), done ? "✔" : "·", bx + 5, by + 6, done ? GOOD : DIM, false);
			g.omni$text(font(), fit(done ? def.name : "Unknown", col - 20), bx + 16, by + 2, done ? 0xFFFFFFFF : DIM, false);
			g.omni$text(font(), fit(com.omnispell.boss.BossDef.TIER_NAMES[def.tier] + " door" + (done ? " · " + def.lesson : ""), col - 20), bx + 16, by + 11, done ? DIM : 0xFF5A6480, false);
			i++;
		}
		y += ((i + 1) / 2) * 24 + 6;

		g.omni$text(font(), "GREAT FOES", x, y, DIM, false);
		y += 12;
		String[][] known = {
				{"wither", "The Wither", "Guards a word of ruin."},
				{"warden", "The Warden", "Guards a word of the unseen."},
				{"ender_dragon", "The Ender Dragon", "Guards one of the rarest words."},
		};
		int third = (w - 8) / 3;
		for (int k = 0; k < known.length; k++) {
			boolean done = ClientState.bosses.contains(known[k][0]);
			int bx = x + k * (third + 4);
			g.fill(bx, y, bx + third, y + 21, INSET);
			g.omni$outline(bx, y, third, 21, done ? GOOD : LINE);
			g.omni$text(font(), (done ? "✔ " : "· ") + known[k][1], bx + 4, y + 2, done ? 0xFFFFFFFF : TEXT, false);
			g.omni$text(font(), fit(known[k][2], third - 8), bx + 4, y + 11, DIM, false);
		}
		y += 26;
		g.disableScissor();
		int contentHeight = y + detailScroll * 10 - top;
		if (contentHeight <= bottom - top && detailScroll > 0) detailScroll--;
	}

	// ------------------------------------------------------------------ input

	@Override
	public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
		if (capturing >= 0) {
			net.minecraft.client.KeyMapping mapping = OmnispellClient.CAST[capturing];
			if (keyCode != org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE) {
				boolean clear = keyCode == com.mojang.blaze3d.platform.InputConstants.KEY_DELETE;
				mapping.setKey(clear ? com.mojang.blaze3d.platform.InputConstants.UNKNOWN : com.mojang.blaze3d.platform.InputConstants.getKey(keyCode, scanCode));
				net.minecraft.client.KeyMapping.resetMapping();
				minecraft.options.save();
			}
			capturing = -1;
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (super.mouseClicked(mouseX, mouseY, button)) return true;
		boolean right = button == 1;
		// Later regions are drawn on top, so they get the click first.
		for (int i = regions.size() - 1; i >= 0; i--) {
			Region region = regions.get(i);
			if (!region.has(mouseX, mouseY)) continue;
			Runnable action = right ? region.alt : region.action;
			if (action == null) continue;
			action.run();
			Minecraft.getInstance().getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK, 1.0f));
			return true;
		}
		if (addMenu) addMenu = false;
		moving = false; // a click anywhere else closes the Move list
		return false;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int step = scrollY > 0 ? -1 : 1;
		if ((tab == 3 || tab == 4) && x < px + 116) { // the list of guide or lore sections
			sectionScroll = Math.max(0, sectionScroll + step);
			return true;
		}
		boolean overList = tab == 0 || (tab == 1 && x >= px + 166) || (tab == 2 && x < px + 162);
		if (overList) listScroll = Math.max(0, listScroll + step);
		else detailScroll = Math.max(0, Math.min(200, detailScroll + step * 2));
		return true;
	}
}
