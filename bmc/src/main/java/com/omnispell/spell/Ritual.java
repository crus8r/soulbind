package com.omnispell.spell;

import com.omnispell.Omnispell;
import com.omnispell.data.Word;
import com.omnispell.data.WordBank;
import com.omnispell.item.WandItem;
import com.omnispell.net.OmniNet;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Ritual spells: two to four parts read as one great spell. The first part is the working (a storm, an army, a keep,
 * a house); each later part adds to it, and counts for less than the one before. A part is words of its own or a
 * spell from the book. Rituals are crafted here; {@link RitualCast} channels and keeps them, and
 * {@link RitualWorks} and {@link RitualBuild} lay them down.
 */
public final class Ritual {
	private Ritual() {
	}

	public static final List<String> KINDS = List.of("attack", "defense", "conjuration", "exploration");

	/** What each kind of ritual can make its working, for the Oracle and for the game's own reading. */
	public static final Map<String, List<String>> WORKINGS = Map.of(
			"attack", List.of("barrage", "meteor_shower", "firestorm", "thunderstorm", "blizzard", "earthquake", "tidal_wave", "black_hole", "cyclone", "tendril_field", "blood_moon", "sky_lances", "army"),
			"defense", List.of("aegis", "sanctuary", "bastion", "vigil"),
			"conjuration", List.of("army", "titan", "keep", "tower", "bridge", "rampart", "grove", "drain"),
			"exploration", List.of("house", "tower", "bridge", "tunnel", "stairway", "wall", "grove", "clearing", "drain"));

	/** Words that transmute one stuff into another: only rituals made with them are offered a drain. */
	public static final Set<String> TRANSMUTING = Set.of("Transmute", "Transform", "Liquefy", "Solidify");

	public static final Set<String> STRUCTURES = Set.of("keep", "tower", "bridge", "rampart", "grove", "house", "tunnel", "stairway", "wall", "clearing", "drain");
	public static final Set<String> GROUNDS = Set.of("strike", "burn", "freeze", "snare", "slow", "heal", "poison", "thorns", "quake", "repel", "drain", "light");
	public static final Set<String> TRAPS = Set.of("lava_moat", "water_magma", "powder_snow", "charged_floor", "thorn_hedge", "spikes", "pit");
	public static final Set<String> WARDS = Set.of("deflect", "repel", "conceal", "glow", "contain");
	public static final Set<String> ARMORS = Set.of("netherite", "gold", "diamond", "iron", "wizard");
	public static final Set<String> AMPLIFY = Set.of("wider", "longer", "fiercer");
	public static final Set<String> BUFFS = Set.of("strength", "haste", "speed", "resistance", "regeneration", "fire_resistance", "water_breathing", "night_vision", "jump_boost", "absorption", "slow_falling");
	public static final Set<String> ELEMENTS = Set.of("fire", "ice", "water", "stone", "wind", "storm", "nature", "light", "shadow", "void", "blood", "arcane");

	// ------------------------------------------------------------------ costs

	/** Essence to craft a ritual: 50 for two parts, 65 for three, 80 for four. */
	public static int essence(int parts) {
		return parts <= 2 ? 50 : parts == 3 ? 65 : 80;
	}

	/** Channelling: three seconds a part (six, nine or twelve). */
	public static int channelTicks(int parts) {
		return 60 * Math.max(1, parts);
	}

	/** The share of its reserve a ritual takes: 60%, 75% or 90%. */
	public static double manaShare(Spell spell) {
		int n = parts(spell);
		double share = n <= 2 ? 0.60 : n == 3 ? 0.75 : 0.90;
		if (spell.hasCharge("Minima")) share *= 0.8;
		return share;
	}

	public static int parts(Spell spell) {
		return spell.parts == null ? 0 : spell.parts.size();
	}

	/** Seconds before a ritual can be cast again. */
	public static int cooldownSeconds(Spell spell) {
		int n = Math.max(2, Math.min(4, parts(spell)));
		int[] table = switch (kind(spell)) {
			case "attack" -> new int[]{120, 180, 240};
			case "defense" -> new int[]{180, 240, 360};
			case "conjuration" -> new int[]{240, 360, 480};
			default -> new int[]{120, 180, 300};
		};
		double s = table[n - 2];
		if (spell.hasCharge("Rapidus")) s *= 0.75;
		return (int) s;
	}

	public static String kind(Spell spell) {
		return spell.ritualKind == null ? "attack" : spell.ritualKind;
	}

	public static String working(Spell spell) {
		return spell.ritual == null || spell.ritual.working == null ? "barrage" : spell.ritual.working;
	}

	public static boolean structure(Spell spell) {
		return STRUCTURES.contains(working(spell));
	}

	/** The reserve a ritual draws on, and halves while what it made still stands. */
	public static ManaPool pool(Spell spell) {
		String planned = spell.ritual == null ? null : spell.ritual.mana;
		if (planned != null) {
			Set<String> allowed = switch (kind(spell)) {
				case "attack" -> Set.of("force", "spirit");
				case "defense" -> Set.of("barrier", "restoration", "spirit");
				case "conjuration" -> Set.of("spirit");
				default -> Set.of("force", "phase", "spirit", "barrier");
			};
			if (allowed.contains(planned)) return ManaPool.valueOf(planned.toUpperCase(Locale.ROOT));
		}
		String w = working(spell);
		return switch (kind(spell)) {
			case "attack" -> Casting.spiritElement(element(spell)) || w.equals("black_hole") ? ManaPool.SPIRIT : ManaPool.FORCE;
			case "defense" -> w.equals("sanctuary") ? ManaPool.RESTORATION : w.equals("vigil") ? ManaPool.SPIRIT : ManaPool.BARRIER;
			case "conjuration" -> ManaPool.SPIRIT;
			default -> w.equals("bridge") ? ManaPool.PHASE : w.equals("grove") ? ManaPool.SPIRIT : ManaPool.FORCE;
		};
	}

