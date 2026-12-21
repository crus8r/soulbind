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
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The Book of Words, drawn as an open book: the Dictionary (the words you know), Craft (build a spell), the Spellbook
 * (your spells), the Wand (its five slots, your options and your costume), the Guide, the Lore and the Bosses.
 *
 * <p>With the Aether installed the book is the Aether's own lore book, drawn from that mod's files as the game runs
 * (nothing of it is copied into this mod); without it, a plain book drawn here.
 */
public class BookScreen extends Screen {
	private static final String[] TABS = {"Dictionary", "Craft", "Spellbook", "Guide", "Lore", "Bosses", "Wand"};
	/** The tabs in the order they sit along the top of each page. */
	private static final String[] ADDABLE = {"intention", "charge", "source", "attribute"};

	// Ink on the page (ARGB)
	private static final int PAGE = BookArt.PAGE, LINE = BookArt.LINE;
	private static final int TEXT = BookArt.TEXT, DIM = BookArt.DIM, FAINT = BookArt.FAINT, STRONG = BookArt.STRONG;
	private static final int ACCENT = BookArt.ACCENT, GOLD = 0xFF9A6A10, BAD = 0xFFBA370F, GOOD = 0xFF3F8A3F, VIOLET = 0xFF7A3FB8;

	private static final ResourceLocation BOOK = BookArt.BOOK;
	/** The tabs, in the order they stand under the book. */
	private static final int[] TAB_ROW = {0, 1, 2, 6, 3, 4, 5};
	private boolean art;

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
	/** The top and height of the page space inside the cover. What is written on the pages starts a little higher (py) and so has a little more room (ph). */
	private int bookY, bookH;
	/** The two pages: where the left one's text starts, where the right one's starts, and how wide each is. */
	private int lx0, rx0, pgw;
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

	/** Where the book's pages sit on a screen of this size: left, top, width and height of the space inside the cover. The tabs stand in a row under the book. */
	private static int[] frame(int width, int height) {
		int pw = Math.min(400, width - 18), ph = Math.min(230, height - 40);
		return new int[]{(width - pw) / 2, (height - ph - 37) / 2 + 6, pw, ph};
	}

	/** A tab's button under the book: left, top, width, height. */
	private static int[] tabBox(int place, int[] f) {
		int n = TAB_ROW.length, room = f[2] + 14, w = (room - (n - 1) * 2) / n;
		int x = f[0] - 7 + (room - (n * w + (n - 1) * 2)) / 2 + place * (w + 2);
		return new int[]{x, f[1] + f[3] + 15, w, 15};
	}

	/** The middle of a tab's button on a screen of this size, for a test to click. */
	public static int[] tabCentre(int index, int width, int height) {
		int[] f = frame(width, height);
		for (int place = 0; place < TAB_ROW.length; place++) {
			if (TAB_ROW[place] != index) continue;
			int[] box = tabBox(place, f);
			return new int[]{box[0] + box[2] / 2, box[1] + box[3] / 2};
		}
		return new int[]{f[0], f[1]};
	}

	/** Where the text box sits: a white slip with a slate edge, drawn here; the game's own box inside it has no border. */
	private int boxX, boxY, boxW;

	private void place(int x, int y, int w) {
		boxX = x;
		boxY = y;
		boxW = w;
		search.setX(x + 4);
		search.setY(y + 3);
		search.setWidth(w - 8);
	}

	@Override
	protected void init() {
		int[] f = frame(width, height);
		px = f[0];
		bookY = f[1];
		bookH = f[3];
		py = bookY - 9;
		pw = f[2];
		ph = bookH + 9;
		lx0 = px + 8;
		pgw = pw / 2 - 17;
		rx0 = px + pw / 2 + 9;
		art = BookArt.installed();
		String typed = search == null ? "" : search.getValue(); // the window changed size: keep what was typed
		boolean typing = search != null && search.isFocused();
		search = new EditBox(font(), rx0, py + 30, pgw, 14, Component.literal("Search"));
		search.setBordered(false);
		search.setTextColor(TEXT);
		place(rx0, py + 30, pgw);
		search.setMaxLength(32);
		search.setValue(typed);
		search.setResponder(text -> listScroll = 0);
		addWidget(search); // it takes the typing; the words are drawn here, as ink on the page
		if (typing) type();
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
		BookArt.button(g, art, x, y, w, h, label, enabled, lit, enabled && over(x, y, w, h));
		if (enabled && action != null) hit(x, y, w, h, action);
	}

	private void inset(GuiGraphics g, int x1, int y1, int x2, int y2) {
		BookArt.inset(g, art, x1, y1, x2, y2);
	}

	/** The text box takes the typing. */
	private void type() {
		setFocused(search);
		search.setFocused(true);
	}

	/** How far the text shown last could be scrolled, in lines. */
	private int detailMax;

	/** What was drawn from the scrolled top was this tall, in a space this tall: keeps the scroll within it, and marks where it stands. */
	private void scrolled(GuiGraphics g, int content, int x, int top, int bottom) {
		int view = bottom - top;
		detailMax = Math.max(0, (content - view + 9) / 10);
		detailScroll = Math.min(detailScroll, detailMax);
		thumb(g, x, top, bottom, detailScroll, detailMax, view, content);
	}

	/** A thin mark in the margin showing how far down a longer page or list you are. */
	private static void thumb(GuiGraphics g, int x, int top, int bottom, int at, int max, int view, int content) {
		if (max <= 0) return;
		int room = bottom - top, size = Math.max(10, room * view / Math.max(1, content));
		int y = top + (room - size) * at / max;
		g.fill(x, top, x + 1, bottom, LINE);
		g.fill(x, y, x + 1, y + size, STRONG);
	}

	/** A row of a list: lit when it is the one picked, pressed into the page otherwise. */
	private void slab(GuiGraphics g, int x1, int y1, int x2, int y2, boolean on) {
		if (on) BookArt.picked(g, art, x1, y1, x2, y2);
		else inset(g, x1, y1, x2, y2);
	}

	/** Ink on the page, or white with its shadow on a picked row, as on the Aether's lit buttons. */
	private void ink(GuiGraphics g, String text, int x, int y, int color, boolean lit) {
		g.omni$text(font(), text, x, y, lit ? 0xFFFFFFFF : color, lit);
	}

	/** Ink has no shadow: text set in the middle of a span of the page. */
	private void centered(GuiGraphics g, String text, int cx, int y, int color) {
		g.omni$text(font(), text, cx - font().width(text) / 2, y, color, false);
	}

	private static int tierInk(int tier) {
		return switch (tier) {
			case 1 -> 0xFF50505A;
			case 2 -> GOOD;
			case 3 -> ACCENT;
			case 4 -> VIOLET;
			default -> 0xFF9A6200;
		};
	}

