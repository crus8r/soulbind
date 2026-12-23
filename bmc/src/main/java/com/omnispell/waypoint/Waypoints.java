package com.omnispell.waypoint;

import com.google.gson.reflect.TypeToken;
import com.omnispell.Omnispell;
import com.omnispell.data.WordBank;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Every waypoint pair in the world: its colour, its name and where its (up to
 * two) ends stand. Saved with the overworld.
 *
 * <p>Pairs of one colour are sets of it, A, B and on in the order they took it, and make one loop: each use of any
 * of them goes on to the next.
 */
public final class Waypoints {
	public static final String[] COLOR_NAMES = {
			"Red", "Orange", "Amber", "Yellow", "Lime", "Green", "Emerald", "Teal", "Cyan", "Sky",
			"Blue", "Indigo", "Violet", "Purple", "Magenta", "Pink", "Rose", "White", "Silver", "Black"};
	public static final int[] COLORS = {
			0xE03C3C, 0xF08030, 0xF0A830, 0xF0D840, 0xA8E040, 0x48C048, 0x30C890, 0x30B0A8, 0x40D0E0, 0x60B0F0,
			0x4070E8, 0x5848D8, 0x8858E8, 0xA848D0, 0xD848C8, 0xF078B8, 0xF05078, 0xF0F0F0, 0xA0A8B0, 0x303038};

	public static final class End {
		public String dimension;
		public int x, y, z;

		public BlockPos pos() {
			return new BlockPos(x, y, z);
		}

		public boolean is(ServerLevel level, BlockPos pos) {
			return level.dimension().location().toString().equals(dimension) && pos.getX() == x && pos.getY() == y && pos.getZ() == z;
		}
	}

	public static final class Pair {
		public int color;
		public String name = "";
		/** When it took its colour, counted up over the whole world: the earliest is set A. 0 in older worlds. */
		public long since;
		public List<End> ends = new ArrayList<>();
	}

	private static final AttachmentType<String> SAVED = AttachmentRegistry.create(
			Omnispell.id("waypoints"), builder -> builder.persistent(com.omnispell.compat.LongText.CODEC));

	private static Map<String, Pair> pairs;
	private static MinecraftServer loadedFor;

	private Waypoints() {
	}

	public static void register() {
		// Touching the class registers the attachment.
	}

	private static Map<String, Pair> all(MinecraftServer server) {
		if (pairs == null || loadedFor != server) {
			loadedFor = server;
			pairs = null;
			String json = server.overworld().getAttached(SAVED);
			if (json != null && !json.isEmpty()) {
				try {
					pairs = WordBank.GSON.fromJson(json, new TypeToken<HashMap<String, Pair>>() { }.getType());
				} catch (Exception e) {
					Omnispell.LOG.error("Could not read the saved waypoints; starting with none", e);
				}
			}
			if (pairs == null) pairs = new HashMap<>();
		}
		return pairs;
	}

	private static void save(MinecraftServer server) {
		server.overworld().setAttached(SAVED, WordBank.GSON.toJson(all(server)));
	}

	public static void unload() {
		pairs = null;
		loadedFor = null;
	}

	/** Every pair, by id. */
	public static Map<String, Pair> pairs(MinecraftServer server) {
		return all(server);
	}

	public static Pair pair(MinecraftServer server, String pairId) {
		return all(server).get(pairId);
	}

	/** The pair that has an end at this spot, or null. */
	public static String pairAt(ServerLevel level, BlockPos pos) {
		for (Map.Entry<String, Pair> e : all(level.getServer()).entrySet()) {
			for (End end : e.getValue().ends) {
				if (end.is(level, pos)) return e.getKey();
			}
		}
		return null;
	}

	/** The pairs of this colour that stand somewhere, in the order they took it: set A, set B... */
	public static List<Map.Entry<String, Pair>> sets(MinecraftServer server, int color) {
		List<Map.Entry<String, Pair>> out = new ArrayList<>();
		for (Map.Entry<String, Pair> e : all(server).entrySet()) {
			if (Math.floorMod(e.getValue().color, COLORS.length) == color && !e.getValue().ends.isEmpty()) out.add(e);
		}
		out.sort(java.util.Comparator.<Map.Entry<String, Pair>>comparingLong(e -> e.getValue().since).thenComparing(Map.Entry::getKey));
		return out;
	}

	/** The letter of the set at this place among those of its colour. */
	public static String letter(int index) {
		return index < 26 ? String.valueOf((char) ('A' + index)) : String.valueOf(index + 1);
	}

	/** "Red", or "Red B" where the colour has more than one set. */
	public static String label(MinecraftServer server, String pairId) {
		Pair pair = pair(server, pairId);
		int color = Math.floorMod(pair.color, COLORS.length);
		List<Map.Entry<String, Pair>> sets = sets(server, color);
		for (int i = 0; sets.size() > 1 && i < sets.size(); i++) {
			if (sets.get(i).getKey().equals(pairId)) return COLOR_NAMES[color] + " " + letter(i);
		}
		return COLOR_NAMES[color];
	}