	/** Seconds what the ritual makes stands; 0 for what an exploration ritual makes, which stays for good. */
	public static int seconds(Spell spell) {
		int n = Math.max(2, parts(spell));
		boolean longer = hasLayer(spell, "amplify", "longer");
		double s = switch (kind(spell)) {
			case "attack" -> (20 + 8 * (n - 1)) * (longer ? 1.5 : 1.0) * (spell.hasCharge("Duratus") ? 1.5 : 1.0);
			case "defense" -> (120 + 60 * (n - 1)) * (longer ? 1.5 : 1.0) * (spell.hasCharge("Duratus") ? 1.5 : 1.0);
			case "conjuration" -> 60 * minutes(spell);
			default -> 0;
		};
		return (int) s;
	}

	/** A conjured working stands five to twenty minutes; Duratus always draws it out to the full twenty. */
	public static int minutes(Spell spell) {
		if (spell.hasCharge("Duratus")) return 20;
		int m = spell.ritual != null && spell.ritual.minutes > 0 ? spell.ritual.minutes : 5 + 4 * (Math.max(2, parts(spell)) - 1);
		if (hasLayer(spell, "amplify", "longer")) m += 5;
		if (spell.hasCharge("Minima")) m -= 3;
		return Math.max(5, Math.min(20, m));
	}

	public static boolean hasLayer(Spell spell, String kind, String effect) {
		if (spell.ritual == null || spell.ritual.layers == null) return false;
		for (Spell.Layer l : spell.ritual.layers) if (kind.equals(l.kind) && (effect == null || effect.equals(l.effect))) return true;
		return false;
	}

	public static String element(Spell spell) {
		if (spell.ritual != null && spell.ritual.element != null) return spell.ritual.element;
		return spell.parts == null || spell.parts.isEmpty() ? "arcane" : partElement(spell.parts.get(0));
	}

	// ------------------------------------------------------------------ crafting

	private static final Set<UUID> BUSY = new HashSet<>();

	public static void left(ServerPlayer player) {
		BUSY.remove(player.getUUID());
	}

	public static void clear() {
		BUSY.clear();
	}

	private static void tell(ServerPlayer player, boolean ok, String text) {
		ServerPlayNetworking.send(player, new OmniNet.BookMessage(ok, text));
	}

	/**
	 * Crafts a ritual. {@code encoded} holds the parts in order, one to a line: either word ids joined by commas,
	 * or "@" and the id of a spell in the book.
	 */
	public static void craft(ServerPlayer player, String kind, String encoded) {
		PlayerData data = PlayerStore.get(player);
		boolean creative = player.getAbilities().instabuild;
		if (data.pending != null) {
			tell(player, false, "Save or discard the spell you just crafted first.");
			return;
		}
		if (BUSY.contains(player.getUUID())) {
			tell(player, false, "The Oracle is still considering your ritual.");
			return;
		}
		if (!KINDS.contains(kind)) {
			tell(player, false, "Unknown kind of ritual.");
			return;
		}
		if (!creative && !data.spellTypes.contains(kind)) {
			tell(player, false, "You have not learned " + kindName(kind).toLowerCase(Locale.ROOT) + " magic yet.");
			return;
		}
		List<Spell.RitualPart> parts = new ArrayList<>();
		for (String line : encoded.split("\n")) {
			line = line.trim();
			if (line.isEmpty()) continue;
			Spell.RitualPart part = new Spell.RitualPart();
			if (line.startsWith("@")) {
				Spell book = data.spell(line.substring(1));
				if (book == null) {
					tell(player, false, "That spell is no longer in your spellbook.");
					return;
				}
				if (book.isRitual()) {
					tell(player, false, "A ritual cannot hold another ritual.");
					return;
				}
				part.spellId = book.id;
				part.label = book.label();
				part.type = book.type;
				part.spell = WordBank.GSON.fromJson(WordBank.GSON.toJson(book), Spell.class); // a copy, as it is now
				part.words = new ArrayList<>(book.words);
			} else {
				List<String> words = new ArrayList<>(List.of(line.split(",")));
				words.removeIf(String::isBlank);
				String problem = partProblem(player, data, words);
				if (problem != null) {
					tell(player, false, "Part " + (parts.size() + 1) + ": " + problem);
					return;
				}
				part.words = words;
				part.label = Spell.incantation(words);
			}
			parts.add(part);
		}
		if (parts.size() < 2) {
			tell(player, false, "A ritual needs at least two parts.");
			return;
		}
		if (parts.size() > 4) {
			tell(player, false, "A ritual holds four parts at most.");
			return;
		}
		Spell spell = assemble(kind, parts);
		if (data.spell(spell.id) != null) {
			tell(player, false, "That ritual is already in your spellbook.");
			return;
		}
		int cost = essence(parts.size());
		if (data.essence < cost && !creative) {
			tell(player, false, "A ritual of " + parts.size() + " parts needs " + cost + " arcane essence (you have " + data.essence + ").");
			return;
		}
		if (!creative) data.essence -= cost;
		SpellCrafting.paid(player, cost);

		readLocally(spell); // the game's own reading first: what it falls back on
		BUSY.add(player.getUUID());
		tell(player, true, "The Oracle considers your ritual...");
		PlayerStore.syncVitals(player);
		MinecraftServer server = player.level().getServer();
		UUID uuid = player.getUUID();
		SpellGenerator.planRitual(spell, player.getName().getString()).whenComplete((planned, error) -> server.execute(() -> {
			BUSY.remove(uuid);
			ServerPlayer online = server.getPlayerList().getPlayer(uuid);
			if (!SpellCrafting.awaited(online)) return;
			if (error != null || !Boolean.TRUE.equals(planned)) {
				if (error != null) Omnispell.LOG.warn("Ritual planning failed", error);
				spell.ritual.version = 0;
				spell.offline = true;
			}
			describe(spell);
			SpellCrafting.finishRitual(online, spell, !spell.offline);
		}));
	}