	private static String fit(String text, int width) {
		return BookArt.fit(text, width);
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
			case "base" -> 0xFF2B62B8;
			case "command" -> 0xFF6A4FC8;
			case "intention" -> 0xFF2A8552;
			case "charge" -> 0xFFC2521C;
			case "source" -> 0xFF8A5C00;
			default -> 0xFF1C8585;
		};
	}

	private static void send(String action, String arg) {
		ClientPlayNetworking.send(new OmniNet.BookAction(action, arg));
	}

	// ------------------------------------------------------------------ frame

	private boolean backgroundDone;

	@Override
	public void renderBackground(GuiGraphics g, int mx, int my, float partial) {
		if (backgroundDone) return;
		backgroundDone = true;
		super.renderBackground(g, mx, my, partial);
	}

	@Override
	public void render(GuiGraphics g, int mx, int my, float partial) {
		mouseX = mx;
		mouseY = my;
		regions.clear();
		tooltip = null;

		// The world behind is dimmed and blurred first, once; the book is then drawn sharp on top of it.
		backgroundDone = false;
		renderBackground(g, mx, my, partial);
		book(g);
		tabs(g);
		centered(g, TABS[tab], lx0 + pgw / 2, py + 12, STRONG);
		String essence = "✦ " + ClientState.essence;
		g.omni$text(font(), essence, rx0 + pgw - font().width(essence), py + 12, ACCENT, false);
		g.fill(lx0, py + 24, lx0 + pgw, py + 25, LINE);
		g.fill(rx0, py + 24, rx0 + pgw, py + 25, LINE);

		search.visible = tab == 0 || (tab == 2 && renaming) || (tab == 1 && ClientState.pending == null);
		search.setMessage(Component.literal(tab != 2 ? "Search" : naming.equals("spell") ? "Nickname" : "Folder name"));

		switch (tab) {
			case 0 -> dictionary(g);
			case 1 -> craft(g);
			case 2 -> spellbook(g);
			case 3, 4 -> guide(g, pages(tab == 4), tab == 4);
			case 5 -> bosses(g);
			default -> wand(g);
		}

		// What the game last said: along the foot of the left page and on to the right one, or on a slip when it is longer
		boolean waits = ClientState.message.endsWith("..."); // the Oracle is at work: it stays until there is an answer
		if (!ClientState.message.isEmpty() && ClientState.clientTick - ClientState.messageAtTick < (waits ? 2400 : 160)) {
			List<FormattedCharSequence> lines = font().split(Component.literal(ClientState.message), pgw);
			int ink = ClientState.messageOk ? GOOD : BAD;
			int from = py + ph - 11;
			if (lines.size() > 2) {
				from = py + ph - 1 - lines.size() * 10;
				g.fill(lx0 - 3, from - 4, lx0 + pgw + 3, py + ph, LINE);
				g.fill(lx0 - 2, from - 3, lx0 + pgw + 2, py + ph - 1, PAGE);
				for (int i = 0; i < lines.size(); i++) g.omni$text(font(), lines.get(i), lx0, from + i * 10, ink, false);
			} else for (int i = 0; i < lines.size(); i++) g.omni$text(font(), lines.get(i), i == 0 ? lx0 : rx0, from, ink, false);
		}

		if (search.visible) {
			inset(g, boxX, boxY, boxX + boxW, boxY + 14);
			String typed = search.getValue();
			boolean caret = search.isFocused() && net.minecraft.Util.getMillis() / 300 % 2 == 0;
			if (typed.isEmpty() && !search.isFocused()) {
				g.omni$text(font(), search.getMessage().getString(), boxX + 4, boxY + 3, FAINT, false);
			} else {
				String tail = font().plainSubstrByWidth(typed, boxW - 12, true);
				g.omni$text(font(), tail, boxX + 4, boxY + 3, TEXT, false);
				if (caret) g.fill(boxX + 4 + font().width(tail), boxY + 2, boxX + 5 + font().width(tail), boxY + 12, TEXT);
			}
		}
		super.render(g, mx, my, partial);
		if (tooltip != null) {
			List<FormattedCharSequence> lines = new ArrayList<>();
			for (Component line : tooltip) lines.addAll(font().split(line, 200));
			g.renderTooltip(font(), lines, mx, my);
		}
	}

	/** The open book itself. The Aether's is cut into pieces so its cover, gutter and page edges keep their size and only the plain page stretches. */
	private void book(GuiGraphics g) {
		int x = px - 7, y = bookY - 6, w = pw + 14, h = bookH + 19;
		if (!art) {
			g.fill(x, y + 2, x + w, y + h, 0xFF1C2C36);
			g.fill(x + 1, y + 3, x + w - 1, y + h - 1, 0xFF486575);
			g.fill(x + 6, y + 2, x + w - 6, y + h - 6, 0xFF9E9E9E);
			g.fill(x + 7, y + 2, x + w - 7, y + h - 12, PAGE);
			g.fill(x + w / 2 - 2, y + 2, x + w / 2, y + h - 12, 0xFFC8C8C8);
			g.fill(x + w / 2, y + 2, x + w / 2 + 1, y + h - 12, 0xFF858585);
			return;
		}
		int mid = h - 10 - 17;                       // rows: 10 of top edge, the page, 17 of page ends and cover
		int side = (w - 12 - 34 - 12) / 2;           // columns: cover, page, gutter, page, cover
		int[][] rows = {{y, 10, 0, 10}, {y + 10, mid, 10, 78}};
		for (int[] r : rows) {
			g.blit(BOOK, x, r[0], 12, r[1], 0, r[2], 12, r[3], 256, 256);
			g.blit(BOOK, x + 12, r[0], side, r[1], 12, r[2], 54, r[3], 256, 256);
			g.blit(BOOK, x + 12 + side, r[0], w - 24 - 2 * side, r[1], 100, r[2], 34, r[3], 256, 256);
			g.blit(BOOK, x + w - 12 - side, r[0], side, r[1], 168, r[2], 54, r[3], 256, 256);
			g.blit(BOOK, x + w - 12, r[0], 12, r[1], 222, r[2], 12, r[3], 256, 256);
		}
		// the foot: the pages fan up toward the gutter, so more of the middle keeps its size
		int by = y + h - 17, foot = (w - 12 - 106 - 12) / 2;
		g.blit(BOOK, x, by, 12, 17, 0, 88, 12, 17, 256, 256);
		g.blit(BOOK, x + 12, by, foot, 17, 12, 88, 52, 17, 256, 256);
		g.blit(BOOK, x + 12 + foot, by, w - 24 - 2 * foot, 17, 64, 88, 106, 17, 256, 256);
		g.blit(BOOK, x + w - 12 - foot, by, foot, 17, 170, 88, 52, 17, 256, 256);
		g.blit(BOOK, x + w - 12, by, 12, 17, 222, 88, 12, 17, 256, 256);
	}

	private void tabs(GuiGraphics g) {
		int[] f = {px, bookY, pw, bookH};
		for (int place = 0; place < TAB_ROW.length; place++) {
			int index = TAB_ROW[place];
			int[] box = tabBox(place, f);
			button(g, box[0], box[1], box[2], box[3], TABS[index], true, tab == index, () -> {
				tab = index;
				renaming = false;
				moving = false;
				capturing = -1;
				sectionScroll = 0;
				listScroll = 0;
				detailScroll = 0;
				addMenu = false;
				search.setValue("");
			});
		}
	}

	// ------------------------------------------------------------------ dictionary

	/** The dictionary word clicked on, and whether its Forget was clicked once. */
	private String pickedWord;
	private boolean sureWord;

	private void dictionary(GuiGraphics g) {
		place(rx0, py + 30, pgw);
		// The kinds of word, down the left page
		int y = py + 32;
		for (String type : WordBank.WORD_TYPES) {
			int have = 0, all = 0;
			for (Word word : WordBank.wordsOfType(type)) { // moderator-only words are not counted
				all++;
				if (ClientState.words.contains(word.id)) have++;
			}
			boolean on = dictFilter.equals(type);
			if (on || over(lx0, y - 2, pgw, 12)) slab(g, lx0, y - 2, lx0 + pgw, y + 10, on);
			Icons.draw(g, type, lx0 + 2, y - 1, on ? 0xFFFFFF : typeColor(type));
			ink(g, label(type), lx0 + 15, y, TEXT, on);
			String count = have + " / " + all;
			ink(g, count, lx0 + pgw - 4 - font().width(count), y, DIM, on);
			hit(lx0, y - 2, pgw, 12, () -> {
				dictFilter = type;
				listScroll = 0;
			});
			y += 12;
		}
		g.fill(lx0, y + 2, lx0 + pgw, y + 3, LINE);
		y += 9;

		// The word clicked on, under them
		Word picked = pickedWord == null ? null : WordBank.word(pickedWord);
		if (picked != null && !ClientState.words.contains(picked.id)) {
			picked = null;
			pickedWord = null;
		}
		if (picked != null) {
			Word word = picked;
			g.omni$text(font(), word.spelling, lx0, y, typeColor(word.type), false);
			g.omni$text(font(), fit(word.english, pgw - font().width(word.spelling) - 8), lx0 + font().width(word.spelling) + 6, y, TEXT, false);
			y += 11;
			g.omni$text(font(), fit(label(word.type) + (word.category != null ? " · " + word.category : "") + (word.tier != null ? " · power " + word.tier : ""), pgw), lx0, y, DIM, false);
			y += 13;
			if (word.description != null && !word.description.isBlank()) {
				g.enableScissor(lx0, y, lx0 + pgw, py + ph - 32);
				wrapped(g, word.description, lx0, y, pgw, TEXT);
				g.disableScissor();
			}
			String label = sureWord ? "Sure?" : "Forget";
			int fw = 44, fx = lx0 + pgw - fw, fy = py + ph - 29;
			button(g, fx, fy, fw, 14, label, true, sureWord, () -> {
				if (!sureWord) {
					sureWord = true;
					return;
				}
				send("forget_word", word.id);
				pickedWord = null;
				sureWord = false;
			});
			if (over(fx, fy, fw, 14)) tooltip = List.of(
					Component.literal(sureWord ? "Click again to forget " + word.spelling : "Strike " + word.spelling + " from your dictionary"),
					Component.literal("Spells made with it still work. A scroll can teach it again.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		int total = 0;
		for (Word word : WordBank.words()) if (!word.excluded) total++;
		g.omni$text(font(), ClientState.words.size() + " of " + total + " words", lx0, py + ph - 25, DIM, false);

		// The words of that kind, on the right page
		String query = search.getValue().trim().toLowerCase();
		List<Word> known = new ArrayList<>();
		for (Word word : WordBank.allOfType(dictFilter)) {
			if (!ClientState.words.contains(word.id)) continue;
			if (!query.isEmpty() && !word.english.toLowerCase().contains(query) && !word.spelling.toLowerCase().contains(query)) continue;
			known.add(word);
		}
		known.sort((a, b) -> a.spelling.compareToIgnoreCase(b.spelling));
		int top = py + 50, bottom = py + ph - 15;
		int cols = 2, cw = pgw / cols, rh = 12;
		int rows = (bottom - top) / rh;
		int maxScroll = Math.max(0, (known.size() + cols - 1) / cols - rows);
		listScroll = Math.max(0, Math.min(listScroll, maxScroll));
		for (int i = listScroll * cols; i < known.size() && i < (listScroll + rows) * cols; i++) {
			Word word = known.get(i);
			int cx = rx0 + 2 + (i % cols) * cw;
			int cy = top + (i / cols - listScroll) * rh;
			boolean on = word.id.equals(pickedWord), hover = over(cx - 2, cy - 2, cw - 2, rh);
			if (on || hover) slab(g, cx - 2, cy - 2, cx + cw - 4, cy + rh - 2, on);
			ink(g, word.spelling, cx, cy, typeColor(word.type), on);
			ink(g, fit(word.shortName(), cw - font().width(word.spelling) - 10), cx + font().width(word.spelling) + 5, cy, DIM, on);
			if (hover) tooltip = wordTooltip(word);
			hit(cx - 2, cy - 2, cw - 2, rh, () -> {
				pickedWord = word.id.equals(pickedWord) ? null : word.id;
				sureWord = false;
			});
		}
		if (known.isEmpty()) centered(g, query.isEmpty() ? "You know no " + dictFilter + " words yet." : "No match.", rx0 + pgw / 2, top + 30, DIM);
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

	/** How wide the button of the i-th kind of spell is: those on each page share its width. */
	private int chip(int i, int per, int kinds) {
		int here = i < per ? per : kinds - per;
		return (pgw - (here - 1) * 2) / here;
	}

	private void craft(GuiGraphics g) {
		if (ClientState.pending != null) {
			pending(g);
			return;
		}
		// Spell type chips
		place(rx0 + pgw - 92, py + 48, 92);
		int y = py + 30;
		int i = 0;
		// the kinds of spell: half along the top of each page
		int kinds = 1; // the ritual, and each kind of spell
		for (WordBank.SpellType type : WordBank.spellTypes()) kinds++;
		int per = (kinds + 1) / 2;
		for (WordBank.SpellType type : WordBank.spellTypes()) {
			boolean unlocked = ClientState.spellTypes.contains(type.id);
			String name = switch (type.id) {
				case "enchantment" -> "Enchant";
				case "conjuration" -> "Conjure";
				case "exploration" -> "Explore";
				default -> type.name.replace(" Spells", "");
			};
			int chipW = chip(i, per, kinds), bx = (i < per ? lx0 : rx0) + (i % per) * (chipW + 2);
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
		int chipW = chip(i, per, kinds), rx = (i < per ? lx0 : rx0) + (i % per) * (chipW + 2);
		button(g, rx, y, chipW, 14, "Ritual", ritualsOpen, craftType.equals("ritual"), () -> {
			craftType = "ritual";
			listScroll = 0;
			addMenu = false;
		});
		if (over(rx, y, chipW, 14)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal("Rituals"));
			tooltip.add(Component.literal("Two to four parts make one spell. The first part is the spell; each one after adds to it.").withStyle(net.minecraft.ChatFormatting.GRAY));
			tooltip.add(Component.literal("A part is a set of words, or a spell from your book.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		if (craftType.equals("ritual")) {
			ritual(g);
			return;
		}

		// Formula slots, left column
		int sx = lx0, sy = py + 50, sw = pgw;
		int pitch = Math.min(16, (py + ph - 62 - sy - 15) / Math.max(1, slotTypes.size())), sh = Math.min(14, pitch - 1); // closer together on a small screen
		int in = (sh - 8) / 2;
		for (int s = 0; s < slotTypes.size(); s++) {
			int index = s;
			String wordType = slotTypes.get(s);
			Word word = slotWords.get(s) == null ? null : WordBank.word(slotWords.get(s));
			int by = sy + s * pitch;
			boolean active = s == activeSlot;
			slab(g, sx, by, sx + sw, by + sh, active);
			Icons.draw(g, wordType, sx + 3, by + (sh - 9) / 2, active ? 0xFFFFFF : typeColor(wordType));
			String tag = label(wordType) + (required(wordType) ? " *" : "");
			if (word == null) {
				ink(g, tag, sx + 16, by + in, DIM, active);
			} else {
				ink(g, word.spelling, sx + 16, by + in, STRONG, active);
				ink(g, fit(word.shortName(), sw - font().width(word.spelling) - 38), sx + 21 + font().width(word.spelling), by + in, DIM, active);
			}
			hit(sx, by, sw - 14, sh, () -> {
				activeSlot = index;
				listScroll = 0;
			}, () -> slotWords.set(index, null));
			// x: clear the word, or remove an optional empty slot
			g.omni$text(font(), "×", sx + sw - 10, by + in, over(sx + sw - 14, by, 14, sh) ? BAD : DIM, false);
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
		int addY = sy + slotTypes.size() * pitch;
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
		inset(g, sx, by, sx + sw, by + 30);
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
				tooltip.add(Component.literal("On others, the spell is shaped for them: a wall that pushes foes back, a charm, a friend healed.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		} else {
			centered(g, "INCANTATION", sx + sw / 2, by + 3, DIM);
		}
		String name = chosen.isEmpty() ? "…" : Spell.incantation(chosen);
		centered(g, fit(name, sw - 6), sx + sw / 2, by + 16, ACCENT);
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
		int lx = rx0, lw = pgw, top = py + 68, bottom = py + ph - 15;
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
			int cx = lx + 2 + (n % cols) * cw;
			int cy = top + (n / cols - listScroll) * rh;
			boolean hover = over(cx - 2, cy - 1, cw - 2, rh);
			if (hover) inset(g, cx - 2, cy - 1, cx + cw - 4, cy + rh - 1);
			g.omni$text(font(), word.spelling, cx, cy, suits ? (hover ? STRONG : typeColor(wordType)) : FAINT, false);
			g.omni$text(font(), fit(word.shortName(), cw - font().width(word.spelling) - 12), cx + font().width(word.spelling) + 5, cy, suits ? DIM : FAINT, false);
			if (hover) {
				tooltip = wordTooltip(word);
				if (!suits) tooltip.add(Component.literal("Unusual for this kind of spell.").withStyle(net.minecraft.ChatFormatting.GOLD));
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
		if (list.isEmpty()) centered(g, query.isEmpty() ? "No " + wordType + " words left to use." : "No match.", lx + lw / 2, top + 30, DIM);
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
		int sx = lx0, sw = pgw;
		place(rx0 + pgw - 70, py + 48, 70);
		// the kind of ritual
		int kw = 20;
		for (int k = 0; k < RITUAL_KINDS.length; k++) {
			String kind = RITUAL_KINDS[k];
			boolean known = ClientState.spellTypes.contains(kind);
			String name = switch (kind) {
				case "conjuration" -> "Conjure";
				case "exploration" -> "Explore";
				default -> Character.toUpperCase(kind.charAt(0)) + kind.substring(1);
			};
			int bx = sx + k * (kw + 2);
			button(g, bx, py + 47, kw, 14, "", known, ritualKind.equals(kind), () -> ritualKind = kind);
			Icons.shadowed(g, kind, bx + 5, py + 49, known ? 0xFFFFFF : 0xB0B0B0);
			if (ritualKind.equals(kind)) g.omni$text(font(), name + " ritual", sx + 4 * (kw + 2) + 6, py + 50, TEXT, false);
			if (over(bx, py + 47, kw, 14)) {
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
			slab(g, sx, by, sx + sw, by + rh, active);
			ink(g, (n + 1) + "", sx + 4, by + 5, n == 0 ? GOLD : DIM, active);
			String text = partText(part);
			if (text.isEmpty()) ink(g, n == 0 ? "Main spell" : "Added to it", sx + 14, by + 5, FAINT, active);
			else ink(g, fit(text, sw - 30), sx + 14, by + 5, part.book != null ? GOLD : STRONG, active);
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
			g.omni$text(font(), "add a part", sx + 24, addY + 3, DIM, false);
		}
		// the name, the cost and the craft button
		int by = py + ph - 62;
		inset(g, sx, by, sx + sw, by + 30);
		centered(g, "RITUAL", sx + sw / 2, by + 3, DIM);
		List<String> names = new ArrayList<>();
		boolean ready = rparts.size() >= 2 && ClientState.spellTypes.contains(ritualKind);
		for (RPart part : rparts) {
			if (part.empty()) ready = false;
			else names.add(partText(part).replace("\u2726 ", ""));
		}
		centered(g, fit(names.isEmpty() ? "…" : String.join(" · ", names), sw - 6), sx + sw / 2, by + 16, ACCENT);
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
			tooltip.add(Component.literal("Channelled for " + rparts.size() * 3 + " seconds. It takes a large share of one reserve and has a cooldown of minutes.").withStyle(net.minecraft.ChatFormatting.GRAY));
			tooltip.add(Component.literal("Each part after the first counts for less.").withStyle(net.minecraft.ChatFormatting.GRAY));
		}

		// the right column: what the part in hand is made of
		RPart part = rparts.get(rActive);
		int lx = rx0, lw = pgw, listTop = py + 82, bottom = py + ph - 15;
		String query = search.getValue().trim().toLowerCase();
		if (part.bookMode) {
			g.omni$text(font(), "Part " + (rActive + 1) + " · your book", lx, py + 51, GOLD, false);
			// the folders: the main list, the first few, and + for the rest
			List<String> folders = new ArrayList<>();
			folders.add(null);
			for (var f : ClientState.folders) folders.add(f.name);
			int fx = lx, fy = py + 64;
			int shown = Math.min(folders.size(), 2);
			for (int f = 0; f < shown; f++) {
				String name = folders.get(f);
				String label = name == null ? "Main" : name;
				int w = Math.min(54, font().width(label) + 8);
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
				listScroll = Math.max(0, Math.min(listScroll, folders.size() - rows));
				int at = 0;
				for (int f = listScroll; f < folders.size() && at < rows; f++, at++) {
					String name = folders.get(f);
					int cy = listTop + at * lh;
					boolean hover = over(lx + 2, cy - 1, lw - 4, lh);
					if (hover) inset(g, lx + 2, cy - 1, lx + lw - 2, cy + lh - 1);
					g.omni$text(font(), "▸ " + (name == null ? "Main" : name), lx + 4, cy, hover ? STRONG : TEXT, false);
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
				if (hover || chosen) slab(g, lx + 2, cy - 1, lx + lw - 2, cy + lh - 1, chosen);
				String kind = WordBank.spellType(spell.type) == null ? spell.type : WordBank.spellType(spell.type).name.replace(" Spells", "");
				ink(g, fit(spell.label(), lw - 70), lx + 4, cy, tierInk(spell.tier), chosen);
				ink(g, kind, lx + lw - 4 - font().width(kind), cy, DIM, chosen);
				if (hover) {
					tooltip = new ArrayList<>();
					tooltip.add(Component.literal(spell.label()));
					if (spell.shown() != null) for (String line : wrapPlain(spell.shown(), 220)) tooltip.add(Component.literal(line).withStyle(net.minecraft.ChatFormatting.GRAY));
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
			if (list.isEmpty()) centered(g, "No spells here.", lx + lw / 2, listTop + 30, DIM);
			return;
		}
		// words: a tab for each slot, showing what is chosen
		g.omni$text(font(), fit("Part " + (rActive + 1) + " · " + label(rSub), lw - 74), lx, py + 51, typeColor(rSub), false);
		int tw = lw / PART_SLOTS.length;
		for (int t = 0; t < PART_SLOTS.length; t++) {
			String type = PART_SLOTS[t];
			List<String> chosen = part.words.getOrDefault(type, List.of());
			int bx = lx + t * tw;
			boolean active = type.equals(rSub);
			slab(g, bx, py + 64, bx + tw - 2, py + 77, active);
			if (chosen.isEmpty()) {
				Icons.draw(g, type, bx + tw / 2 - 5, py + 66, active ? 0xFFFFFF : typeColor(type));
			} else {
				Word word = WordBank.word(chosen.get(0));
				String shown = fit(word == null ? "?" : word.spelling + (chosen.size() > 1 ? "+" : ""), tw - 6);
				ink(g, shown, bx + tw / 2 - 1 - font().width(shown) / 2, py + 67, typeColor(type), active);
			}
			if (over(bx, py + 64, tw - 2, 12)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(label(type)));
				for (String id : chosen) if (WordBank.word(id) != null) tooltip.add(Component.literal(WordBank.word(id).spelling + " — " + WordBank.word(id).english).withStyle(net.minecraft.ChatFormatting.GRAY));
				if (!chosen.isEmpty()) tooltip.add(Component.literal("Right-click to clear").withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
			}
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
			if (hover) inset(g, cx - 2, cy - 1, cx + cw - 4, cy + lh - 1);
			if (offset == 1 && n == 0) {
				g.omni$text(font(), "✦ Spellbook…", cx, cy, hover ? STRONG : GOLD, false);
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
			g.omni$text(font(), word.spelling, cx, cy, hover ? STRONG : typeColor(rSub), false);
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
		if (fits.isEmpty() && offset == 0) centered(g, query.isEmpty() ? "No " + rSub + " words left to use." : "No match.", lx + lw / 2, listTop + 30, DIM);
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
		g.omni$text(font(), "A NEW SPELL", lx0, py + 34, DIM, false);
		spellHead(g, spell, lx0, py + 48, pgw, pgw);
		int bw = (pgw - 4) / 2, by = py + ph - 36;
		button(g, lx0, by, bw, 18, "Save", true, true, () -> send("save", ""));
		button(g, lx0 + bw + 4, by, bw, 18, "Discard", true, false, () -> send("discard", ""));
		if (over(lx0 + bw + 4, by, bw, 18)) tooltip = List.of(Component.literal("Returns half the essence"));
		spellText(g, spell, rx0, py + 32, pgw, py + ph - 15);
	}

	/** Draws a spell's name, its tier line and any warnings. Returns the y below them. */
	private int spellHead(GuiGraphics g, Spell spell, int x, int y, int w, int nameW) {
		g.omni$text(font(), fit(spell.nickname == null || spell.nickname.isBlank() ? spell.name : spell.nickname + "  (" + spell.name + ")", nameW), x, y, tierInk(spell.tier), false);
		y += 13;
		String typeName = spell.isRitual() ? "Ritual · " + com.omnispell.spell.Ritual.kindName(com.omnispell.spell.Ritual.kind(spell))
				: WordBank.spellType(spell.type) == null ? spell.type : WordBank.spellType(spell.type).name.replace(" Spells", "");
		String line = "Tier " + spell.tier + " · " + typeName + (spell.school == null || spell.school.isBlank() || spell.isExploration() ? "" : " · " + spell.school);
		g.omni$text(font(), fit(line, w), x, y, DIM, false);
		y += 12;
		if (spell.forbidden()) {
			g.omni$text(font(), fit("Forbidden: each cast corrupts you.", w), x, y, VIOLET, false);
			y += 11;
		}
		if (spell.offline) {
			g.omni$text(font(), fit("Unstable: crafted without the Oracle.", w), x, y, GOLD, false);
			y += 11;
		}
		if (spell.legacy()) {
			g.omni$text(font(), fit("Legacy spell. It cannot be remade.", w), x, y, BAD, false);
			y += 11;
		}
		if (spell.fizzle) {
			g.omni$text(font(), fit("These words refuse each other.", w), x, y, BAD, false);
			y += 11;
		}
		return y;
	}

	/** Draws what a spell does, and the words it is made of, scrolled within the space given. */
	private void spellText(GuiGraphics g, Spell spell, int x, int y, int w, int maxY) {
		g.enableScissor(x - 2, y, x + w + 2, maxY);
		int ty = y + 2 - detailScroll * 10;
		ty = wrapped(g, spell.shown(), x, ty, w, TEXT);
		if (spell.effect != null && !spell.effect.isBlank()) ty = wrapped(g, spell.effect, x, ty + 4, w, 0xFF4A5A78);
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
		scrolled(g, ty + detailScroll * 10 - y, x + w + 4, y, maxY);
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
		inset(g, x + 16, y, x + w - 34, y + 12);
		centered(g, fit(title, w - 54), x + 16 + (w - 50) / 2, y + 2, viewing == null ? TEXT : GOLD);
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
			type();
		});
		if (over(x + w - 16, y, 16, 12)) tooltip = List.of(Component.literal("New folder"));
		int y2 = y + 14;
		if (viewing == null) return;
		com.omnispell.player.PlayerData.Folder folder = viewing;
		boolean archive = folder.name.equals("Archive"); // the Archive keeps its name and always stays
		button(g, x, y2, 76, 12, "Show in main", true, folder.shown, () -> send("folder_toggle", folder.name));
		if (over(x, y2, 76, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal(folder.shown ? "Its spells also show in the main list" : "Its spells show only here"));
		}
		button(g, x + 78, y2, 46, 12, "Rename", !archive, false, () -> {
			renaming = true;
			naming = "folder";
			search.setValue(folder.name);
			type();
		});
		button(g, x + 126, y2, w - 126, 12, "Delete", !archive, false, () -> {
			send("folder_delete", folder.name);
			viewFolder = null;
		});
		if (!archive && over(x + 126, y2, w - 126, 12)) tooltip = List.of(Component.literal("Its spells go back to the main list"));
	}

	/** The legacy spell whose Forget was clicked once: a second click forgets it for good. */
	private String confirmForget;

	private void spellbook(GuiGraphics g) {
		moveMenu = null;
		spellbookPage(g);
		if (moveMenu != null) moveMenu.run();
	}

	private long folderNamedAt = -1000;

	/** The name typed is given: to the spell, to the folder, or to a new folder. An empty one takes a spell's name away. */
	private void saveName() {
		String text = search.getValue().replace("|", " ");
		switch (naming) {
			case "new" -> send("folder_new", text);
			case "folder" -> {
				send("folder_rename", viewFolder + "|" + text);
				if (!text.isBlank()) {
					viewFolder = text.strip();
					folderNamedAt = ClientState.clientTick;
				}
			}
			default -> {
				if (selectedSpell != null) send("rename", selectedSpell + "|" + text);
			}
		}
		renaming = false;
		naming = "spell";
		search.setValue("");
	}

	private void spellbookPage(GuiGraphics g) {
		com.omnispell.player.PlayerData.Folder viewing = null;
		for (com.omnispell.player.PlayerData.Folder folder : ClientState.folders) if (folder.name.equalsIgnoreCase(viewFolder)) viewing = folder;
		if (viewing == null && ClientState.clientTick > folderNamedAt + 60) viewFolder = null; // a folder just renamed is on its way back from the server
		List<Spell> spells = new ArrayList<>();
		for (Spell spell : ClientState.spells) {
			com.omnispell.player.PlayerData.Folder home = null;
			for (com.omnispell.player.PlayerData.Folder folder : ClientState.folders) if (folder.name.equalsIgnoreCase(spell.folder)) home = folder;
			boolean inView = viewing == null ? (home == null || home.shown) : home == viewing;
			if (inView) spells.add(spell);
		}
		int lx = lx0, lw = pgw, top = py + 32, bottom = py + ph - 44, rh = 13;
		folderBar(g, lx, bottom + 1, lw, viewing);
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
			if (isSelected || over(lx, cy - 1, lw, rh)) slab(g, lx, cy - 1, lx + lw, cy + rh - 1, isSelected);
			if (isSelected) Icons.shadowed(g, Icons.of(spell), lx + 2, cy + 1, SpellLook.color(spell));
			else Icons.draw(g, Icons.of(spell), lx + 2, cy + 1, Icons.ink(SpellLook.color(spell)));
			ink(g, fit(spell.label(), lw - 20 - (spell.legacy() ? 6 : 0)), lx + 15, cy + 1, tierInk(spell.tier), isSelected);
			if (spell.legacy()) {
				// A small red dot: a legacy spell, made by the old Oracle. It cannot be remade.
				g.fill(lx + lw - 6, cy + 3, lx + lw - 3, cy + 6, BAD);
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

		int dx = rx0, dw = pgw;
		if (renaming) {
			place(rx0, py + 30, pgw - 40);
			button(g, rx0 + pgw - 36, py + 30, 36, 14, "Save", true, true, this::saveName);
		}
		ItemStack wand = minecraft.player == null ? ItemStack.EMPTY : WandItem.heldWand(minecraft.player);
		if (selected != null) {
			Spell shown = selected;
			if (!renaming) button(g, rx0 + pgw - 50, py + 30, 50, 14, "Rename", true, false, () -> {
				renaming = true;
				naming = "spell";
				search.setValue(shown.nickname == null ? "" : shown.nickname);
				type();
			});
			int by = py + ph - 31;
			spellText(g, shown, dx, spellHead(g, shown, dx, renaming ? top + 18 : top + 1, dw, renaming ? dw : dw - 54), dw, by - 4);
			if (!wand.isEmpty()) {
				for (int s = 0; s < WandItem.SLOTS; s++) {
					int slot = s;
					Spell there = WandItem.spell(wand, s);
					boolean here = there != null && there.id.equals(shown.id);
					button(g, dx + s * 17, by, 16, 15, String.valueOf(s + 1), true, here, () -> send("equip", slot + ":" + (here ? "" : shown.id)));
					if (over(dx + s * 17, by, 16, 15)) tooltip = List.of(Component.literal("Wand slot " + (s + 1) + (there == null ? "" : ": " + there.label())));
				}
			} else {
				g.omni$text(font(), "No wand in hand.", dx, by + 4, DIM, false);
			}
			// Move: where else the spell could go. With one choice it simply goes; with more, a list opens to pick from.
			List<String> places = new ArrayList<>();
			if (shown.folder != null) places.add("");
			for (com.omnispell.player.PlayerData.Folder folder : ClientState.folders) if (!folder.name.equalsIgnoreCase(shown.folder)) places.add(folder.name);
			int mx = dx + dw - 44 - 44, my = by;
			button(g, mx, my, 40, 15, "Move", !places.isEmpty(), moving, () -> {
				if (places.size() == 1) send("move", shown.id + "|" + places.get(0));
				else moving = !moving;
			});
			if (!moving && !places.isEmpty() && over(mx, my, 40, 15)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("Now in: " + (shown.folder == null ? "main list" : shown.folder)));
				tooltip.add(Component.literal(places.size() == 1 ? "Click to move to: " + (places.get(0).isEmpty() ? "main list" : places.get(0)) : "Click to choose where it goes").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
			if (moving) {
				moveMenu = () -> {
					int w = 90, h = 13, top2 = my - 2 - places.size() * h;
					g.fill(mx - 2, top2 - 2, mx + w + 2, my - 1, 0xFF858585);
					g.fill(mx - 1, top2 - 1, mx + w + 1, my - 2, PAGE);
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

	}

	// ------------------------------------------------------------------ wand

	/** One line of the options: what it is on the left, a button with its state on the right. Returns the next line's y. */
	private int option(GuiGraphics g, int y, String name, String state, boolean lit, Runnable flip, String... about) {
		g.omni$text(font(), name, rx0, y + 2, TEXT, false);
		button(g, rx0 + pgw - 40, y, 40, 12, state, true, lit, flip);
		if (about.length > 0 && over(rx0, y, pgw, 12)) {
			tooltip = new ArrayList<>();
			tooltip.add(Component.literal(about[0]));
			for (int i = 1; i < about.length; i++) tooltip.add(Component.literal(about[i]).withStyle(net.minecraft.ChatFormatting.GRAY));
		}
		return y + 13;
	}

	private static String onOff(boolean on) {
		return on ? "on" : "off";
	}

	/** The wand in hand with its five spells and their keys, and on the facing page your options and your costume. */
	private void wand(GuiGraphics g) {
		ItemStack wand = minecraft.player == null ? ItemStack.EMPTY : WandItem.heldWand(minecraft.player);
		int y = py + 30;
		inset(g, lx0, y, lx0 + 36, y + 36);
		if (wand.isEmpty()) {
			g.omni$text(font(), "No wand in hand.", lx0 + 42, y + 14, DIM, false);
		} else {
			g.pose().pushPose();
			g.pose().translate(lx0 + 2, y + 2, 0);
			g.pose().scale(2f, 2f, 1f);
			g.renderItem(wand, 0, 0);
			g.pose().popPose();
			if (over(lx0, y, 36, 36)) {
				tooltip = new ArrayList<>();
				tooltip.addAll(net.minecraft.client.gui.screens.Screen.getTooltipFromItem(minecraft, wand));
			}
			g.omni$text(font(), fit(wand.getHoverName().getString(), pgw - 42), lx0 + 42, y + 3, STRONG, false);
			g.omni$text(font(), fit(com.omnispell.item.WandParts.core(WandItem.core(wand)).label + " core", pgw - 42), lx0 + 42, y + 14, DIM, false);
			g.omni$text(font(), "up to " + ClientState.maxWords + " words", lx0 + 42, y + 25, DIM, false);
		}
		y += 41;
		int kw = 58;
		for (int s = 0; s < WandItem.SLOTS; s++) {
			int slot = s, ry = y + s * 18;
			Spell spell = wand.isEmpty() ? null : WandItem.spell(wand, s);
			boolean chosen = !wand.isEmpty() && s == WandItem.selected(wand);
			slab(g, lx0, ry, lx0 + pgw - kw - 3, ry + 16, chosen);
			ink(g, String.valueOf(s + 1), lx0 + 4, ry + 4, DIM, chosen);
			ink(g, spell == null ? "—" : fit(spell.label(), pgw - kw - 22), lx0 + 14, ry + 4, spell == null ? FAINT : tierInk(spell.tier), chosen);
			if (!wand.isEmpty()) hit(lx0, ry, pgw - kw - 3, 16, () -> send("select", String.valueOf(slot)), () -> send("equip", slot + ":"));
			if (spell != null && over(lx0, ry, pgw - kw - 3, 16)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal(spell.label()));
				tooltip.add(Component.literal("Click to select · Right-click to clear").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
			// The key for this slot: click, then press the key you want.
			boolean waiting = capturing == s;
			button(g, lx0 + pgw - kw, ry + 1, kw, 14, waiting ? "press a key" : OmnispellClient.CAST[s].getTranslatedKeyMessage().getString(), true, waiting, () -> capturing = waiting ? -1 : slot);
			if (!waiting && over(lx0 + pgw - kw, ry + 1, kw, 14)) {
				tooltip = new ArrayList<>();
				tooltip.add(Component.literal("Click, then press the key for spell " + (slot + 1)));
				tooltip.add(Component.literal("Escape cancels. Delete clears the key.").withStyle(net.minecraft.ChatFormatting.GRAY));
			}
		}

		ClientSettings settings = ClientSettings.get();
		int oy = py + 32;
		oy = option(g, oy, "Double-tap to cast", onOff(settings.doubleTap), settings.doubleTap, () -> {
			settings.doubleTap = !settings.doubleTap;
			ClientSettings.save();
		}, "On: the first press of a spell key shows the spell, the second casts it.", "Off: one press casts.");
		oy = option(g, oy, "Coordinates", onOff(settings.showCoords), settings.showCoords, () -> {
			settings.showCoords = !settings.showCoords;
			ClientSettings.save();
		});
		oy = option(g, oy, "Dark sight", settings.darkSight <= 0 ? "off" : settings.darkSight < 0.45f ? "low" : "high", settings.darkSight > 0, () -> {
			settings.darkSight = settings.darkSight <= 0 ? 0.3f : settings.darkSight < 0.45f ? 0.6f : 0f;
			ClientSettings.save();
		}, "How much you can see in the dark");
		oy = option(g, oy, "Wand sprint", onOff(ClientState.wandSprint), ClientState.wandSprint, () -> {
			ClientState.wandSprint = !ClientState.wandSprint;
			send("wand_sprint", ClientState.wandSprint ? "on" : "off");
		}, "On: sprinting with a wand in hand is a third faster and spends Phase mana.");
		// What a Dragon Egg wand can do, once you have one.
		if (ClientState.hasEggWand()) {
			oy = option(g, oy, "Egg waypoint", onOff(ClientState.waypointSummon), ClientState.waypointSummon, () -> {
			ClientState.waypointSummon = !ClientState.waypointSummon;
			send("waypoint_summon", ClientState.waypointSummon ? "on" : "off");
		}, "On: sneak and use a Dragon Egg wand on a block to summon a waypoint (" + (int) com.omnispell.waypoint.Summoning.COST + " Phase).");
			oy = option(g, oy, "Egg bite", onOff(settings.eggDig), settings.eggDig, () -> {
				settings.eggDig = !settings.eggDig;
				ClientSettings.save();
			}, "On: sneak and double-click with a Dragon Egg wand to bite through the plain blocks where you look (" + com.omnispell.spell.DragonEgg.DIG_COST + " Phase).",
					"Ores and special blocks stay. A sneaking click then waits a moment to see if a second follows.");
			oy = option(g, oy, "Egg blink", onOff(settings.eggBlink), settings.eggBlink, () -> {
				settings.eggBlink = !settings.eggBlink;
				ClientSettings.save();
			}, "On: right-click with a Dragon Egg wand to blink up to " + (int) com.omnispell.spell.DragonEgg.BLINK_REACH + " blocks where you look ("
					+ com.omnispell.spell.DragonEgg.BLINK_COST + " Phase, " + com.omnispell.spell.DragonEgg.BLINK_COOLDOWN / 20 + "s to recharge).",
					"Holding right-click still raises the ward.");
		}

		// The costume an amulet gives, part by part: a part switched off lies flat, and the armor worn there shows over it.
		String costume = minecraft.player == null ? null : com.omnispell.costume.Costumes.worn(minecraft.player);
		if (costume == null) return;
		int off = com.omnispell.costume.Costumes.off(minecraft.player);
		oy += 5;
		g.omni$text(font(), "COSTUME", rx0, oy, DIM, false);
		oy += 11;
		var character = com.omnispell.costume.Costumes.character(costume);
		boolean holds = character != null && character.blade() != null; // Exodus holds things as they are: nothing to switch
		String[] names = {costume.equals("savior_hooded") ? "Hood" : "Hair", "Head", "Chest and arms", "Legs", costume.equals("snapshot") ? "Spray can" : "Blade"};
		for (int i = 0; i < (holds ? names.length : names.length - 1); i++) {
			String part = com.omnispell.costume.Costumes.PARTS[i];
			boolean on = (off & 1 << i) == 0;
			oy = option(g, oy, names[i], onOff(on), on, () -> send("costume_part", part),
					i == 4 ? "Off: what you hold looks like itself." : i == 0 ? "Off: a helmet or hat shows here." : i == 1 ? "Off: flat." : "Off: flat, with your armor over it.");
		}
	}

	// ------------------------------------------------------------------ guide

	/** How far the guide's (or the lore's) list of sections is scrolled: it is longer than the page. */
	private static int sectionScroll;

	/** How many lines each paragraph takes, so those off the page need not be laid out. */
	private final Map<String, Integer> paragraphLines = new java.util.HashMap<>();
	private Map<String, List<String>> pages;
	private long pagesAt = -1000;
	private boolean pagesLore;

	/** The guide's or the lore's sections, put together once a second rather than every frame. */
	private Map<String, List<String>> pages(boolean lore) {
		if (pages == null || pagesLore != lore || ClientState.clientTick - pagesAt >= 20) {
			pages = lore ? Guide.lore() : Guide.withLedger(Guide.sections());
			pagesLore = lore;
			pagesAt = ClientState.clientTick;
		}
		return pages;
	}

	private void guide(GuiGraphics g, Map<String, List<String>> sections, boolean lore) {
		String current = lore ? loreSection : guideSection;
		int lx = lx0, top = py + 32, lw = pgw;
		int bottom = py + ph - 16;
		int rows = Math.max(1, (bottom - top) / 12);
		List<String> names = new ArrayList<>(sections.keySet());
		sectionScroll = Math.max(0, Math.min(sectionScroll, names.size() - rows));
		for (int i = 0; i < rows && sectionScroll + i < names.size(); i++) {
			String name = names.get(sectionScroll + i);
			int ry = top + i * 12;
			boolean on = name.equals(current), hover = over(lx, ry - 2, lw, 12);
			if (on || hover) slab(g, lx, ry - 2, lx + lw, ry + 10, on);
			ink(g, fit(name, lw - 8), lx + 4, ry, TEXT, on);
			hit(lx, ry - 2, lw, 12, () -> {
				if (lore) loreSection = name;
				else guideSection = name;
				detailScroll = 0;
			});
		}
		// more above or below: a mark, and the mouse wheel over the list moves it
		if (sectionScroll > 0) g.omni$text(font(), "▲", lx + lw - 8, top - 1, DIM, false);
		if (sectionScroll + rows < names.size()) g.omni$text(font(), "▼", lx + lw - 8, top + rows * 12 - 11, DIM, false);
		int dx = rx0, dw = pgw;
		List<String> paragraphs = sections.getOrDefault(current, List.of());
		g.enableScissor(dx - 2, top - 2, dx + dw + 2, bottom);
		int y = top - detailScroll * 10;
		for (String p : paragraphs) {
			if (p.startsWith(Guide.MARKED)) { // a line of the creative ledger
				y = wrapped(g, p.substring(1), dx, y, dw, BAD) + 3;
				continue;
			}
			boolean heading = p.equals(p.toUpperCase()) && p.length() < 24;
			int lines = paragraphLines.computeIfAbsent(p, t -> font().split(Component.literal(t), dw).size());
			if (y + lines * 10 < top || y > bottom) y += lines * 10; // off the page
			else y = wrapped(g, p, dx, y, dw, heading ? ACCENT : TEXT);
			y += heading ? 3 : 5;
		}
		g.disableScissor();
		scrolled(g, y + detailScroll * 10 - top, dx + dw + 4, top, bottom);
	}

	// ------------------------------------------------------------------ bosses

	private void bosses(GuiGraphics g) {
		int x = lx0, w = pgw, y = py + 32;

		// Razza stands apart, at the top of the left page; the great foes under him.
		boolean razza = ClientState.bosses.contains("razza");
		inset(g, x, y, x + w, y + 30);
		g.omni$outline(x, y, w, 30, razza ? GOLD : VIOLET);
		g.omni$text(font(), razza ? "✔" : "?", x + 6, y + 11, razza ? GOLD : VIOLET, false);
		g.omni$text(font(), "Razza, the Unbound", x + 20, y + 5, razza ? GOLD : VIOLET, false);
		g.omni$text(font(), fit(razza ? "The seals are broken." : ClientState.bosses.contains("ender_dragon")
				? "Take a wand to the dragon's egg." : "Not until the dragon falls.", w - 26), x + 20, y + 17, DIM, false);
		y += 40;

		g.omni$text(font(), "GREAT FOES", x, y, DIM, false);
		y += 12;
		String[][] known = {
				{"wither", "The Wither", "Guards a word of ruin."},
				{"warden", "The Warden", "Guards a word of the unseen."},
				{"ender_dragon", "The Ender Dragon", "Guards one of the rarest."},
		};
		for (String[] foe : known) {
			boolean done = ClientState.bosses.contains(foe[0]);
			inset(g, x, y, x + w, y + 21);
			if (done) g.omni$text(font(), "✔", x + 5, y + 6, GOOD, false);
			int tx = done ? x + 16 : x + 6;
			g.omni$text(font(), foe[1], tx, y + 2, done ? STRONG : TEXT, false);
			g.omni$text(font(), fit(foe[2], w - 10), tx, y + 11, DIM, false);
			y += 23;
		}

		// The lairs, down the right page
		x = rx0;
		int top = py + 32, bottom = py + ph - 15;
		g.omni$text(font(), "LAIRS", x, top, DIM, false);
		g.enableScissor(x - 2, top + 11, x + w + 2, bottom);
		y = top + 12 - detailScroll * 10;
		for (com.omnispell.boss.BossDef def : com.omnispell.boss.BossDef.ALL.values()) {
			if (def.tier >= 7) continue;
			boolean done = ClientState.bosses.contains(def.id);
			inset(g, x, y, x + w, y + 21);
			if (done) g.omni$text(font(), "✔", x + 5, y + 6, GOOD, false);
			int tx = done ? x + 16 : x + 6;
			g.omni$text(font(), fit(done ? def.name : "Unknown", w - 20), tx, y + 2, done ? STRONG : DIM, false);
			g.omni$text(font(), fit(com.omnispell.boss.BossDef.TIER_NAMES[def.tier] + " door" + (done ? " · " + def.lesson : ""), w - 20), tx, y + 11, done ? DIM : FAINT, false);
			y += 23;
		}
		g.disableScissor();
		scrolled(g, y + detailScroll * 10 - top - 11, x + w + 4, top + 11, bottom);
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
		boolean typing = search.visible && search.isFocused();
		if (typing && renaming && (keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_ENTER || keyCode == org.lwjgl.glfw.GLFW.GLFW_KEY_KP_ENTER)) {
			saveName();
			return true;
		}
		if (!typing && (OmnispellClient.BOOK.matches(keyCode, scanCode) || minecraft.options.keyInventory.matches(keyCode, scanCode))) {
			onClose();
			return true;
		}
		return super.keyPressed(keyCode, scanCode, modifiers);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (capturing >= 0 && button >= 2) { // a spell can sit on a mouse button too
			OmnispellClient.CAST[capturing].setKey(com.mojang.blaze3d.platform.InputConstants.Type.MOUSE.getOrCreate(button));
			net.minecraft.client.KeyMapping.resetMapping();
			minecraft.options.save();
			capturing = -1;
			return true;
		}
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
		capturing = -1;
		if (!renaming) {
			search.setFocused(false);
			setFocused(null);
		}
		moving = false; // a click anywhere else closes the Move list
		return false;
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		int step = scrollY > 0 ? -1 : 1;
		if ((tab == 3 || tab == 4) && x < px + pw / 2) { // the list of guide or lore sections
			sectionScroll = Math.max(0, sectionScroll + step);
			return true;
		}
		boolean overList = tab == 0 || (tab == 1 && x >= px + pw / 2) || (tab == 2 && x < px + pw / 2);
		if (overList) listScroll = Math.max(0, listScroll + step);
		else detailScroll = Math.max(0, Math.min(detailMax, detailScroll + step * 3));
		return true;
	}
}
