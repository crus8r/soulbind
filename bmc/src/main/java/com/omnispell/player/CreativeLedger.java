package com.omnispell.player;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.tree.CommandNode;
import com.omnispell.Omnispell;
import com.omnispell.net.OmniNet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The creative ledger: every time anyone in this world switches to creative or spectator mode, takes things from the
 * creative menu, or runs a command only an operator may run, it is written down for good. The book shows the ledger to
 * everyone as soon as there is anything in it; until then the page does not exist. Nothing in the game can clear it.
 */
public final class CreativeLedger {
	private CreativeLedger() {
	}

	/** One line of the ledger. Items are a tally (item id, with "*" when enchanted, to count) for "items" lines. */
	public static final class Entry {
		public long t;           // when, in milliseconds since 1970
		public long day;         // the world's day
		public String who = "";
		public String kind = ""; // creative, spectator, survival, items, command
		public String text = "";
		public int times = 1;    // a command run again and again in a row is one line
		public Map<String, Integer> items;
	}

	private static final Gson GSON = new GsonBuilder().create();
	private static final int MAX_ENTRIES = 600;
	/** Commands that are no cheat, though an operator may be needed to run them. */
	private static final Set<String> HARMLESS = Set.of("spark", "help", "list", "me", "msg", "tell", "w", "teammsg", "tm", "trigger",
			"kick", "ban", "ban-ip", "banlist", "pardon", "pardon-ip", "whitelist", "op", "deop", "save-all", "save-on", "save-off",
			"stop", "debug", "perf", "jfr", "publish", "reload", "transfer", "spellbook");

	private static final List<Entry> ENTRIES = new ArrayList<>();
	private static final Map<UUID, GameType> LAST_MODE = new HashMap<>();
	/** While in creative: what a player has lifted out of their own slots, so putting it back down is not counted as new. */
	private static final Map<UUID, Map<String, Integer>> LIFTED = new HashMap<>();
	/** While in creative: the ledger line that tallies what this stretch of creative has taken. */
	private static final Map<UUID, Entry> TAKING = new HashMap<>();
	private static Path file;
	private static MinecraftServer server;

	public static List<Entry> entries() {
		return ENTRIES;
	}

	// ------------------------------------------------------------------ life

