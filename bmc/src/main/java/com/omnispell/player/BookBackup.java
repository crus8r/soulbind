package com.omnispell.player;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.omnispell.Omnispell;
import com.omnispell.data.WordBank;
import com.omnispell.spell.Spell;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A spellbook's own backup, kept apart from the player's save in the world folder (omnispell/spellbooks): every
 * spell the player has ever kept, their words, kinds, bosses and folders, and which spells they chose to forget.
 * Nothing is ever dropped from it but what the player forgets. If a book is ever found with spells missing (a save
 * that could not be read and was started afresh, or any other mishap), they are put back from here, and the restore
 * command draws on it as well.
 */
public final class BookBackup {
	private BookBackup() {
	}

	private static final class Kept {
		String name;
		final Map<String, JsonElement> spells = new LinkedHashMap<>();
		final Set<String> words = new LinkedHashSet<>();
		final Set<String> spellTypes = new LinkedHashSet<>();
		final Set<String> bosses = new LinkedHashSet<>();
		final Map<String, Boolean> folders = new LinkedHashMap<>();
		final Set<String> forgotten = new LinkedHashSet<>();
		int lastSum;      // what was last written, so an unchanged book is not written again
		int lastSeen;     // a quick fingerprint of the book last looked at, so most saves cost nothing
	}

	private static final Map<UUID, Kept> CACHE = new HashMap<>();

	private static Path dir(MinecraftServer server) {
		return server.getWorldPath(LevelResource.ROOT).resolve("omnispell").resolve("spellbooks");
	}

	private static Path file(MinecraftServer server, UUID id) {
		return dir(server).resolve(id + ".json");
	}

