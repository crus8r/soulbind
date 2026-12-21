package com.omnispell.spell;

import com.omnispell.Omnispell;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a combat spell really does in the game, worked out from the game's own rules rather than from what the
 * Oracle wrote: how it travels, what form it takes, its numbers in hearts and seconds, the reserve it draws on
 * and every toggle it switches on. Used to check the Oracle's work.
 */
public final class Mechanics {
	private Mechanics() {
	}

	static String hearts(double websiteValue) {
		return halves(websiteValue * Omnispell.CONFIG.valueScale / 2.0);
	}

	static String halves(double h) {
		return String.format(Locale.ROOT, h == Math.floor(h) ? "%.0f" : "%.1f", h) + " heart" + (h == 1 ? "" : "s");
	}

	private static String seconds(double turns) {
		return String.format(Locale.ROOT, "%.0f", turns * Omnispell.CONFIG.turnSeconds) + "s";
	}

	/** How an attack leaves the wand, by the same rules casting uses. */
	public static String delivery(Spell spell) {
		String weapon = Weapons.kind(spell);
		String bow = Weapons.ranged(spell), blade = Weapons.melee(spell);
		if (bow != null && blade != null) return (bow.equals("bow") ? "three magic arrows" : "a magic arrow") + ", then the wand becomes a " + blade + " for a while (each strike carries the spell)";
		if (weapon != null) return weapon.equals("bow") ? "three magic arrows, then the spell" : weapon.equals("arrow") ? "a magic arrow, then the spell" : "the wand becomes a " + weapon + " for a while (each strike carries the spell)";
		if (Surges.wallAttack(spell)) return "a wall that rolls forward";
		if (Beams.piercing(spell)) return "a beam that pierces everything in line";
		String other = Deliveries.of(spell);
		if (other != null) return switch (other) {
			case "touch" -> "a touch at arm's reach";
			case "seeker" -> "a seeking bolt that curves after the nearest foe ahead";
			case "volley" -> "a volley of three bolts";
			case "nova" -> "a ring bursting out from you";
			case "orbit" -> "orbs circling you";
			case "field" -> "a lingering field where it lands";
			case "rune" -> "a rune laid on the ground";
			case "breath" -> "a breath of its element held out in front of you";
			case "boomerang" -> "a spinning blade that flies out and comes back";
			case "ricochet" -> "a bolt that bounces from foe to foe";
			case "rain" -> "a rain of shards";
			default -> "spikes erupting from the ground in a line";
		};
		String planned = spell.planned("delivery");
		String form = AttackForms.commandForm(spell);
		if ("shockwave".equals(planned) || (planned == null && Conjuring.sonic(spell) && (spell.hasCharge("Sparsus") || "area".equals(planned) || "burst".equals(form) || "blast".equals(form))))
			return Conjuring.sonic(spell) ? "a shockwave of sound in front of you" : "a wave rolling out in front of you that throws back everything it reaches";
		String kind = Beams.storm(spell) ? "a lightning bolt" : Conjuring.sonic(spell) ? "rings of sound" : "a bolt";
		if (spell.hasCharge("Sparsus") || "area".equals(planned)) kind += " that bursts over everything near where it lands";
		return kind;
	}

	private static String toggle(String text) {
		String[] p = text.split(":");
		String id = p[0].trim();
		String v = p.length > 1 ? p[1].trim() : "";
		String d = p.length > 2 ? seconds(parse(p[2])) : "";
		return switch (id) {
			case "summoned_creature" -> "a creature (" + (p.length > 3 ? p[3].replace('_', ' ') : "conjured") + ")";
			case "chain_lightning" -> "chains " + v + "% to more foes";
			case "bleed" -> "bleeding";
			case "life_siphon" -> "heals you " + v + "% of damage dealt";
			default -> id.replace('_', ' ') + (v.isEmpty() || v.equals("1") ? "" : " " + v) + (d.isEmpty() ? "" : " for " + d);
		};
	}