	public static void started(MinecraftServer s) {
		server = s;
		ENTRIES.clear();
		LAST_MODE.clear();
		LIFTED.clear();
		TAKING.clear();
		file = s.getWorldPath(LevelResource.ROOT).resolve("omnispell").resolve("creative_ledger.json");
		try {
			if (Files.exists(file)) {
				List<Entry> read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), new TypeToken<List<Entry>>() {
				}.getType());
				if (read != null) ENTRIES.addAll(read);
			}
		} catch (Exception e) {
			Omnispell.LOG.error("Could not read the creative ledger", e);
		}
	}

	public static void stopped() {
		save();
		server = null;
		file = null;
	}

	/** Twice a second: who has changed game mode. */
	public static void tick(MinecraftServer s) {
		if (s.getTickCount() % 10 != 0) return;
		for (ServerPlayer player : s.getPlayerList().getPlayers()) {
			GameType now = player.gameMode.getGameModeForPlayer();
			GameType before = LAST_MODE.put(player.getUUID(), now);
			if (now == before) continue;
			boolean cheating = now == GameType.CREATIVE || now == GameType.SPECTATOR;
			boolean wasCheating = before == GameType.CREATIVE || before == GameType.SPECTATOR;
			if (cheating) {
				add(player, now == GameType.CREATIVE ? "creative" : "spectator",
						(before == null ? "was in " : "switched to ") + (now == GameType.CREATIVE ? "creative" : "spectator") + " mode.");
			} else if (wasCheating) {
				add(player, "survival", "went back to " + now.getName() + " mode.");
			}
			if (now != GameType.CREATIVE) {
				LIFTED.remove(player.getUUID());
				TAKING.remove(player.getUUID());
			}
		}
	}

	public static void left(ServerPlayer player) {
		LAST_MODE.remove(player.getUUID());
		LIFTED.remove(player.getUUID());
		TAKING.remove(player.getUUID());
	}

	// ------------------------------------------------------------------ the creative menu

	/**
	 * The creative menu has set a slot of the player's inventory (or thrown a stack out, slot -1). Whatever was in the
	 * slot before is "lifted"; what goes in is taken first from what was lifted and only the rest counted as new.
	 */
	public static void creativeSlot(ServerPlayer player, ItemStack before, ItemStack after, boolean thrown) {
		if (!player.hasInfiniteMaterials()) return;
		if (thrown) {
			moved(player, after, after.getCount());
			return;
		}
		if (!before.isEmpty() && !after.isEmpty() && ItemStack.isSameItemSameComponents(before, after)) {
			int diff = after.getCount() - before.getCount();
			moved(player, after, diff);
			return;
		}
		if (!before.isEmpty()) moved(player, before, -before.getCount());
		if (!after.isEmpty()) moved(player, after, after.getCount());
	}

	/** Creative pick-block made a stack out of nothing. */
	public static void picked(ServerPlayer player, ItemStack stack) {
		if (player.hasInfiniteMaterials() && !stack.isEmpty()) moved(player, stack, stack.getCount());
	}

	private static String key(ItemStack stack) {
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		boolean special = stack.isEnchanted() || stack.has(net.minecraft.core.component.DataComponents.STORED_ENCHANTMENTS);
		return special ? id + "*" : id;
	}

	/** What each player's inventory has gained and lost this tick: moving a stack fills one slot before it empties the other. */
	private static final Map<UUID, Map<String, Integer>> MOVED = new HashMap<>();

	private static void moved(ServerPlayer player, ItemStack stack, int count) {
		MOVED.computeIfAbsent(player.getUUID(), u -> new LinkedHashMap<>()).merge(key(stack), count, Integer::sum);
	}

	/** Every tick: only what the inventory gained on the whole is counted. */
	public static void settle(net.minecraft.server.MinecraftServer server) {
		if (MOVED.isEmpty()) return;
		Map<UUID, Map<String, Integer>> all = new HashMap<>(MOVED);
		MOVED.clear();
		all.forEach((id, changes) -> {
			ServerPlayer player = server.getPlayerList().getPlayer(id);
			if (player == null) return;
			changes.forEach((key, net) -> {
				if (net > 0) gained(player, key, net);
				else if (net < 0) LIFTED.computeIfAbsent(id, u -> new HashMap<>()).merge(key, -net, Integer::sum);
			});
		});
	}

	private static void gained(ServerPlayer player, String key, int count) {
		Map<String, Integer> lifted = LIFTED.computeIfAbsent(player.getUUID(), u -> new HashMap<>());
		int back = Math.min(count, lifted.getOrDefault(key, 0));
		if (back > 0) lifted.merge(key, -back, Integer::sum);
		int fresh = count - back;
		if (fresh <= 0) return;
		Entry taking = TAKING.get(player.getUUID());
		if (taking == null || !ENTRIES.contains(taking)) {
			taking = add(player, "items", "took from the creative menu:");
			taking.items = new LinkedHashMap<>();
			TAKING.put(player.getUUID(), taking);
		}
		taking.items.merge(key, fresh, Integer::sum);
		changed();
	}

	// ------------------------------------------------------------------ commands

	/** A command is about to run. If only an operator could run it, and it is more than housekeeping, it goes in the ledger. */
	public static void command(CommandSourceStack source, String command) {
		if (!source.isPlayer() || server == null) return;
		String text = command.startsWith("/") ? command.substring(1) : command;
		String root = text.split(" ", 2)[0].toLowerCase(java.util.Locale.ROOT);
		if (root.isEmpty() || HARMLESS.contains(root)) return;
		CommandNode<CommandSourceStack> node = server.getCommands().getDispatcher().getRoot().getChild(root);
		if (node == null || !node.canUse(source)) return; // not a command, or not allowed: nothing happens
		if (node.canUse(source.withPermission(0))) return; // anyone may run it
		ServerPlayer player = source.getPlayer();
		String line = "ran /" + (text.length() > 140 ? text.substring(0, 140) + "…" : text);
		Entry last = ENTRIES.isEmpty() ? null : ENTRIES.get(ENTRIES.size() - 1);
		if (last != null && "command".equals(last.kind) && last.who.equals(player.getName().getString()) && last.text.equals(line)) {
			last.times++;
			last.t = System.currentTimeMillis();
			changed();
			return;
		}
		add(player, "command", line);
	}

	// ------------------------------------------------------------------ keeping it

	private static Entry add(ServerPlayer player, String kind, String text) {
		Entry e = new Entry();
		e.t = System.currentTimeMillis();
		e.day = player.level().omni$getOverworldClockTime() / 24000L;
		e.who = player.getName().getString();
		e.kind = kind;
		e.text = text;
		ENTRIES.add(e);
		// a very long ledger keeps its first lines (when it all began) and its latest
		if (ENTRIES.size() > MAX_ENTRIES) ENTRIES.remove(20);
		changed();
		return e;
	}

	private static void changed() {
		save();
		if (server != null) for (ServerPlayer p : server.getPlayerList().getPlayers()) sendTo(p);
	}

	private static void save() {
		if (file == null) return;
		try {
			Files.createDirectories(file.getParent());
			Path tmp = file.resolveSibling("creative_ledger.tmp");
			Files.writeString(tmp, GSON.toJson(ENTRIES), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Omnispell.LOG.error("Could not write the creative ledger", e);
		}
	}

	public static void sendTo(ServerPlayer player) {
		if (ServerPlayNetworking.canSend(player, OmniNet.Ledger.TYPE)) ServerPlayNetworking.send(player, new OmniNet.Ledger(GSON.toJson(ENTRIES)));
	}
}
