package com.omnispell.spell;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.omnispell.data.Word;
import com.omnispell.data.WordBank;

import java.util.ArrayList;
import java.util.List;

/**
 * A crafted spell. For combat spells the description, numbers and toggles come
 * from the Omnispell generator unchanged; this class only stores them.
 */
public final class Spell {
	public String id;            // spell type + sorted word ids: the same words always give the same spell
	public String name;          // the incantation
	public String nickname;      // what the player calls it, if they have named it
	public boolean archived;     // older saves only: moved into the "Archive" folder when read
	public String folder;        // the folder it has been put in; null for the main list
	public String type;          // attack, defense, enchantment, illusion, charm, conjuration, exploration
	public List<String> words = new ArrayList<>();
	public int tier = 1;
	public String description = "";
	public String effect = "";
	public String oracle;        // the Oracle's own description, kept apart from what the game adds after it (null on older spells)
	public String clean;         // the Scribe's one description, written from the two above (null until it has been)
	public int cleanOf;          // the description it was written from, by its hash: once that changes, the Scribe's text is stale

	public int cleanRev;         // the Scribe that wrote it: 2 and later write short; an earlier one's text is shown until a later one replaces it

	/**
	 * What the book shows, always one text: the Scribe's while it still matches the description; else, where the game
	 * gives its own whole account after the Oracle's picture, that account alone; else the description.
	 */
	public String shown() {
		if (clean != null && !clean.isBlank() && description != null && cleanOf == description.hashCode()) return clean;
		if (description == null || oracle == null || oracle.isBlank() || !(gameDescribes() || isRitual() && ritual != null)) return description;
		String picture = oracle.trim(), whole = description.trim();
		String account = whole.startsWith(picture) ? whole.substring(picture.length()).trim() : "";
		return account.isEmpty() ? description : account;
	}

	/** The line under the description: an older spell's numbers. From the ninth plan on it is only how the spell sounds, so there is none. */
	public String shownEffect() {
		return effect == null || gameDescribes() ? "" : effect;
	}
	public String school = "";
	public boolean dark;
	public boolean offline;      // made without the generator (no connection); can be re-crafted later
	public String target;        // a defense cast on others: "others" (the crafting screen's choice); null, on yourself
	public EffectCode code = new EffectCode();
	public Visual visual = new Visual();

	/** How the Minecraft Oracle planned the spell to play (null on spells it did not plan). */
	public Plan plan;

	// Ritual spells only: two to four parts read as one great spell, the first the working, the rest its layers.
	public String ritualKind;                       // attack, defense, conjuration or exploration
	public List<RitualPart> parts;                  // in order: what each part is (words, or a spell from the book)
	public RitualPlan ritual;                       // how it plays: the working, and what each later part adds

	/** One part of a ritual: words of its own, or one of the spellbook's spells (by id, with its name as it was then). */
	public static final class RitualPart {
		public List<String> words = new ArrayList<>();
		public String spellId;
		public String label;
		public String type;                          // the book spell's own kind, when it is one
		public String element;                       // the element the part brings
		public Spell spell;                          // a book part: the spell as it was when the ritual was made
	}

	/** A layer a later part adds to the working: a ground (what the floor does), guardians, a ward, more reach, an echo... */
	public static final class Layer {
		public int part;                             // which part it comes from (2 to 4)
		public String kind;                          // ground, guardians, ward, amplify, echo, traps
		public String effect;                        // what exactly: strike, burn, freeze, snare, heal...; repel, glow...; wider, longer
		public String body;                          // guardians: the creature
		public String element;                       // the element it carries (fire cats, a frost moat...)
		public int count;                            // guardians: how many (0: the game decides)
	}

	public static final class RitualPlan {
		public String working;                       // what the first part makes the ritual do
		public String body;                          // the creature, for an army, guardians or a titan
		public List<Layer> layers = new ArrayList<>();
		public String prelude;                       // what comes first: the sky darkening, the wind rising...
		public String mana;                          // the reserve it draws on (and halves while it stands)
		public String element;                       // the ritual's element (from its first part)
		public String accent;                        // a second element or material its trims and traps take (the nether-brick gate)
		public String material;                      // what its buildings are made of
		public List<String> buffs = new ArrayList<>(); // a defense ritual's boons (strength, haste...)
		public String armor;                         // the armor it lays on: netherite, gold, diamond, iron or wizard
		public int minutes;                          // how long a conjured working stands (5 to 20)
		public String color;
		public int version;                          // 0: the game's own reading; from 10, the Oracle's
		public String rev;
	}