	/** One place to travel to, and the pair it belongs to. */
	public record Stop(String pairId, End end) {
	}

	/** The rest of the loop from this spot, the next stop first: its partner, then the other sets of the colour. */
	public static List<Stop> onward(ServerLevel level, BlockPos pos) {
		String id = pairAt(level, pos);
		if (id == null) return List.of();
		List<Stop> loop = new ArrayList<>();
		int here = -1;
		for (Map.Entry<String, Pair> e : sets(level.getServer(), Math.floorMod(pair(level.getServer(), id).color, COLORS.length))) {
			for (End end : e.getValue().ends) {
				if (end.is(level, pos)) here = loop.size();
				loop.add(new Stop(e.getKey(), end));
			}
		}
		List<Stop> out = new ArrayList<>(loop.subList(here + 1, loop.size()));
		out.addAll(loop.subList(0, Math.max(0, here)));
		return out;
	}

	/** For each colour, the names ("" for none) of the other pairs that have it. */
	public static List<List<String>> taken(MinecraftServer server, String pairId) {
		List<List<String>> out = new ArrayList<>();
		for (int i = 0; i < COLORS.length; i++) {
			List<String> names = new ArrayList<>();
			for (Map.Entry<String, Pair> e : sets(server, i)) if (!e.getKey().equals(pairId)) names.add(e.getValue().name);
			out.add(names);
		}
		return out;
	}

	/** A colour for a fresh pair, kept for it: the first from {@code from} on that no pair has, or {@code from} if all are taken. */
	public static int claim(MinecraftServer server, String pairId, int from) {
		int color = from;
		search:
		for (int i = 0; i < COLORS.length; i++) {
			int c = (from + i) % COLORS.length;
			for (Pair other : all(server).values()) if (Math.floorMod(other.color, COLORS.length) == c) continue search;
			color = c;
			break;
		}
		Pair pair = new Pair();
		pair.color = color;
		all(server).put(pairId, pair);
		save(server);
		return color;
	}

	private static long nextSince(MinecraftServer server) {
		long most = 0;
		for (Pair pair : all(server).values()) most = Math.max(most, pair.since);
		return most + 1;
	}

	/** Records a placed waypoint. Returns false if both ends of the pair already stand somewhere. */
	public static boolean place(ServerLevel level, BlockPos pos, String pairId, int color, String name) {
		Map<String, Pair> map = all(level.getServer());
		Pair pair = map.computeIfAbsent(pairId, k -> new Pair());
		if (pair.ends.size() >= 2) return false;
		if (pair.ends.isEmpty()) {
			pair.color = color;
			pair.name = name == null ? "" : name;
			pair.since = nextSince(level.getServer());
		}
		End end = new End();
		end.dimension = level.dimension().location().toString();
		end.x = pos.getX();
		end.y = pos.getY();
		end.z = pos.getZ();
		pair.ends.add(end);
		save(level.getServer());
		return true;
	}

	public static void remove(ServerLevel level, BlockPos pos) {
		Map<String, Pair> map = all(level.getServer());
		String id = pairAt(level, pos);
		if (id == null) return;
		Pair pair = map.get(id);
		pair.ends.removeIf(end -> end.is(level, pos));
		// The pair itself is kept while either end still exists as an item or a block,
		// so its colour and name survive being picked up.
		save(level.getServer());
	}

	/** The other end of the pair, or null if it has not been placed. */
	public static End partner(ServerLevel level, BlockPos pos) {
		String id = pairAt(level, pos);
		if (id == null) return null;
		for (End end : all(level.getServer()).get(id).ends) {
			if (!end.is(level, pos)) return end;
		}
		return null;
	}

	public static ServerLevel levelOf(MinecraftServer server, End end) {
		ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(end.dimension));
		return server.getLevel(key);
	}

	/** Renames and recolours a pair, and repaints whichever of its ends are placed. */
	public static void edit(MinecraftServer server, String pairId, String name, int color) {
		Pair pair = all(server).get(pairId);
		if (pair == null) return;
		pair.name = name == null ? "" : name.strip();
		if (pair.name.length() > 32) pair.name = pair.name.substring(0, 32);
		int wanted = Math.floorMod(color, COLORS.length);
		if (wanted != Math.floorMod(pair.color, COLORS.length)) pair.since = nextSince(server); // the newest of its new colour
		pair.color = wanted;
		for (End end : pair.ends) {
			ServerLevel level = levelOf(server, end);
			if (level == null) continue;
			BlockPos pos = end.pos();
			if (level.getBlockState(pos).getBlock() instanceof WaypointBlock) {
				level.setBlockAndUpdate(pos, level.getBlockState(pos).setValue(WaypointBlock.COLOR, pair.color));
			}
		}
		save(server);
	}
}