	private static double parse(String s) {
		try {
			return Double.parseDouble(s);
		} catch (NumberFormatException e) {
			return 0;
		}
	}

	// ----- the book's account, for spells the game describes itself -----

	/**
	 * What a spell does here, in the book's own words: how it travels, how hard it hits or how much it gives and
	 * for how long, what it leaves behind and what its toggles do. Worked out from the same rules the cast uses, so
	 * a spell's description never promises more than happens.
	 */
	public static String account(Spell spell) {
		Spell.EffectCode code = spell.code;
		StringBuilder sb = new StringBuilder();
		switch (spell.type == null ? "" : spell.type) {
			case "attack" -> {
				String how = delivery(spell);
				double base = code.primaryValue > 0 ? code.primaryValue : spell.tier * 10.0;
				String hit = hearts(base);
				String other = Deliveries.of(spell);
				if (other != null) sb.append(otherWay(spell, other, base));
				else if (how.startsWith("the wand") || how.contains(", then")) sb.append(Character.toUpperCase(how.charAt(0))).append(how.substring(1)).append(". Each hit is about ").append(hit).append('.');
				else sb.append("It goes out as ").append(how).append(", hitting for about ").append(hit).append('.');
				String forms = AttackForms.describe(spell);
				if (!forms.isEmpty()) sb.append(' ').append(forms);
				String left = left(code.status);
				double lasts = "float".equals(code.status) ? Math.min(Math.max(1, code.duration), 0.6) : Math.max(1, code.duration);
				if (left != null) sb.append(" What survives ").append(left).append(" for ").append(secondsWord(lasts))
						.append(" (fully the weak, less the strong, never bosses).");
			}
			case "defense" -> {
				sb.append(Defenses.describe(spell));
				if (Defenses.wards(spell)) sb.append(" About ").append(hearts(code.primaryValue)).append(Defenses.healing(spell) ? " of healing" : " of extra hearts")
						.append(", lasting about ").append(secondsWord(Math.max(2, code.duration))).append('.');
				else if (!Defenses.controls(spell)) sb.append(" It lasts about ").append(secondsWord(Math.max(2, code.duration))).append('.');
			}
			case "conjuration" -> {
				String[] summoned = summoned(spell);
				sb.append(Conjuring.describe(spell, summoned == null || summoned.length < 4 ? null : summoned[3]));
				if (Masonry.structure(spell) == null && !Conjuring.effigy(spell) && Sentries.of(spell) == null) {
					double damage = number(summoned, 1, code.primaryValue > 0 ? code.primaryValue : spell.tier * 6.0);
					double turns = number(summoned, 2, Math.max(3, code.duration));
					if (spell.hasCharge("Maxima") && !spell.hasCharge("Sparsus")) turns *= 0.6;
					if (spell.hasCharge("Minima")) turns *= 1.3;
					if (spell.hasCharge("Duratus")) turns *= 1.6;
					sb.append(" It stays about ").append(secondsWord(Math.round(turns))).append(", striking for about ").append(hearts(damage)).append(" a blow.");
				}
			}
			default -> {
				return String.join(" ", explain(spell));
			}
		}
		String toggles = togglesText(spell);
		if (!toggles.isEmpty()) sb.append(' ').append(toggles);
		return sb.toString().trim();
	}

	private static String secondsWord(double turns) {
		long s = Math.round(turns * Omnispell.CONFIG.turnSeconds);
		return s + " second" + (s == 1 ? "" : "s");
	}