	/** Checks the words of one part. Null if they are fine. */
	static String partProblem(ServerPlayer player, PlayerData data, List<String> words) {
		if (words.isEmpty()) return "Choose at least one word.";
		boolean creative = player.getAbilities().instabuild;
		int budget = creative ? 7 : WandItem.bestWordBudget(player);
		int counted = 0;
		java.util.Map<String, Integer> counts = new java.util.HashMap<>();
		Set<String> seen = new HashSet<>();
		for (String id : words) {
			Word word = WordBank.word(id);
			if (word == null || (word.excluded && !data.words.contains(id))) return "Unknown word.";
			if (!creative && !data.words.contains(id)) return "You do not know the word " + word.shortName() + ".";
			if (!seen.add(id)) return "A word can only be used once.";
			if (!word.type.equals("charge")) counted++;
			int max = word.type.equals("attribute") ? 2 : 1;
			if (counts.merge(word.type, 1, Integer::sum) > max) return "Too many " + word.type + " words.";
			if (word.type.equals("source")) return "Source words have no place in a ritual.";
		}
		if (counted > budget) return "Your wand can only hold spells of " + budget + " words.";
		return null;
	}

	/** Builds the spell for these parts: its name, its id (the order matters), and the words it carries. */
	public static Spell assemble(String kind, List<Spell.RitualPart> parts) {
		Spell spell = new Spell();
		spell.type = "ritual";
		spell.ritualKind = kind;
		spell.parts = parts;
		spell.school = "Ritual";
		List<String> keys = new ArrayList<>();
		List<String> names = new ArrayList<>();
		Set<String> all = new java.util.LinkedHashSet<>();
		for (Spell.RitualPart part : parts) {
			if (part.spellId != null) keys.add("@" + part.spellId);
			else {
				List<String> sorted = new ArrayList<>(part.words);
				sorted.sort(null);
				keys.add(String.join(",", sorted));
			}
			names.add(part.label == null ? "?" : part.label);
			all.addAll(part.words);
			part.element = partElement(part);
		}
		spell.words = new ArrayList<>(all);
		spell.id = "ritual:" + kind + "|" + String.join(">", keys);
		spell.name = String.join(" · ", names);
		spell.tier = parts.size() >= 3 ? 5 : 4;
		return spell;
	}

	public static String kindName(String kind) {
		return switch (kind) {
			case "attack" -> "Attack";
			case "defense" -> "Defense";
			case "conjuration" -> "Conjuration";
			default -> "Exploration";
		};
	}

	// ------------------------------------------------------------------ reading the parts

	/** A part as a spell of its own: the book spell it names, or its words as a spell of the ritual's kind. */
	public static Spell partSpell(Spell ritual, int index) {
		Spell.RitualPart part = ritual.parts.get(index);
		if (part.spell != null) return part.spell;
		Spell s = new Spell();
		s.type = kind(ritual);
		s.words = new ArrayList<>(part.words);
		s.id = Spell.idFor(s.type, s.words);
		s.name = part.label;
		s.tier = ritual.tier;
		s.element = baseExplore(part.words);
		return s;
	}

	private static String baseExplore(List<String> words) {
		for (String id : words) {
			Word w = WordBank.word(id);
			if (w != null && w.type.equals("base")) return w.explore;
		}
		return null;
	}

	/** The element a part brings, or null when it brings none (a creature or a wall on its own). */
	public static String partElement(Spell.RitualPart part) {
		boolean base = false;
		for (String id : part.words) if (id.startsWith("base:")) base = true;
		if (part.spell == null && !base) return null;
		Spell s = new Spell();
		s.words = part.words;
		if (part.spell != null) s.code = part.spell.code;
		return AttackForms.element(s);
	}

	private static String wordOf(Spell.RitualPart part, String type) {
		for (String id : part.words) if (id.startsWith(type + ":")) return id.substring(type.length() + 1);
		return null;
	}

	private static boolean hasWord(Spell.RitualPart part, String id) {
		return part.words.contains(id);
	}

	/** The creature a part names: a creature word, a warrior's weapon, or a book conjuration's creature. */
	public static String partCreature(Spell.RitualPart part) {
		for (String id : part.words) {
			switch (id) {
				case "attribute:Bird", "attribute:Wolf", "attribute:Bear", "attribute:Fox", "attribute:Eagle", "attribute:Snake", "attribute:Horse", "attribute:Cat", "attribute:Insect", "attribute:Frog" -> {
					return id.substring(10).toLowerCase(Locale.ROOT).replace("snake", "serpent");
				}
				case "attribute:Sword" -> {
					return "swordsman";
				}
				case "attribute:Bow", "attribute:Arrow" -> {
					return "archer";
				}
				case "attribute:Club" -> {
					return "brute";
				}
				case "attribute:Spear" -> {
					return "spearman";
				}
				case "attribute:Blade/Knife" -> {
					return "duelist";
				}
				case "base:Creature" -> {
					return "wolf";
				}
				default -> {
				}
			}
		}
		if (part.spell != null && "conjuration".equals(part.spell.type) && Masonry.structure(part.spell) == null) {
			Conjuring.Body body = Conjuring.namedBody(part.spell, part.spell.label());
			if (body != null) return body.id();
		}
		return null;
	}

	/** The building a part names: a wall, a tower, a bridge, a home... or null. */
	public static String partStructure(Spell.RitualPart part) {
		for (String id : part.words) {
			switch (id) {
				case "attribute:Wall", "attribute:Shield" -> {
					return "wall";
				}
				case "attribute:Tower" -> {
					return "tower";
				}
				case "attribute:Bridge" -> {
					return "bridge";
				}
				case "attribute:Door", "attribute:Bed", "attribute:Fireplace", "attribute:Chest/Box" -> {
					return "home";
				}
				case "attribute:Statue" -> {
					return "statue";
				}
				default -> {
				}
			}
		}
		if (part.spell != null) {
			String what = "conjuration".equals(part.spell.type) ? Masonry.structure(part.spell) : null;
			if (what == null && part.spell.isExploration() && part.spell.toggle != null) what = part.spell.toggle;
			if (what != null) return switch (what) {
				case "wall", "raise_wall", "gate", "shieldwall", "barrier_wall" -> "wall";
				case "tower", "pillar" -> "tower";
				case "bridge" -> "bridge";
				case "hearth", "alcove", "rest", "stash", "shelter" -> "home";
				default -> null;
			};
		}
		return null;
	}