	public boolean isRitual() {
		return "ritual".equals(type);
	}

	// Exploration spells only.
	public String toggle;
	public String element;
	public boolean fizzle;
	public boolean siphon;

	/**
	 * The Minecraft Oracle's plan: the real effects it chose, so the spell does what its description says.
	 * Every field is optional; what is missing (or not valid for the spell's type) is decided from the words as before.
	 */
	public static final class Plan {
		public String form;                            // the shape for its type (a defense shell, cocoon, veil...; an attack's rend, encase...)
		public String delivery;                        // attack: bolt, beam, lightning, wall or area
		public List<String> extras = new ArrayList<>(); // defense riders (cocoon, regen, unseen, share, boon, cleanse); bridge toggles
		public String mana;                            // barrier, restoration, spirit, force or phase
		public String color;                           // a colour key or #rrggbb it is recoloured to
		public String body;                            // conjuration: the creature, when no word names one
		public String concept;                         // the Oracle's one line on how the words combine
		public int version;                            // which of the Oracle's plans it is (0 for spells kept from before this was recorded)
		public List<String> traits = new ArrayList<>(); // conjuration, from the ninth plan: what the creature does besides fight (guard, taunt, mend, allies, explode, link)
		public String rev;                             // which build of the Oracle made it
		public String from, to;                        // exploration, a transmutation of every block of one kind: from what, into what
		public String into;                            // exploration, a transfiguration: the creature it makes
	}

	/**
	 * Does the game write what this spell does? From the Oracle's ninth plan on, the Oracle only pictures the spell
	 * (no numbers, no promises); the game adds its own account of what happens, so the book never says more.
	 */
	public boolean gameDescribes() {
		return plan != null && plan.version >= 9;
	}

	/** The plan's form, delivery or mana, or null. */
	public String planned(String what) {
		if (plan == null) return null;
		String v = switch (what) {
			case "form" -> plan.form;
			case "delivery" -> plan.delivery;
			case "mana" -> plan.mana;
			case "color" -> plan.color;
			case "body" -> plan.body;
			default -> null;
		};
		return v == null || v.isBlank() ? null : v.toLowerCase(java.util.Locale.ROOT);
	}

	/**
	 * Does the Oracle's plan decide this spell outright? From its eighth plan on, it read every word as part of
	 * one idea, so what it planned is what happens: the game no longer adds what single words used to switch on.
	 * Older spells keep working exactly as they always have.
	 */
	public boolean planDecides() {
		return plan != null && plan.version >= 8;
	}

	public boolean plannedExtra(String extra) {
		return plan != null && plan.extras != null && plan.extras.contains(extra);
	}

	public static final class EffectCode {
		public String type = "damage";   // damage, heal, shield, buff, debuff, status, utility, summon
		public double primaryValue;
		public int duration;             // in website "turns"
		public String element = "neutral";
		public String status = "none";
		public String secondary;
		public List<String> modifiers = new ArrayList<>();
	}

	public static final class Visual {
		public String pattern = "directional";
		public String shape = "bolt";
		public String color1 = "arcane";
		public String color2 = "neutral";
		public String particles = "sparks";
		public String motion = "cascade";
		public int intensity = 1;
		public String screenEffect = "none";
	}

	/**
	 * A legacy spell: a combat spell the old Oracle made, before spells were planned for Minecraft. It still works,
	 * but it cannot be remade: forgotten, it is gone for good, and its words can be crafted again by the new Oracle.
	 */
	public boolean legacy() {
		return type != null && !isExploration() && !isRitual() && plan == null && !offline;
	}

	public boolean isExploration() {
		return "exploration".equals(type);
	}

	public boolean has(String wordId) {
		return words.contains(wordId);
	}

	/** Forbidden magic: the Oracle called it dark, or it is made with one of the forbidden words (Void, Blood, Death...). */
	public boolean forbidden() {
		if (dark) return true;
		for (String id : words) {
			com.omnispell.data.Word w = com.omnispell.data.WordBank.word(id);
			if (w != null && "Forbidden".equals(w.category)) return true;
		}
		return false;
	}