	/** The book's words for an attack that reaches its foes some other way than a bolt. */
	private static String otherWay(Spell spell, String way, double base) {
		String full = hearts(base);
		return switch (way) {
			case "touch" -> "It lands on what you touch, at arm's reach (about four blocks), hitting for about " + hearts(base * Deliveries.share("touch")) + ", a quarter harder than a bolt.";
			case "seeker" -> "It goes out as a seeking bolt that curves after the nearest foe ahead of you, even when your aim is off, hitting for about " + full + ".";
			case "volley" -> "It goes out as a volley of three bolts, fanned at up to three foes ahead of you, each hitting for about " + hearts(base * Deliveries.share("volley")) + ".";
			case "nova" -> "It bursts out from you in a ring about " + Math.round(Deliveries.novaRadius(spell)) + " blocks wide, hitting everything around you: the nearest for about " + full + ", the rest for about " + hearts(base * 0.75) + ".";
			case "orbit" -> "Orbs of its element circle you for " + secondsWord(Deliveries.orbitSeconds(spell) / Omnispell.CONFIG.turnSeconds) + ", striking any hostile creature that comes close for about " + hearts(base * Deliveries.share("orbit")) + " (each at most every second and a half).";
			case "field" -> {
				String form = AttackForms.commandForm(spell);
				yield "It leaves a field about " + Math.round(Deliveries.fieldRadius(spell)) + " blocks wide where it lands, lingering " + secondsWord(Deliveries.fieldSeconds(spell) / Omnispell.CONFIG.turnSeconds)
						+ ": every hostile creature inside is struck for about " + hearts(base * Deliveries.share("field")) + " every second"
						+ ("pull".equals(form) || "slam".equals(form) ? ", and all of them are dragged toward its heart." : ".");
			}
			case "rune" -> "It lays a rune on the ground where you aim (three at most). For about " + secondsWord(Deliveries.runeSeconds(spell) / Omnispell.CONFIG.turnSeconds)
					+ " it waits; the first hostile creature to step on it takes about " + full + ", and those beside it half as much.";
			case "breath" -> "It pours out of the wand for two seconds in a cone about " + Math.round(Barrages.breathReach(spell)) + " blocks long that turns as you turn, hitting everything in it for about " + hearts(base * Deliveries.share("breath")) + " up to " + Barrages.BREATHS + " times.";
			case "boomerang" -> "It spins out along your aim and back to your hand, hitting everything it passes for about " + hearts(base * Deliveries.share("boomerang")) + " each way.";
			case "ricochet" -> "It strikes one foe for about " + hearts(base * Deliveries.share("ricochet")) + " and bounces on to up to " + Barrages.bounces(spell) + " more hostile creatures near it, a little weaker each time.";
			case "rain" -> "Shards rain down for three seconds over a patch about " + Math.round(Barrages.rainRadius(spell) * 2) + " blocks across where you aim, each hitting a hostile creature beneath for about " + hearts(base * Deliveries.share("rain")) + ".";
			default -> Deliveries.eruptionOf(AttackForms.element(spell)) + " from the ground in a line toward what you aim at, one after another, striking everything along it for about " + full + " and tossing it up.";
		};
	}

	/** What a status leaves the survivor, in words; null for none, and for the slowing and weakening the form's own words already say. */
	private static String left(String status) {
		if (status == null) return null;
		return switch (status) {
			case "fear" -> "runs from you";
			case "charm" -> "is charmed, turning on the nearest other monster instead of you";
			case "confusion" -> "is confused, attacking whatever is nearest that is not you";
			case "stun" -> "is stunned";
			case "poison" -> "is poisoned";
			case "distracted" -> "loses interest in you";
			case "wither" -> "withers, its health draining";
			case "mark" -> "is marked: every blow lands on it a third harder";
			case "heavy" -> "is made heavy: it falls like a stone and cannot leap, and a flyer sinks";
			case "float" -> "floats helplessly up into the air";
			case "glow" -> "glows, seen through walls";
			case "burn" -> "burns";
			case "blind" -> "is blinded and loses track of you";
			default -> null;
		};
	}

	/** The conjuration's own "summoned_creature:DAMAGE:DURATION:NAME", split, or null. */
	private static String[] summoned(Spell spell) {
		for (String m : spell.code.modifiers) if (m.startsWith("summoned_creature")) return m.split(":");
		return null;
	}

	private static double number(String[] parts, int at, double fallback) {
		if (parts == null || parts.length <= at) return fallback;
		double v = parse(parts[at].trim());
		return v > 0 ? v : fallback;
	}