	// ------------------------------------------------------------------ the game's own reading

	/**
	 * Reads a ritual without the Oracle: the first part picks the working, and each later part adds what its own
	 * nature suggests to that working. Simple, and always sensible; the Oracle's reading is richer.
	 */
	public static void readLocally(Spell spell) {
		Spell.RitualPlan plan = new Spell.RitualPlan();
		spell.ritual = plan;
		String kind = kind(spell);
		Spell.RitualPart first = spell.parts.get(0);
		String element = partElement(first);
		plan.element = element == null ? "arcane" : element;
		plan.working = firstWorking(kind, first, element);
		String creature = partCreature(first);
		if (creature != null && (plan.working.equals("army") || plan.working.equals("titan") || plan.working.equals("vigil"))) plan.body = creature;
		if (plan.working.equals("titan") && plan.body == null) plan.body = "golem";
		if (plan.working.equals("army") && plan.body == null) plan.body = element == null || element.equals("arcane") ? "spirit" : switch (element) {
			case "stone" -> "golem";
			case "nature" -> "wolf";
			case "blood", "shadow" -> "undead";
			default -> "spirit";
		};
		Spell probe = partSpell(spell, 0);
		plan.material = Masonry.material(probe);
		String accent = null;
		for (int i = 1; i < spell.parts.size(); i++) {
			Spell.RitualPart part = spell.parts.get(i);
			String pe = partElement(part);
			String pc = partCreature(part);
			String ps = partStructure(part);
			Spell.Layer layer = new Spell.Layer();
			layer.part = i + 1;
			if (pc != null) {
				layer.kind = "guardians";
				layer.body = pc;
				layer.element = pe != null ? pe : accent != null ? accent : element;
				layer.count = kind.equals("exploration") ? 1 : 2 + (spell.parts.size() - i > 1 ? 1 : 0);
			} else if (pe != null) {
				if (accent == null) accent = pe;
				layer.element = pe;
				layerForElement(kind, plan.working, pe, part, layer);
			} else if (ps != null) {
				if (ps.equals("wall") && (plan.working.equals("army") || plan.working.equals("titan") || plan.working.equals("vigil"))) {
					layer.kind = "armor";
					layer.effect = "iron";
				} else if (ps.equals("wall") && kind.equals("attack")) {
					layer.kind = "ward";
					layer.effect = "contain";
				} else if (ps.equals("wall") && kind.equals("defense")) {
					layer.kind = "ward";
					layer.effect = "repel";
				} else {
					layer.kind = "amplify";
					layer.effect = "wider";
				}
			} else if (hasWord(part, "charge:Duratus (Extend duration)") && !kind.equals("exploration")) {
				layer.kind = "amplify";
				layer.effect = "longer";
			} else {
				layer.kind = "amplify";
				layer.effect = kind.equals("exploration") ? "wider" : "fiercer";
			}
			plan.layers.add(layer);
		}
		plan.accent = accent;
		if (kind.equals("defense")) {
			plan.armor = armorFor(element, first);
			plan.buffs.addAll(buffsFor(element));
			for (Spell.Layer l : plan.layers) if (l.element != null && "infuse".equals(l.kind)) for (String b : buffsFor(l.element)) if (!plan.buffs.contains(b) && plan.buffs.size() < 4) plan.buffs.add(b);
		}
		if (kind.equals("conjuration")) plan.minutes = minutes(spell);
		WordBank.Flavor flavor = WordBank.flavor(baseExplore(first.words) == null ? "light" : baseExplore(first.words));
		plan.color = flavor == null ? null : flavor.color;
		plan.version = 0;
	}