	/** True if the spell uses the charge whose name starts with this (Maxima, Minima, Rapidus, Duratus, Focalis). */
	/** The name to show: the player's own name for the spell if it has one, otherwise its incantation. */
	public String label() {
		return nickname == null || nickname.isBlank() ? name : nickname;
	}

	public boolean hasCharge(String name) {
		for (String id : words) {
			if (id.startsWith("charge:" + name)) return true;
		}
		return false;
	}

	/** A defense cast on others is a spell of its own: the same words cast on yourself are another. */
	public static String idFor(String type, List<String> wordIds, String target) {
		return idFor(type, wordIds) + ("defense".equals(type) && "others".equals(target) ? "@others" : "");
	}

	public static String idFor(String type, List<String> wordIds) {
		List<String> sorted = new ArrayList<>(wordIds);
		sorted.sort(null);
		return type + "|" + String.join(",", sorted);
	}

	/** The incantation as the website writes it: the chosen spellings separated by spaces. */
	public static String websiteName(List<String> wordIds) {
		StringBuilder sb = new StringBuilder();
		for (String id : wordIds) {
			Word word = WordBank.word(id);
			if (word == null) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(word.spelling);
		}
		return sb.toString();
	}

	/**
	 * The incantation as shown in the game. Some words are written as endings
	 * ("-strix") or beginnings ("transloc-"); those fuse with the word beside them.
	 */
	public static String incantation(List<String> wordIds) {
		List<String> parts = new ArrayList<>();
		List<String> waiting = new ArrayList<>(); // beginnings looking for a word to lead
		for (String id : wordIds) {
			Word word = WordBank.word(id);
			if (word == null) continue;
			String spelling = word.spelling;
			String bare = spelling.replace("-", "");
			if (spelling.endsWith("-")) {
				waiting.add(bare);
			} else if (spelling.startsWith("-") && !parts.isEmpty()) {
				parts.set(parts.size() - 1, parts.get(parts.size() - 1) + bare.toLowerCase());
			} else if (!waiting.isEmpty()) {
				parts.add(waiting.remove(0) + bare.toLowerCase());
			} else {
				parts.add(bare);
			}
		}
		// A beginning with nothing after it leads the first word instead.
		for (String lead : waiting) {
			if (parts.isEmpty()) parts.add(lead);
			else parts.set(0, lead + parts.get(0).toLowerCase());
		}
		StringBuilder sb = new StringBuilder();
		for (String part : parts) {
			if (part.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
		}
		return sb.toString();
	}

	/** Reads the generator's reply ({ tier, description, effect, effect_code, visual_manifest, school, is_dark_magic }). */
	/**
	 * The Oracle's reading of an exploration spell: its picture of the spell, and which of the game's exploration
	 * effects it is. The game's own account of that effect follows the picture. The tier, element and look the
	 * spell already has from its words stay. False (and nothing changed) if it names no effect the game has.
	 */
	public boolean readExploration(JsonObject json) {
		if (json == null) return false;
		JsonObject mc = objectOf(json, "minecraft");
		String chosen = mc == null ? null : stringOf(mc, "form", null);
		if (chosen == null || !ExploreEffects.knows(chosen.toLowerCase(java.util.Locale.ROOT))) return false;
		plan = new Plan();
		plan.form = chosen.toLowerCase(java.util.Locale.ROOT);
		plan.mana = stringOf(mc, "mana", null);
		plan.color = stringOf(mc, "color", null);
		plan.from = stringOf(mc, "from", null);
		plan.to = stringOf(mc, "to", null);
		plan.into = stringOf(mc, "into", null);
		plan.concept = stringOf(json, "concept", null);
		try {
			plan.version = mc.has("version") ? mc.get("version").getAsInt() : 9;
		} catch (RuntimeException e) {
			plan.version = 9;
		}
		plan.rev = stringOf(mc, "rev", stringOf(json, "rev", null));
		oracle = stringOf(json, "picture", "").trim();
		toggle = plan.form;
		fizzle = false;
		siphon = false;
		effect = Terraform.effectName(toggle);
		String really = ExploreEffects.account(this);
		description = oracle.isEmpty() ? really : oracle + " " + really;
		return true;
	}

	public void readGenerated(JsonObject json) {
		tier = clamp(intOf(json, "tier", tier), 1, 5);
		description = stringOf(json, "description", description);
		effect = stringOf(json, "effect", effect);
		school = stringOf(json, "school", school);
		if (json.has("is_dark_magic") && json.get("is_dark_magic").isJsonPrimitive()) dark = json.get("is_dark_magic").getAsBoolean();

		JsonObject ec = objectOf(json, "effect_code");
		if (ec != null) {
			code.type = stringOf(ec, "type", code.type).toLowerCase();
			code.primaryValue = doubleOf(ec, "primary_value", code.primaryValue);
			code.duration = intOf(ec, "duration", code.duration);
			code.element = stringOf(ec, "element", code.element).toLowerCase();
			code.status = stringOf(ec, "status", "none").toLowerCase();
			String sec = stringOf(ec, "secondary", null);
			code.secondary = sec == null || sec.equals("null") ? null : sec.toLowerCase();
			code.modifiers.clear();
			if (ec.has("modifiers") && ec.get("modifiers").isJsonArray()) {
				for (JsonElement e : ec.getAsJsonArray("modifiers")) {
					if (e.isJsonPrimitive()) code.modifiers.add(e.getAsString());
				}
			}
		}
		JsonObject mc = objectOf(json, "minecraft");
		if (mc != null) {
			plan = new Plan();
			plan.form = stringOf(mc, "form", null);
			plan.delivery = stringOf(mc, "delivery", null);
			plan.mana = stringOf(mc, "mana", null);
			plan.color = stringOf(mc, "color", null);
			plan.body = stringOf(mc, "body", null);
			plan.concept = stringOf(json, "concept", null);
			try {
				plan.version = mc.has("version") ? mc.get("version").getAsInt() : 0;
			} catch (RuntimeException e) {
				plan.version = 0;
			}
			if (mc.has("extras") && mc.get("extras").isJsonArray()) {
				for (JsonElement e : mc.getAsJsonArray("extras")) {
					if (e.isJsonPrimitive()) plan.extras.add(e.getAsString().toLowerCase(java.util.Locale.ROOT));
				}
			}
			if (mc.has("traits") && mc.get("traits").isJsonArray()) {
				for (JsonElement e : mc.getAsJsonArray("traits")) {
					if (e.isJsonPrimitive()) plan.traits.add(e.getAsString().toLowerCase(java.util.Locale.ROOT));
				}
			}
			plan.rev = stringOf(mc, "rev", stringOf(json, "rev", null));
			// From the ninth plan the Oracle's own part is only its picture of the spell; the game writes the rest.
			if (plan.version >= 9) oracle = stringOf(json, "picture", "").trim();
		}
		JsonObject vm = objectOf(json, "visual_manifest");
		if (vm != null) {
			visual.pattern = stringOf(vm, "pattern", visual.pattern);
			visual.shape = stringOf(vm, "shape", visual.shape);
			visual.color1 = stringOf(vm, "color1", visual.color1);
			visual.color2 = stringOf(vm, "color2", visual.color2);
			visual.particles = stringOf(vm, "particles", visual.particles);
			visual.motion = stringOf(vm, "motion", visual.motion);
			visual.intensity = clamp(intOf(vm, "intensity", tier), 1, 5);
			visual.screenEffect = stringOf(vm, "screenEffect", visual.screenEffect);
		}
	}

	private static JsonObject objectOf(JsonObject json, String key) {
		if (!json.has(key)) return null;
		JsonElement e = json.get(key);
		if (e.isJsonObject()) return e.getAsJsonObject();
		if (e.isJsonPrimitive()) { // the database sometimes hands back JSON as text
			try {
				return WordBank.GSON.fromJson(e.getAsString(), JsonObject.class);
			} catch (Exception ignored) {
				return null;
			}
		}
		return null;
	}

	private static String stringOf(JsonObject json, String key, String fallback) {
		return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
	}

	private static int intOf(JsonObject json, String key, int fallback) {
		return (int) Math.round(doubleOf(json, key, fallback));
	}

	private static double doubleOf(JsonObject json, String key, double fallback) {
		try {
			return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsDouble() : fallback;
		} catch (NumberFormatException e) {
			return fallback;
		}
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