	/** The toggles a cast switches on, plainly: "For 15 seconds after the cast, ...". */
	static String togglesText(Spell spell) {
		java.util.Map<Long, List<String>> byTime = new java.util.LinkedHashMap<>();
		for (String text : spell.code.modifiers) {
			String[] p = text.split(":");
			String id = p[0].trim().toLowerCase(Locale.ROOT);
			if (id.isEmpty() || id.equals("summoned_creature")) continue;
			double v = p.length > 1 ? parse(p[1].trim()) : 1;
			long turns = Math.max(1, Math.round(p.length > 2 ? parse(p[2].trim()) : 1));
			byTime.computeIfAbsent(turns, k -> new ArrayList<>()).add(id.equals("counter_spell") && !"attack".equals(spell.type) ? Math.round(v) + "% of monsters' special attacks on you come to nothing" : toggleText(id, v));
		}
		StringBuilder sb = new StringBuilder();
		for (var e : byTime.entrySet()) {
			if (sb.length() > 0) sb.append(' ');
			sb.append("For ").append(secondsWord(e.getKey())).append(" after the cast, ").append(String.join(", and ", e.getValue())).append('.');
		}
		return sb.toString();
	}

	private static String toggleText(String id, double value) {
		String v = String.format(Locale.ROOT, "%.0f", value);
		if (id.endsWith("_resistance")) return "you take " + v + "% less " + id.substring(0, id.length() - "_resistance".length()) + " damage";
		return switch (id) {
			case "damage_amplify", "elemental_surge" -> "your spells deal " + v + "% more damage";
			case "critical_strike" -> "a " + v + "% chance of a double hit";
			case "multi_strike" -> "a " + v + "% chance to strike twice";
			case "spell_echo" -> "a " + v + "% chance your spell's hit lands again, half as hard, a moment later";
			case "life_siphon" -> v + "% of the damage you deal heals you";
			case "chain_lightning" -> "your hits leap on to more foes nearby";
			case "bleed" -> "what you hit bleeds";
			case "armor_pierce" -> "your hits go through armour";
			case "execute" -> v + "% more damage to foes below a third of their health";
			case "berserker" -> v + "% more damage while you are below a third of your health";
			case "momentum" -> "each spell you cast in a row hits " + v + "% harder";
			case "overcharge" -> "your next hit is " + v + "% stronger";
			case "gambit" -> "your spells spend some of your health to hit harder";
			case "phantom_strike" -> "more damage to foes behind a shield of extra hearts";
			case "flare" -> v + "% more damage to foes that are on fire";
			case "shatter" -> v + "% more damage to foes that are slowed or frozen";
			case "aftermath" -> "whatever you slay bursts, hurting hostile creatures beside it for about " + hearts(value);
			case "harvest" -> "each foe you slay gives back " + v + "% of every mana";
			case "quickstep" -> "each spell you cast gives you a burst of speed";
			case "wind_shear" -> v + "% more damage to foes in the air";
			case "conduct" -> v + "% more damage to foes that are wet";
			case "counter_spell" -> "what you hit cannot use its special attacks for a while";
			case "damage_reflection" -> v + "% of each blow you take is turned back on the attacker";
			case "thorns" -> "attackers are hurt back";
			case "evasion" -> "a " + v + "% chance to dodge a blow";
			case "fortify" -> "each blow you take is smaller";
			case "regeneration" -> "you regenerate";
			case "absorb_heal" -> v + "% of each blow you take heals you";
			case "mana_shield" -> v + "% of each blow is paid from your Barrier instead";
			case "last_stand" -> "you survive one killing blow";
			case "shield_overcharge" -> "your shields of extra hearts are " + v + "% stronger";
			case "poison_immunity" -> "poison cannot touch you";
			case "stun_immunity" -> "nothing can stun you";
			case "cleanse" -> "harmful effects on you are cleared";
			case "true_sight" -> "you see in the dark, and hostile and hidden creatures nearby glow";
			case "arcane_anchor" -> "effects on you wear off sooner";
			case "haste" -> "your next spell is ready almost at once";
			case "fortune" -> "you are luckier";
			case "soul_link" -> v + "% of what your creatures deal comes back to you as life";
			case "cooldown_reduction", "mana_efficiency" -> "your spells are ready sooner";
			case "spell_vampirism" -> "each hit makes your spells ready sooner";
			case "debuff_extend" -> "what you inflict lasts longer";
			default -> id.replace('_', ' ');
		};
	}