	private static String firstWorking(String kind, Spell.RitualPart first, String element) {
		String creature = partCreature(first);
		String structure = partStructure(first);
		String command = orEmpty(wordOf(first, "command"));
		String intention = orEmpty(wordOf(first, "intention"));
		String base = orEmpty(wordOf(first, "base"));
		boolean maxima = hasWord(first, "charge:Maxima (Amplify power)"), sparsus = false;
		String e = element == null ? "arcane" : element;
		switch (kind) {
			case "attack" -> {
				if (creature != null) return "army";
				if (first.spell != null && "attack".equals(first.spell.type) && command == null) return "barrage";
				if (Set.of("Gravity", "Void", "Space", "Hollow").contains(base)) return "black_hole";
				if (e.equals("fire") && Set.of("Descend", "Fracture", "Breach", "Assault", "Depress").contains(command)) return "meteor_shower";
				if (e.equals("light") && Set.of("Descend", "Assault").contains(command)) return "sky_lances";
				return switch (e) {
					case "fire" -> "firestorm";
					case "storm" -> "thunderstorm";
					case "ice" -> "blizzard";
					case "stone" -> "earthquake";
					case "water" -> "tidal_wave";
					case "wind" -> "cyclone";
					case "nature", "shadow" -> "tendril_field";
					case "void" -> "black_hole";
					case "blood" -> "blood_moon";
					case "light" -> "sky_lances";
					default -> "barrage";
				};
			}
			case "defense" -> {
				if (creature != null) return "vigil";
				if (Set.of("Mend", "Regenerate", "Revive", "Soothe", "Purify").contains(command) || Set.of("Restoration", "Soothing", "Preservation").contains(intention)) return "sanctuary";
				if ("wall".equals(structure) || Set.of("Repel", "Banish", "Reflect", "Fortify").contains(command) || "Banishment".equals(intention)) return "bastion";
				return "aegis";
			}
			case "conjuration" -> {
				if (creature != null) return maxima && !sparsus ? "titan" : "army";
				if (structure != null) return switch (structure) {
					case "tower" -> "tower";
					case "bridge" -> "bridge";
					case "statue" -> "titan";
					default -> "keep";
				};
				if (Set.of("Grow", "Awaken").contains(command) && Set.of("nature", "stone").contains(e)) return "grove";
				if (TRANSMUTING.contains(command) && Set.of("water", "fire", "ice").contains(e)) return "drain";
				if (Set.of("Fortify", "Protect", "Shield").contains(command)) return "rampart";
				return "army";
			}
			default -> {
				if (structure != null) return switch (structure) {
					case "tower" -> "tower";
					case "bridge" -> "bridge";
					case "wall" -> "wall";
					default -> "house";
				};
				if (!command.isEmpty()) {
					if (Set.of("Elevate", "Ascend").contains(command)) return "tower";
					if (Set.of("Descend", "Depress").contains(command)) return "stairway";
					if (Set.of("Disintegrate", "Fracture", "Breach", "Sever", "Mobilize", "Guide", "Accelerate").contains(command)) return "tunnel";
					if (Set.of("Grow", "Awaken", "Regenerate").contains(command)) return "grove";
					if (Set.of("Disperse", "Scatter", "Purify", "Stabilize").contains(command)) return "clearing";
					if (TRANSMUTING.contains(command) && Set.of("water", "fire", "ice").contains(e)) return "drain";
					if (Set.of("Fortify", "Protect", "Shield").contains(command)) return "wall";
				}
				return switch (e) {
					case "storm", "stone", "fire" -> "tunnel";
					case "nature" -> "grove";
					case "wind" -> "clearing";
					default -> "house";
				};
			}
		}
	}

	private static String orEmpty(String s) {
		return s == null ? "" : s;
	}

	private static void layerForElement(String kind, String working, String e, Spell.RitualPart part, Spell.Layer layer) {
		boolean building = STRUCTURES.contains(working);
		if (building) {
			switch (e) {
				case "light" -> {
					layer.kind = "ward";
					layer.effect = "glow";
				}
				case "wind" -> {
					layer.kind = "ward";
					layer.effect = "deflect";
				}
				case "arcane" -> {
					layer.kind = "amplify";
					layer.effect = "wider";
				}
				default -> {
					layer.kind = "traps";
					layer.effect = switch (e) {
						case "fire" -> "lava_moat";
						case "ice" -> "powder_snow";
						case "water" -> "water_magma";
						case "storm" -> kind.equals("exploration") ? "spikes" : "charged_floor";
						case "nature" -> "thorn_hedge";
						case "stone", "blood" -> "spikes";
						default -> "pit";
					};
				}
			}
			return;
		}
		if (working.equals("army") || working.equals("titan") || working.equals("vigil") || working.equals("aegis")) {
			layer.kind = "infuse";
			layer.effect = e;
			return;
		}
		layer.kind = "ground";
		layer.effect = switch (e) {
			case "fire" -> "burn";
			case "ice" -> "freeze";
			case "water" -> "slow";
			case "storm" -> "strike";
			case "nature" -> hasWord(part, "base:Poison") ? "poison" : "thorns";
			case "stone" -> "quake";
			case "wind" -> "repel";
			case "light" -> kind.equals("defense") ? "heal" : "light";
			case "shadow", "void" -> "snare";
			case "blood" -> "drain";
			default -> kind.equals("defense") ? "heal" : "strike";
		};
	}

	static String armorFor(String element, Spell.RitualPart first) {
		if (hasWord(first, "base:Metal") || hasWord(first, "base:Magnetism")) return "iron";
		if (hasWord(first, "base:Obsidian")) return "netherite";
		if (hasWord(first, "base:Crystal")) return "diamond";
		return switch (element == null ? "" : element) {
			case "stone" -> "iron";
			case "light" -> "gold";
			case "ice", "water" -> "diamond";
			case "shadow", "void", "blood", "fire" -> "netherite";
			default -> "wizard";
		};
	}

	static List<String> buffsFor(String element) {
		return switch (element == null ? "" : element) {
			case "fire" -> List.of("strength", "fire_resistance");
			case "ice" -> List.of("resistance");
			case "water" -> List.of("water_breathing", "speed");
			case "stone" -> List.of("resistance", "absorption");
			case "wind" -> List.of("speed", "jump_boost");
			case "storm" -> List.of("haste", "speed");
			case "nature" -> List.of("regeneration");
			case "light" -> List.of("regeneration", "night_vision");
			case "shadow" -> List.of("night_vision", "speed");
			case "void" -> List.of("slow_falling", "resistance");
			case "blood" -> List.of("strength", "regeneration");
			default -> List.of("haste");
		};
	}

	// ------------------------------------------------------------------ the Oracle's reading

