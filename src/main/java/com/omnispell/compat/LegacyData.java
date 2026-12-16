package com.omnispell.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Decoder;
import com.mojang.serialization.DynamicOps;
import com.omnispell.Omnispell;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;

import java.util.ArrayList;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Reads older mods' data files in the 26.3 format as they load.
 *
 * Minecraft 26.3 renamed keys in loot tables ("conditions" became "condition",
 * a condition's or function's own name moved to "type"), in block states
 * ("Name"/"Properties" became "id"/"properties") and in structure spawn
 * overrides. The game silently ignores the old keys, so an older mod's loot
 * table still loads but its Silk Touch checks and random chances stop working,
 * and its structures can place air. Moog's Structure Lib used to do this for
 * every mod in the pack; since 4.x it only does it for Moog's own mods, so the
 * pack's other structure and loot mods rely on this. Data already in the 26.3
 * format passes through unchanged.
 */
public final class LegacyData {
	private LegacyData() {}

	private static final Set<String> BLOCK_STATE_REGISTRIES = Set.of(
			Registries.PROCESSOR_LIST.identifier().toString(),
			Registries.TEMPLATE_POOL.identifier().toString(),
			Registries.STRUCTURE.identifier().toString());
	private static final Set<String> LOOT_REGISTRIES = Set.of(
			Registries.LOOT_TABLE.identifier().toString(),
			Registries.PREDICATE.identifier().toString(),
			Registries.ITEM_MODIFIER.identifier().toString());
	private static final Set<String> NUMBER_FIELDS = Set.of(
			"rolls", "bonus_rolls", "count", "levels", "damage", "amplifier", "duration", "amount", "chance");
	private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
	private static final Set<String> SKIPPED = ConcurrentHashMap.newKeySet();

	public static JsonElement upgrade(ResourceKey<?> key, JsonElement json) {
		return upgrade(key, json, null, null);
	}

	/**
	 * With a decoder, an upgraded file the game still can't read (a condition or function that 26.3 dropped
	 * or renamed in a way we don't know) is handed back exactly as it was, so it loads as it did before
	 * instead of stopping the game from loading.
	 */
	public static JsonElement upgrade(ResourceKey<?> key, JsonElement json, Decoder<?> decoder, DynamicOps<JsonElement> ops) {
		if (json == null) return null;
		JsonElement original = decoder != null ? json.deepCopy() : null;
		try {
			String registry = key.registry().toString();
			int changes = 0;
			if (BLOCK_STATE_REGISTRIES.contains(registry)) changes += blockStates(json);
			if (registry.equals(Registries.STRUCTURE.identifier().toString()) && json instanceof JsonObject o) changes += spawnOverrides(o);
			if (LOOT_REGISTRIES.contains(registry)) {
				if (registry.equals(Registries.PREDICATE.identifier().toString())) changes += condition(json);
				changes += lootTree(json, null);
			}
			if (changes > 0 && decoder != null && decoder.parse(ops, json).isError() && !decoder.parse(ops, original.deepCopy()).isError()) {
				if (SKIPPED.add(key.identifier().getNamespace()))
					Omnispell.LOG.info("Left the old-format data from '{}' as it was: it doesn't read in the new format (first: {} {})", key.identifier().getNamespace(), registry, key.identifier());
				return original;
			}
			if (changes > 0 && REPORTED.add(key.identifier().getNamespace()))
				Omnispell.LOG.info("Reading pre-26.3 data from '{}' in the new format (first: {} {})", key.identifier().getNamespace(), registry, key.identifier());
		} catch (RuntimeException e) {
			Omnispell.LOG.warn("Could not update the old-format data file {}: {}", key.identifier(), e.toString());
			if (original != null) return original;
		}
		return json;
	}

	private static int blockStates(JsonElement e) {
		int n = 0;
		if (e instanceof JsonObject o) {
			if (o.has("Name") && o.get("Name").isJsonPrimitive() && !o.has("id")) { o.add("id", o.remove("Name")); n++; }
			if (o.has("Properties") && !o.has("properties")) { o.add("properties", o.remove("Properties")); n++; }
			for (Map.Entry<String, JsonElement> en : new ArrayList<>(o.entrySet())) n += blockStates(en.getValue());
		} else if (e instanceof JsonArray a) {
			for (JsonElement c : a) n += blockStates(c);
		}
		return n;
	}

	private static int spawnOverrides(JsonObject structure) {
		int n = 0;
		if (!(structure.get("spawn_overrides") instanceof JsonObject overrides)) return 0;
		for (Map.Entry<String, JsonElement> en : overrides.entrySet()) {
			if (!(en.getValue() instanceof JsonObject category) || !(category.get("spawns") instanceof JsonArray spawns)) continue;
			for (JsonElement s : spawns) {
				if (!(s instanceof JsonObject spawn) || spawn.has("count") || !(spawn.has("minCount") || spawn.has("maxCount"))) continue;
				int min = spawn.has("minCount") ? spawn.get("minCount").getAsInt() : 1;
				int max = spawn.has("maxCount") ? spawn.get("maxCount").getAsInt() : min;
				spawn.remove("minCount");
				spawn.remove("maxCount");
				JsonObject count = new JsonObject();
				count.addProperty("type", "minecraft:uniform");
				count.addProperty("min_inclusive", min);
				count.addProperty("max_inclusive", Math.max(min, max));
				spawn.add("count", count);
				n++;
			}
		}
		return n;
	}

	private static int lootTree(JsonElement e, String key) {
		int n = 0;
		if (e instanceof JsonObject o) {
			if (o.has("function") && o.get("function").isJsonPrimitive() && !o.has("type")) { o.add("type", o.remove("function")); n++; }
			if (o.get("conditions") instanceof JsonArray conditions && !o.has("condition")) {
				o.remove("conditions");
				for (JsonElement c : conditions) n += condition(c);
				if (conditions.size() == 1) o.add("condition", conditions.get(0));
				else if (conditions.size() > 1) {
					JsonObject all = new JsonObject();
					all.addProperty("type", "minecraft:all_of");
					all.add("terms", conditions);
					o.add("condition", all);
				}
				n++;
			}
			if (key != null && NUMBER_FIELDS.contains(key) && o.has("min") && o.has("max") && !o.has("type")) {
				o.addProperty("type", "minecraft:uniform");
				n++;
			}
			for (Map.Entry<String, JsonElement> en : new ArrayList<>(o.entrySet())) n += lootTree(en.getValue(), en.getKey());
		} else if (e instanceof JsonArray a) {
			for (JsonElement c : a) n += lootTree(c, key);
		}
		return n;
	}

	private static int condition(JsonElement e) {
		if (!(e instanceof JsonObject o)) return 0;
		int n = 0;
		if (o.has("condition") && o.get("condition") instanceof JsonPrimitive && !o.has("type")) { o.add("type", o.remove("condition")); n++; }
		// 26.3 folded block_state_property into match_block.
		if (o.get("type") instanceof JsonPrimitive t && (t.getAsString().equals("minecraft:block_state_property") || t.getAsString().equals("block_state_property"))) {
			o.addProperty("type", "minecraft:match_block");
			if (o.has("block")) o.add("blocks", o.remove("block"));
			if (o.has("properties")) o.add("state", o.remove("properties"));
			n++;
		}
		if (o.get("terms") instanceof JsonArray terms) for (JsonElement t : terms) n += condition(t);
		if (o.has("term")) n += condition(o.get("term"));
		return n;
	}
}