	/** The spell, plainly: one line each for how it is cast and what it does. */
	public static List<String> explain(Spell spell) {
		List<String> out = new ArrayList<>();
		Spell.EffectCode code = spell.code;
		var pool = Casting.poolOf(spell);
		String cost = "defense".equals(spell.type) ? "paying for what it gives" : Math.round(Casting.manaCost(spell)) + " mana";
		out.add("Tier " + spell.tier + " " + spell.type + ", draws on " + (pool == null ? "nothing" : pool.label) + " (" + cost + "), cooldown about "
				+ Math.round(Casting.cooldownTurns(spell) * Omnispell.CONFIG.turnSeconds * ("attack".equals(spell.type) ? 0.7 : 1.0)) + "s.");
		switch (spell.type) {
			case "attack" -> {
				out.add("Travels as " + delivery(spell) + "; element " + AttackForms.element(spell) + ".");
				out.add("Hits for about " + hearts(code.primaryValue > 0 ? code.primaryValue : spell.tier * 10.0) + ".");
				String forms = AttackForms.describe(spell);
				if (!forms.isEmpty()) out.add(forms);
			}
			case "defense" -> out.add(Defenses.describe(spell) + (Defenses.wards(spell) ? " Amount about " + hearts(code.primaryValue) + ", lasting about " : " Lasting about ") + seconds(Math.max(2, code.duration)) + ".");
			case "conjuration" -> {
				String name = null;
				for (String m : code.modifiers) if (m.startsWith("summoned_creature")) {
					String[] p = m.split(":");
					if (p.length > 3) name = p[3];
				}
				out.add(Conjuring.describe(spell, name));
			}
			default -> {
				switch (code.type) {
					case "heal" -> out.add("Heals you about " + hearts(code.primaryValue) + ".");
					case "shield" -> out.add("Gives you a shield of about " + hearts(code.primaryValue) + " for " + seconds(Math.max(1, code.duration)) + ".");
					case "buff", "utility" -> out.add("Strengthens you for " + seconds(Math.max(2, code.duration)) + (code.secondary == null ? (code.modifiers.isEmpty() ? ": more spell damage (" + Math.round(code.primaryValue) + "%)" : "") : ": " + code.secondary.replace('_', ' ')) + ".");
					case "damage" -> out.add("Strikes what you look at for about " + hearts(code.primaryValue) + ".");
					default -> out.add("Works on what you look at" + (spell.hasCharge("Sparsus") ? " and everything near it" : "") + ": "
							+ (code.status == null || code.status.equals("none") || code.status.equals("null") ? "weakened and slowed" : code.status) + " for " + seconds(Math.max(1, code.duration))
							+ " (fully on weak creatures, less on strong, never bosses).");
				}
				if (!"buff".equals(code.type) && code.secondary != null) out.add("Also: " + code.secondary.replace('_', ' ') + ".");
			}
		}
		if ("attack".equals(spell.type) && code.status != null && !code.status.equals("none") && !code.status.equals("null")) out.add("Leaves it " + code.status + " for " + seconds(Math.max(1, code.duration)) + ".");
		List<String> toggles = new ArrayList<>();
		for (String m : code.modifiers) if (!m.startsWith("summoned_creature")) toggles.add(toggle(m));
		if (!toggles.isEmpty()) out.add("Toggles: " + String.join(", ", toggles) + ".");
		return out;
	}
}