	/** Takes the Oracle's ritual plan, keeping only what the game can do; false if it named no working the kind has. */
	public static boolean readPlan(Spell spell, com.google.gson.JsonObject json) {
		if (json == null) return false;
		com.google.gson.JsonObject mc = json.has("minecraft") && json.get("minecraft").isJsonObject() ? json.getAsJsonObject("minecraft") : null;
		if (mc == null) return false;
		String working = str(mc, "working");
		if (working == null || !WORKINGS.get(kind(spell)).contains(working)) return false;
		Spell.RitualPlan local = spell.ritual;
		Spell.RitualPlan plan = new Spell.RitualPlan();
		plan.working = working;
		plan.body = bodyKey(str(mc, "body"));
		if ((working.equals("army") || working.equals("titan") || working.equals("vigil")) && plan.body == null) plan.body = local != null && local.body != null ? local.body : working.equals("titan") ? "golem" : "spirit";
		plan.element = element(str(mc, "element"), local == null ? "arcane" : local.element);
		plan.accent = element(str(mc, "accent"), null);
		plan.material = str(mc, "material");
		if (plan.material != null && !RitualBuild.MATERIALS.contains(plan.material)) plan.material = local == null ? null : local.material;
		plan.mana = str(mc, "mana");
		plan.color = str(mc, "color");
		plan.armor = str(mc, "armor");
		if (plan.armor != null && !ARMORS.contains(plan.armor)) plan.armor = null;
		if (kind(spell).equals("defense") && plan.armor == null) plan.armor = local == null ? "wizard" : local.armor;
		if (mc.has("buffs") && mc.get("buffs").isJsonArray()) {
			for (var b : mc.getAsJsonArray("buffs")) {
				String buff = b.isJsonPrimitive() ? b.getAsString().toLowerCase(Locale.ROOT) : null;
				if (buff != null && BUFFS.contains(buff) && !plan.buffs.contains(buff) && plan.buffs.size() < 4) plan.buffs.add(buff);
			}
		}
		if (kind(spell).equals("defense") && plan.buffs.isEmpty() && local != null) plan.buffs.addAll(local.buffs);
		try {
			plan.minutes = mc.has("minutes") ? Math.max(5, Math.min(20, mc.get("minutes").getAsInt())) : 0;
		} catch (RuntimeException e) {
			plan.minutes = 0;
		}
		if (mc.has("layers") && mc.get("layers").isJsonArray()) {
			for (var el : mc.getAsJsonArray("layers")) {
				if (!el.isJsonObject()) continue;
				com.google.gson.JsonObject lo = el.getAsJsonObject();
				Spell.Layer l = new Spell.Layer();
				try {
					l.part = lo.has("part") ? lo.get("part").getAsInt() : plan.layers.size() + 2;
				} catch (RuntimeException e) {
					l.part = plan.layers.size() + 2;
				}
				l.part = Math.max(2, Math.min(parts(spell), l.part));
				l.kind = str(lo, "kind");
				l.effect = str(lo, "effect");
				l.body = bodyKey(str(lo, "body"));
				l.element = element(str(lo, "element"), null);
				try {
					l.count = lo.has("count") ? Math.max(1, Math.min(6, lo.get("count").getAsInt())) : 0;
				} catch (RuntimeException e) {
					l.count = 0;
				}
				if (validLayer(kind(spell), working, l)) plan.layers.add(l);
			}
		}
		try {
			plan.version = mc.has("version") ? mc.get("version").getAsInt() : 10;
		} catch (RuntimeException e) {
			plan.version = 10;
		}
		plan.rev = str(mc, "rev");
		spell.ritual = plan;
		spell.oracle = json.has("picture") && json.get("picture").isJsonPrimitive() ? json.get("picture").getAsString().trim() : "";
		if (json.has("concept") && json.get("concept").isJsonPrimitive()) spell.effect = json.get("concept").getAsString().trim();
		return true;
	}

	private static boolean validLayer(String kind, String working, Spell.Layer l) {
		if (l.kind == null) return false;
		boolean building = STRUCTURES.contains(working);
		boolean exploring = kind.equals("exploration");
		return switch (l.kind) {
			case "ground" -> !exploring && l.effect != null && GROUNDS.contains(l.effect);
			case "traps" -> building && l.effect != null && TRAPS.contains(l.effect);
			case "guardians" -> l.body != null;
			case "ward" -> !exploring && l.effect != null && WARDS.contains(l.effect);
			case "armor" -> l.effect != null && ARMORS.contains(l.effect) && (working.equals("army") || working.equals("titan") || working.equals("vigil") || working.equals("aegis"));
			case "infuse" -> !building && (l.effect = element(l.effect, l.element)) != null;
			case "amplify" -> l.effect != null && AMPLIFY.contains(l.effect) && !(exploring && l.effect.equals("longer"));
			case "echo" -> kind.equals("attack");
			default -> false;
		};
	}

	private static String str(com.google.gson.JsonObject o, String key) {
		if (!o.has(key) || !o.get(key).isJsonPrimitive()) return null;
		String s = o.get(key).getAsString().trim().toLowerCase(Locale.ROOT);
		return s.isEmpty() || s.equals("none") || s.equals("null") ? null : s;
	}

	private static String element(String e, String otherwise) {
		return e != null && ELEMENTS.contains(e) ? e : otherwise;
	}

	/** A creature named by the Oracle, as one of the game's own bodies, or null. */
	static String bodyKey(String name) {
		if (name == null) return null;
		Conjuring.Body body = Conjuring.bodyByName(name);
		return body == null ? null : body.id();
	}

	// ------------------------------------------------------------------ what the book says

	/** The book's text: the Oracle's picture, then the game's own account of what really happens. */
	public static void describe(Spell spell) {
		String picture = spell.oracle == null ? "" : spell.oracle.trim();
		String really = account(spell);
		spell.description = picture.isEmpty() ? really : picture + " " + really;
		if (spell.effect == null || spell.effect.isBlank()) spell.effect = workingName(working(spell));
	}

	public static String workingName(String w) {
		return switch (w) {
			case "meteor_shower" -> "Meteor Shower";
			case "black_hole" -> "Black Hole";
			case "tendril_field" -> "Field of Tendrils";
			case "blood_moon" -> "Blood Moon";
			case "sky_lances" -> "Lances from the Sky";
			case "tidal_wave" -> "Tidal Wave";
			default -> Character.toUpperCase(w.charAt(0)) + w.substring(1).replace('_', ' ');
		};
	}