	private static Kept load(MinecraftServer server, UUID id) {
		Kept kept = CACHE.get(id);
		if (kept != null) return kept;
		kept = new Kept();
		Path file = file(server, id);
		try {
			if (Files.exists(file)) {
				JsonObject json = WordBank.GSON.fromJson(Files.readString(file), JsonObject.class);
				if (json != null) {
					kept.name = json.has("name") ? json.get("name").getAsString() : null;
					if (json.get("spells") instanceof JsonArray spells) for (JsonElement s : spells) {
						if (s.isJsonObject() && s.getAsJsonObject().has("id")) kept.spells.put(s.getAsJsonObject().get("id").getAsString(), s);
					}
					strings(json, "words", kept.words);
					strings(json, "spellTypes", kept.spellTypes);
					strings(json, "bosses", kept.bosses);
					strings(json, "forgotten", kept.forgotten);
					if (json.get("folders") instanceof JsonObject folders) for (var e : folders.entrySet()) kept.folders.put(e.getKey(), e.getValue().getAsBoolean());
				}
			}
		} catch (Exception e) {
			Omnispell.LOG.error("Could not read the spellbook backup {}; it is left as it is and a new one begun beside it", file, e);
			try {
				Files.copy(file, file.resolveSibling(id + "-unreadable-" + System.currentTimeMillis() + ".json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (Exception ignored) {
			}
		}
		CACHE.put(id, kept);
		return kept;
	}

	private static void strings(JsonObject json, String key, Set<String> into) {
		if (json.get(key) instanceof JsonArray array) for (JsonElement e : array) if (e.isJsonPrimitive()) into.add(e.getAsString());
	}

	/** Called whenever a book is saved: whatever it now holds joins the backup, and the backup is written if it grew or changed. */
	public static void remember(ServerPlayer player, PlayerData data) {
		MinecraftServer server = player.level().getServer();
		if (server == null) return;
		try {
			Kept kept = load(server, player.getUUID());
			int seen = java.util.Objects.hash(data.words.size(), data.spellTypes.size(), data.bosses.size(), data.folders.size());
			for (Spell spell : data.spells) if (spell != null) seen = seen * 31 + java.util.Objects.hash(spell.id, spell.nickname, spell.folder, spell.description);
			for (PlayerData.Folder f : data.folders) seen = seen * 31 + java.util.Objects.hash(f.name, f.shown);
			if (seen == kept.lastSeen) return;
			kept.lastSeen = seen;
			kept.name = player.getName().getString();
			for (Spell spell : data.spells) {
				if (spell == null || spell.id == null) continue;
				kept.spells.put(spell.id, WordBank.GSON.toJsonTree(spell)); // its latest form: renamed, moved to a folder...
				kept.forgotten.remove(spell.id); // crafted again after being forgotten
			}
			kept.words.addAll(data.words);
			kept.spellTypes.addAll(data.spellTypes);
			kept.bosses.addAll(data.bosses);
			for (PlayerData.Folder f : data.folders) kept.folders.put(f.name, f.shown);
			int sum = (kept.spells.toString() + kept.words + kept.spellTypes + kept.bosses + kept.folders + kept.forgotten).hashCode();
			if (sum == kept.lastSum) return;
			kept.lastSum = sum;
			write(server, player.getUUID(), kept);
		} catch (Exception e) {
			Omnispell.LOG.error("Could not back up the spellbook of {}", player.getName().getString(), e);
		}
	}

	/** Did the player forget this spell on purpose? */
	static boolean wasForgotten(ServerPlayer player, String spellId) {
		MinecraftServer server = player.level().getServer();
		return server != null && load(server, player.getUUID()).forgotten.contains(spellId);
	}

	/** The player chose to forget this spell: it leaves the backup too, and is not put back. */
	public static void forgotten(ServerPlayer player, String spellId) {
		MinecraftServer server = player.level().getServer();
		if (server == null) return;
		Kept kept = load(server, player.getUUID());
		kept.spells.remove(spellId);
		kept.forgotten.add(spellId);
		kept.lastSum = 0;
		kept.lastSeen = 0;
		write(server, player.getUUID(), kept);
	}

	/** An operator's reset: the backup is cleared too, so nothing comes back that was meant to go. */
	public static void cleared(ServerPlayer player) {
		MinecraftServer server = player.level().getServer();
		if (server == null) return;
		Kept kept = load(server, player.getUUID());
		for (String id : kept.spells.keySet()) kept.forgotten.add(id);
		kept.spells.clear();
		kept.words.clear();
		kept.spellTypes.clear();
		kept.bosses.clear();
		kept.folders.clear();
		kept.lastSum = 0;
		kept.lastSeen = 0;
		write(server, player.getUUID(), kept);
	}

	private static void write(MinecraftServer server, UUID id, Kept kept) {
		try {
			Path file = file(server, id);
			Files.createDirectories(file.getParent());
			JsonObject json = new JsonObject();
			json.addProperty("name", kept.name);
			json.addProperty("saved", System.currentTimeMillis());
			JsonArray spells = new JsonArray();
			kept.spells.values().forEach(spells::add);
			json.add("spells", spells);
			json.add("words", WordBank.GSON.toJsonTree(kept.words));
			json.add("spellTypes", WordBank.GSON.toJsonTree(kept.spellTypes));
			json.add("bosses", WordBank.GSON.toJsonTree(kept.bosses));
			json.add("forgotten", WordBank.GSON.toJsonTree(kept.forgotten));
			JsonObject folders = new JsonObject();
			kept.folders.forEach(folders::addProperty);
			json.add("folders", folders);
			Path temp = file.resolveSibling(id + ".json.tmp");
			Files.writeString(temp, WordBank.GSON.toJson(json));
			Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
		} catch (Exception e) {
			Omnispell.LOG.error("Could not write the spellbook backup for {}", kept.name, e);
		}
	}

	/** What healing put back, for telling the player. */
	public record Healed(int spells, int words) {
		public boolean any() {
			return spells > 0 || words > 0;
		}
	}

	/**
	 * Puts back into a book whatever its backup holds that the book has lost: spells (unless forgotten, or legacy spells
	 * retired), words, kinds, bosses and folders. Nothing the book holds is changed.
	 */
	public static Healed heal(ServerPlayer player, PlayerData data) {
		MinecraftServer server = player.level().getServer();
		if (server == null) return new Healed(0, 0);
		Kept kept = load(server, player.getUUID());
		Set<String> have = new java.util.HashSet<>();
		for (Spell s : data.spells) if (s != null && s.id != null) have.add(s.id);
		int spells = 0, words = 0;
		for (Map.Entry<String, JsonElement> e : kept.spells.entrySet()) {
			if (have.contains(e.getKey()) || kept.forgotten.contains(e.getKey()) || data.retired.contains(e.getKey())) continue;
			try {
				Spell spell = WordBank.GSON.fromJson(e.getValue(), Spell.class);
				if (spell == null || spell.id == null) continue;
				data.spells.add(spell);
				have.add(spell.id);
				spells++;
			} catch (Exception ex) {
				Omnispell.LOG.warn("A backed-up spell {} could not be read", e.getKey(), ex);
			}
		}
		for (String w : kept.words) if (!data.dropped.contains(w) && data.words.add(w)) words++;
		data.spellTypes.addAll(kept.spellTypes);
		data.bosses.addAll(kept.bosses);
		for (Map.Entry<String, Boolean> f : kept.folders.entrySet()) if (data.folder(f.getKey()) == null) data.folders.add(new PlayerData.Folder(f.getKey(), f.getValue()));
		return new Healed(spells, words);
	}

	/** A save that could not be read is written out whole, beside the backups, every time: none is ever lost. */
	public static void keepUnreadable(ServerPlayer player, String json) {
		MinecraftServer server = player.level().getServer();
		if (server == null) return;
		try {
			Path out = dir(server).resolve(player.getUUID() + "-unreadable-" + System.currentTimeMillis() + ".json");
			Files.createDirectories(out.getParent());
			Files.writeString(out, json);
		} catch (Exception e) {
			Omnispell.LOG.error("Could not keep the unreadable save of {}", player.getName().getString(), e);
		}
	}

	public static void forgetCache() {
		CACHE.clear();
	}
}