	/** What the ritual really does, part by part, written by the game so the book never promises more. */
	public static String account(Spell spell) {
		StringBuilder sb = new StringBuilder();
		int n = parts(spell);
		sb.append("A ritual of ").append(n).append(" parts, channelled for ").append(channelTicks(n) / 20).append(" seconds: hold still with your wand raised.");
		sb.append(" First, ").append(partName(spell, 0)).append(' ').append(workingText(spell)).append('.');
		if (spell.ritual != null) {
			for (Spell.Layer l : spell.ritual.layers) {
				String t = layerText(spell, l);
				if (t.isEmpty()) continue;
				sb.append(' ').append(l.part == n ? "Last, " : "Then ").append(partName(spell, l.part - 1)).append(' ').append(t).append('.');
			}
		}
		int secs = seconds(spell);
		String pool = pool(spell).label;
		if (kind(spell).equals("exploration")) {
			sb.append(" What it makes stays for good.");
		} else if (kind(spell).equals("conjuration")) {
			sb.append(" It stands ").append(minutes(spell)).append(" minutes, and you are told a minute before it fades; cast it again while it stands and its time begins anew.");
		} else {
			sb.append(" It lasts ").append(secs >= 120 ? (secs / 60) + " minutes" : secs + " seconds").append(".");
		}
		if (secs > 0) sb.append(" While it lasts, your ").append(pool).append(" reserve holds half as much.");
		if (kind(spell).equals("attack")) sb.append(" It scars the land it strikes: some blocks fall loose, others are lost.");
		sb.append(" Costs ").append(Math.round(manaShare(spell) * 100)).append("% of your ").append(pool).append(" reserve; ready again after ").append(cooldownSeconds(spell) / 60).append(" minutes.");
		if (RitualCast.attireRequired) sb.append(" Wear a wizard's hat, robe or boots to cast it.");
		sb.append(" Broken off, what was finished stays, and the rest is lost.");
		return sb.toString();
	}

	private static String partName(Spell spell, int index) {
		if (index < 0 || index >= parts(spell)) return "it";
		String label = spell.parts.get(index).label;
		return label == null || label.isBlank() ? "it" : label;
	}

	private static String creatureName(String body, int count) {
		String one = body == null ? "spirit" : switch (body) {
			case "serpent" -> "serpent";
			case "swordsman" -> "swordsman";
			case "spearman" -> "spearman";
			case "insect" -> "giant bee";
			case "undead" -> "risen dead";
			case "golem" -> "golem";
			default -> body;
		};
		if (count == 1) return one;
		return switch (one) {
			case "wolf" -> "wolves";
			case "fox" -> "foxes";
			case "swordsman" -> "swordsmen";
			case "spearman" -> "spearmen";
			case "risen dead" -> "risen dead";
			default -> one.endsWith("s") ? one : one + "s";
		};
	}

	private static String elementAdj(String e) {
		return e == null ? "" : switch (e) {
			case "fire" -> "fire ";
			case "ice" -> "frost ";
			case "water" -> "tide ";
			case "stone" -> "stone ";
			case "wind" -> "wind ";
			case "storm" -> "storm ";
			case "nature" -> "thorned ";
			case "light" -> "radiant ";
			case "shadow" -> "shadow ";
			case "void" -> "void ";
			case "blood" -> "blood ";
			default -> "";
		};
	}

	/** How far out a drain reaches from where it begins. */
	public static int drainReach(Spell spell) {
		return (hasLayer(spell, "amplify", "wider") || spell.hasCharge("Maxima")) ? 32 : 24;
	}

	public static int armySize(Spell spell) {
		int n = parts(spell);
		return (n <= 2 ? 6 : n == 3 ? 8 : 10) + (spell.hasCharge("Sparsus") ? 2 : 0);
	}

	public static int radius(Spell spell) {
		int r = switch (working(spell)) {
			case "black_hole" -> 10;
			case "sanctuary" -> 14;
			case "bastion" -> 9;
			case "aegis", "vigil" -> 8;
			default -> 14;
		};
		if (hasLayer(spell, "amplify", "wider")) r = (int) Math.round(r * 1.35);
		if (spell.hasCharge("Maxima")) r += 3;
		return r;
	}

	private static String workingText(Spell spell) {
		String w = working(spell);
		String built = " of " + RitualBuild.materialLabel(spell);
		String body = spell.ritual == null ? null : spell.ritual.body;
		String el = elementAdj(element(spell));
		int r = radius(spell);
		return switch (w) {
			case "barrage" -> "is cast again and again over " + r + " blocks around where you look, at every foe it finds";
			case "meteor_shower" -> "calls a meteor shower down over " + r + " blocks around where you look";
			case "firestorm" -> "sets a firestorm raging over " + r + " blocks around where you look: waves of flame and falling fire";
			case "thunderstorm" -> "brings a thunderstorm over " + r + " blocks around where you look, lightning striking foes again and again";
			case "blizzard" -> "settles a blizzard over " + r + " blocks around where you look, freezing and slowing everything in it, spikes of ice bursting up";
			case "earthquake" -> "shakes the ground for " + r + " blocks around where you look, cracking it open beneath your foes";
			case "tidal_wave" -> "sends wave after wave rolling through " + r + " blocks around where you look, geysers throwing foes high";
			case "black_hole" -> "opens a black hole where you look that drags in creatures and tears loose blocks for " + r + " blocks around, crushing what reaches it";
			case "cyclone" -> "spins up a cyclone where you look that hurls foes about and pulls them in";
			case "tendril_field" -> "raises a field of " + el + "tendrils over " + r + " blocks around where you look, dragging foes down and holding them";
			case "blood_moon" -> "bleeds every foe within " + r + " blocks of where you look, again and again, and their blood mends you";
			case "sky_lances" -> "drives lances of light down from the sky onto the foes within " + r + " blocks of where you look, and a flare blinds them";
			case "army" -> "calls up an army of " + armySize(spell) + " " + el + creatureName(body, 2) + " that fight for you";
			case "titan" -> "raises one towering " + el + creatureName(body, 1) + ", three times the height of its kind, that fights for you";
			case "aegis" -> "clads you and the friends beside you in " + armorLabel(spell) + " armor of light, with " + buffText(spell);
			case "sanctuary" -> "makes a sanctuary " + r + " blocks around you: hostile creatures are driven out, and those that linger are unmade; your friends inside mend";
			case "bastion" -> "raises a ward " + r + " blocks around you that hostile creatures cannot cross and arrows cannot pass";
			case "vigil" -> "calls " + (2 + Math.min(2, parts(spell) - 2)) + " " + el + creatureName(body, 2) + " to stand guard over you, taking blows meant for you";
			case "keep" -> "raises a keep" + built + " around you: high walls, a tower at each corner, a gate on a lever, and a lit courtyard inside";
			case "tower" -> "raises a great tower" + built + " where you look, with a stair inside and a lookout at the top";
			case "bridge" -> "throws a great bridge" + built + " out the way you face, up to 40 blocks, railed and lit";
			case "rampart" -> "rings you with a rampart" + built + ", " + r + " blocks out, with a gate on a lever";
			case "grove" -> kind(spell).equals("exploration") ? "plants a grove of trees around where you look, grown at once" : "raises a forest of great trees around where you look, standing for a while";
			case "house" -> "builds a small house" + built + " where you look: a door, windows, a bed, a crafting table, a chest and a lantern";
			case "tunnel" -> "bores a tunnel 3 wide and 4 high, 25 blocks the way you face, lit as it goes";
			case "stairway" -> "cuts a lit stairway down the way you face, 30 steps deep";
			case "wall" -> "raises a wall" + built + " 3 high across the way you face, 21 blocks long";
			case "clearing" -> "clears and levels the land " + r + " blocks around where you look, its plants and stone gathered for you";
			case "drain" -> kind(spell).equals("exploration")
					? "drains the lake of water or lava where you look for good, up to " + drainReach(spell) + " blocks out, damming what lies beyond"
					: "turns the lake of water or lava where you look, up to " + drainReach(spell) + " blocks out, into tinted glass you walk straight through, until the ritual fades and it trickles back";
			default -> "works its magic";
		};
	}

	private static String armorLabel(Spell spell) {
		String a = spell.ritual == null || spell.ritual.armor == null ? "wizard" : spell.ritual.armor;
		for (Spell.Layer l : spell.ritual == null ? List.<Spell.Layer>of() : spell.ritual.layers) if ("armor".equals(l.kind) && l.effect != null) a = l.effect;
		return switch (a) {
			case "netherite" -> "netherite";
			case "gold" -> "golden";
			case "diamond" -> "diamond";
			case "iron" -> "iron";
			default -> "a wizard's";
		};
	}

	private static String buffText(Spell spell) {
		List<String> b = spell.ritual == null ? List.of() : spell.ritual.buffs;
		if (b.isEmpty()) return "its strength";
		List<String> names = new ArrayList<>();
		for (String s : b) names.add(s.replace('_', ' '));
		return String.join(", ", names) + " while it lasts";
	}

	private static String layerText(Spell spell, Spell.Layer l) {
		String w = working(spell);
		return switch (l.kind == null ? "" : l.kind) {
			case "ground" -> switch (l.effect) {
				case "strike" -> "makes the ground strike foes with lightning";
				case "burn" -> "sets the ground burning under foes";
				case "freeze" -> "freezes the ground: foes on it slow and frost over";
				case "snare" -> "makes the ground grasp at foes and hold them";
				case "slow" -> "floods the ground so foes wade slowly";
				case "heal" -> "makes the ground mend you and your friends";
				case "poison" -> "poisons the ground under foes";
				case "thorns" -> "grows thorns that cut foes who move through them";
				case "quake" -> "keeps the ground trembling under foes, staggering them";
				case "repel" -> "sends gusts that throw foes back out of it";
				case "drain" -> "drinks from foes on the ground and gives it to you";
				case "light" -> "lights the ground, searing the undead";
				default -> "";
			};
			case "traps" -> switch (l.effect) {
				case "lava_moat" -> "digs a ravine of lava around it" + ("keep".equals(w) || "rampart".equals(w) ? ", lined with trapdoors over the fire and crossed only at the gate" : "");
				case "water_magma" -> "rings it with a moat of water over magma, whose bubbles drag foes under";
				case "powder_snow" -> "hides pits of powder snow around it";
				case "charged_floor" -> "charges the ground around it, so foes that step on it are struck";
				case "thorn_hedge" -> "grows a hedge of thorn bushes around it";
				case "spikes" -> "sets spikes of stone around it";
				case "pit" -> "opens pits around it, for foes to fall into";
				default -> "";
			};
			case "guardians" -> {
				int c = l.count > 0 ? l.count : 2;
				yield "sets " + c + " " + elementAdj(l.element) + creatureName(l.body, c) + " to guard it" + (Ritual.structure(spell) || "sanctuary".equals(w) || "bastion".equals(w) ? ", never straying far from it" : "");
			}
			case "ward" -> switch (l.effect) {
				case "deflect" -> "turns arrows and other missiles aside";
				case "repel" -> "keeps hostile creatures from crossing into it";
				case "conceal" -> "hides those inside it from sight";
				case "glow" -> "makes foes near it glow, so none can hide";
				case "contain" -> "walls foes in, so none can flee it";
				default -> "";
			};
			case "armor" -> "clads " + ("aegis".equals(w) ? "you" : "them") + " in " + l.effect + " armor";
			case "infuse" -> switch (w) {
				case "aegis" -> "adds " + String.join(" and ", buffsFor(l.effect)).replace('_', ' ') + (l.effect.equals("fire") ? ", and your blows burn" : "");
				default -> "fills them with " + l.effect + ("fire".equals(l.effect) ? ": their blows set foes alight" : "ice".equals(l.effect) ? ": their blows freeze" : "");
			};
			case "amplify" -> switch (l.effect) {
				case "wider" -> "makes it larger";
				case "longer" -> "makes it last longer";
				default -> "makes it fiercer";
			};
			case "echo" -> "makes it strike a second time when the first has passed";
			default -> "";
		};
	}
}
