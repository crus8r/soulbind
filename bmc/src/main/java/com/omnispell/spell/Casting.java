package com.omnispell.spell;

import com.google.gson.JsonArray;
import com.omnispell.Omnispell;
import com.omnispell.item.WandItem;
import com.omnispell.item.WandParts;
import com.omnispell.player.PlayerData;
import com.omnispell.player.PlayerStore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Casting a spell from a wand: cooldowns, dark-magic corruption, and handing over to the right effects. */
public final class Casting {
	private record Cooldown(long start, long ready) {
	}

	private static final Map<UUID, Map<String, Cooldown>> COOLDOWNS = new HashMap<>();

	private Casting() {
	}

	private static final Map<UUID, Long> BOLT_READY = new HashMap<>();
	/** Until when a player's kills count as made by fire magic, so the meat comes off cooked. */
	private static final Map<UUID, Long> FIRE_UNTIL = new HashMap<>();

	public static boolean fireMagicActive(ServerPlayer player) {
		return FIRE_UNTIL.getOrDefault(player.getUUID(), 0L) > Tasks.now();
	}
	/** Force mana per bolt: a full starting reserve is twelve bolts, then about one every ten seconds. */
	public static final double BOLT_COST = 5.0;

	/** What the wand's plain bolt costs in Force: the Warden's heart's sonic bolt costs a third as much. */
	public static double boltCost(com.omnispell.item.WandParts.Core core) {
		return core != null && core.has("warden") ? BOLT_COST / 3.0 : BOLT_COST;
	}

	/**
	 * Left-click with a wand: cast the selected spell if it is ready. If the slot is
	 * empty or the spell is still cooling, the wand throws a plain arcane bolt
	 * instead, so a wizard always has something to hit with.
	 */
	public static void primary(ServerPlayer player, ItemStack wand) {
		if (RitualCast.channelling(player)) return; // the wand is busy with a ritual
		// A wand made into a weapon strikes in melee until its enchantment fades.
		if (Weapons.imbued(player)) {
			Weapons.swing(player, wand);
			return;
		}
		int slot = WandItem.selected(wand);
		Spell spell = slot < 0 ? null : WandItem.spell(wand, slot);
		long now = Tasks.now();
		Cooldown cd = spell == null ? null : COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).get(spell.id);
		if (spell != null && (cd == null || cd.ready <= now)) {
			cast(player, wand, slot);
			return;
		}
		if (BOLT_READY.getOrDefault(player.getUUID(), 0L) > now) return;
		// The bolt is a convenience, not a free weapon: each one is paid for from the Force reserve.
		double boltCost = boltCost(WandItem.effectiveCore(wand));
		if (!player.getAbilities().instabuild && com.omnispell.player.Mana.available(player, com.omnispell.player.ManaPool.FORCE) < boltCost) {
			player.omni$sendOverlayMessage(Component.literal("Not enough Force mana for a bolt.").withStyle(ChatFormatting.GRAY));
			BOLT_READY.put(player.getUUID(), now + 12);
			return;
		}
		if (!player.getAbilities().instabuild) com.omnispell.player.Mana.spend(player, com.omnispell.player.ManaPool.FORCE, boltCost);
		BOLT_READY.put(player.getUUID(), now + 12);
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		com.omnispell.item.WandParts.Core core = WandItem.effectiveCore(wand);
		float damage = 2.5f + Math.max(0, core.words - 3) * 0.25f;
		boolean sonic = core.has("warden"); // the Warden's heart: the bolt is a small sonic blast, twice as strong
		if (sonic) damage *= 2;
		net.minecraft.world.phys.Vec3 from = Targeting.hand(player);
		net.minecraft.world.entity.LivingEntity target = Targeting.entity(player, 20);
		net.minecraft.world.phys.Vec3 to = target != null ? target.position().add(0, target.getBbHeight() * 0.6, 0) : Targeting.point(player, 20);
		net.minecraft.world.phys.Vec3 step = to.subtract(from);
		if (sonic) {
			com.omnispell.spell.Sonic.rings(level, from, to, 0x2FA8B8);
		} else {
			int points = Math.max(2, (int) (step.length() * 2));
			for (int i = 1; i <= points; i++) {
				net.minecraft.world.phys.Vec3 at = from.add(step.scale(i / (double) points));
				level.sendParticles(net.minecraft.core.particles.ParticleTypes.WITCH, at.x, at.y, at.z, 1, 0, 0, 0, 0);
			}
			level.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.7f, 1.6f);
		}
		if (target != null) {
			target.omni$hurtServer(level, level.damageSources().indirectMagic(player, player), damage);
			if (core.has("egg")) DragonEgg.breath(player, target.position()); // the Dragon Egg's breath follows the bolt too
			if (sonic) com.omnispell.item.CoreAbilities.wardenHit(player, target); // and the Warden's heart throws back and blinds
		}
	}

	public static void cast(ServerPlayer player, ItemStack wand, int slot) {
		Spell spell = WandItem.spell(wand, slot);
		if (spell == null) {
			player.omni$sendOverlayMessage(Component.literal("No spell in slot " + (slot + 1) + ". Open your book to equip one."));
			return;
		}
		if (RitualCast.channelling(player)) {
			player.omni$sendOverlayMessage(Component.literal("You are channelling a ritual.").withStyle(ChatFormatting.GRAY));
			return;
		}
		if (spell.isRitual()) {
			RitualCast.begin(player, wand, spell);
			return;
		}
		if (spell.isExploration()) {
			SpellCrafting.rederiveLoose(spell); // a wand's older copy of Terra Disintegro bores through, as it should
			SpellCrafting.shapeByBase(spell); // and of Silk + Attract is the grapple it should be
		}
		long now = Tasks.now();
		if (WandItem.warding(player) && com.omnispell.item.CoreAbilities.holding(player, "warden")) {
			player.omni$sendOverlayMessage(Component.literal("Lower the ward to cast.").withStyle(ChatFormatting.GRAY));
			return;
		}
		Map<String, Cooldown> cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
		Cooldown cd = cooldowns.get(spell.id);
		if (cd != null && cd.ready > now) {
			player.omni$sendOverlayMessage(Component.literal(spell.label() + " — " + String.format("%.1fs", (cd.ready - now) / 20.0)).withStyle(ChatFormatting.GRAY));
			return;
		}

		double cost = manaCost(spell);
		com.omnispell.player.ManaPool pool = poolOf(spell);
		boolean forbidden = spell.forbidden();
		// Full corruption: a forbidden spell short of mana tears it from every other reserve.
		if (forbidden && pool != null && !player.getAbilities().instabuild && com.omnispell.player.Corruption.full(player)
				&& com.omnispell.player.Mana.available(player, pool) < Math.max(cost, 5)) {
			com.omnispell.player.Corruption.overdraw(player, pool);
		}
		if (cost > 0 && pool != null && !player.getAbilities().instabuild && com.omnispell.player.Mana.available(player, pool) < cost) {
			player.omni$sendOverlayMessage(Component.literal("Not enough " + pool.label + " mana for " + spell.label() + " (" + (int) Math.ceil(cost) + " needed).").withStyle(ChatFormatting.GRAY));
			return;
		}

		Cast cast = new Cast(player, wand, spell);

		Modifiers.noteCast(player);
		Guards.onCast(player);
		if ("fire".equals(spell.code.element) || "fire".equals(spell.element)) FIRE_UNTIL.put(player.getUUID(), now + (spell.isExploration() ? 500 : 100));
		boolean done;
		if (discount(spell) < 1) com.omnispell.player.Mana.DISCOUNT.set(discount(spell));
		try {
			done = spell.isExploration() ? ExploreEffects.cast(cast) : Weapons.cast(cast) || CombatEffects.cast(cast);
			if (done && spell.isExploration()) Wonders.afterCast(cast); // a spell may carry a second working
			if (done && spell.isExploration()) Beams.afterExplore(cast); // lightning that moves you lands with a discharge
		} catch (Exception e) {
			Omnispell.LOG.error("Spell {} failed", spell.id, e);
			cast.failure = "The spell unravels. (An error was logged.)";
			done = false;
		} finally {
			com.omnispell.player.Mana.DISCOUNT.set(1.0);
		}
		if (!done) {
			player.omni$sendOverlayMessage(Component.literal(cast.failure == null ? "Nothing happens." : cast.failure).withStyle(ChatFormatting.RED));
			player.level().playSound(null, player.blockPosition(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 0.5f, 1.6f);
			return;
		}
		if (cost > 0 && pool != null && !player.getAbilities().instabuild) com.omnispell.player.Mana.spend(player, pool, cost);
		if (forbidden) com.omnispell.player.Corruption.onCast(player, spell);
		setCooldown(cast, cooldowns, now, cast.cooldownFactor);
		String screen = spell.visual.screenEffect;
		if (screen != null && !screen.equals("none")) {
			net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player,
					new com.omnispell.net.OmniNet.ScreenFx(screen, spell.visual.intensity, Fx.color(spell.visual.color1)));
		}
		PlayerStore.syncVitals(player);
	}

	/** The website's cooldown in turns for a spell of this tier and type. */
	/** The reserve a spell mostly draws on. Shown as a coloured pip on its square. Null for spells that only have a cooldown. */
	public static com.omnispell.player.ManaPool poolOf(Spell spell) {
		if (spell == null || spell.type == null) return null;
		if (spell.isRitual()) return Ritual.pool(spell);
		if (spell.isExploration()) {
			return switch (spell.toggle == null ? "" : spell.toggle) {
				case "invisibility", "fade", "camouflage", "silent_step", "teleport", "phase" -> com.omnispell.player.ManaPool.PHASE;
				case "stun", "trap", "golem", "guardian" -> com.omnispell.player.ManaPool.SPIRIT;
				default -> explorePool(spell.toggle);
			};
		}
		com.omnispell.player.ManaPool planned = plannedPool(spell);
		if (planned != null) return planned;
		// Conjured creatures and masonry draw on Spirit; defense spells on Restoration when they heal, Barrier when they shield.
		if (spell.type.equals("conjuration")) return com.omnispell.player.ManaPool.SPIRIT;
		if (spell.type.equals("defense")) return Defenses.controls(spell) ? com.omnispell.player.ManaPool.SPIRIT : Defenses.healing(spell) ? com.omnispell.player.ManaPool.RESTORATION : com.omnispell.player.ManaPool.BARRIER;
		// Attacks of the body's elements (fire, ice, storm, stone, nature) draw on Force; attacks of the unseen ones (shadow, light, void, blood, arcane) draw on Spirit.
		if (spell.type.equals("attack")) return spiritElement(spell.code.element) ? com.omnispell.player.ManaPool.SPIRIT : com.omnispell.player.ManaPool.FORCE;
		return switch (spell.code.type == null ? "" : spell.code.type) {
			case "heal" -> com.omnispell.player.ManaPool.RESTORATION;
			case "shield" -> com.omnispell.player.ManaPool.BARRIER;
			case "debuff", "status" -> com.omnispell.player.ManaPool.SPIRIT;
			case "damage" -> com.omnispell.player.ManaPool.FORCE;
			default -> null;
		};
	}

	/** The reserve the Oracle planned, if it is one this type of spell may draw on; otherwise null. */
	public static com.omnispell.player.ManaPool plannedPool(Spell spell) {
		String mana = spell == null ? null : spell.planned("mana");
		if (mana == null || spell.type == null) return null;
		java.util.Set<String> allowed = switch (spell.type) {
			case "attack" -> java.util.Set.of("force", "spirit");
			case "defense" -> java.util.Set.of("barrier", "restoration", "spirit");
			case "charm", "conjuration" -> java.util.Set.of("spirit");
			case "illusion" -> java.util.Set.of("spirit", "phase");
			case "enchantment" -> java.util.Set.of("force", "barrier", "restoration", "phase", "spirit");
			default -> java.util.Set.of();
		};
		if (!allowed.contains(mana)) return null;
		return switch (mana) {
			case "barrier" -> com.omnispell.player.ManaPool.BARRIER;
			case "restoration" -> com.omnispell.player.ManaPool.RESTORATION;
			case "spirit" -> com.omnispell.player.ManaPool.SPIRIT;
			case "force" -> com.omnispell.player.ManaPool.FORCE;
			case "phase" -> com.omnispell.player.ManaPool.PHASE;
			default -> null;
		};
	}

	/** Every exploration spell and cantrip shows the reserve it mostly leans on, even when it pays as it goes. */
	private static com.omnispell.player.ManaPool explorePool(String toggle) {
		if (toggle == null || toggle.isEmpty()) return null; // a fizzle draws on nothing
		return switch (toggle) {
			case "force_field", "barrier_wall", "armor", "deflect", "anchor", "ward_element", "ring", "dome", "raise_wall", "solidify" -> com.omnispell.player.ManaPool.BARRIER;
			case "heal", "nourish", "salve", "growth", "mend_land", "thicket", "clear", "calm" -> com.omnispell.player.ManaPool.RESTORATION;
			case "bound", "launch", "dash", "leap", "grapple", "tether", "current", "mount", "gust", "blink", "shade", "decoy", "mirage", "phantom", "smoke_screen", "blackout", "bridge", "platform" -> com.omnispell.player.ManaPool.PHASE;
			case "black_hole", "vacuum", "vortex", "sky_beam" -> com.omnispell.player.ManaPool.SPIRIT;
			case "reveal", "scout", "true_sight", "track", "charm", "restraint", "entangle", "polymorph", "transmute", "prospect", "glimmer", "illuminate", "weather", "attune", "lichen", "ore_trail", "bounty",
					"survey", "echo", "augury", "waymark", "lull", "stash" -> com.omnispell.player.ManaPool.SPIRIT;
			case "rest", "reap" -> com.omnispell.player.ManaPool.RESTORATION;
			case "giant", "tiny" -> com.omnispell.player.ManaPool.PHASE;
			case "cloud", "unmake" -> com.omnispell.player.ManaPool.PHASE;
			case "glass_sight", "transfigure", "petrify" -> com.omnispell.player.ManaPool.SPIRIT;
			default -> com.omnispell.player.ManaPool.FORCE;
		};
	}

	public static boolean spiritElement(String element) {
		return switch (element == null ? "" : element.toLowerCase()) {
			case "shadow", "dark", "darkness", "light", "holy", "radiant", "void", "blood", "arcane", "spirit", "psychic", "death", "necrotic", "ethereal" -> true;
			default -> false;
		};
	}

	/** What a cast costs up front. Only attack spells have a fixed price; the other kinds pay as their effects are used. */
	public static double manaCost(Spell spell) {
		if (spell != null && spell.isExploration()) {
			// Exploration spells mostly pay as they go. Those that move you, or tear at space, pay up front.
			double cost = switch (spell.toggle == null ? "" : spell.toggle) {
				// These pay as they go, from inside the effect, so they cost nothing up front.
				case "kindle", "nourish", "gust", "clod", "chill", "blink", "shade", "salve",
						"invisibility", "fade", "camouflage", "silent_step", "teleport", "phase",
						"force_field", "heal", "stun", "charm", "restraint", "entangle", "trap", "golem", "guardian", "" -> 0;
				case "fireworks", "glimmer", "augury", "waymark", "platform", "smoke_screen", "decoy", "mirage", "phantom" -> 1.0;
				case "bound", "launch", "current", "mount", "bridge", "cloud", "blackout" -> 1.5;
				case "dash", "leap", "grapple", "tether" -> 1.0;
				case "lichen", "fell" -> 3;
				case "ore_trail", "bounty" -> 4;
				case "delve" -> 5;
				case "extract" -> 8;
				case "path", "stairs", "gather", "survey", "stash" -> 2;
				case "carve", "drill", "pit", "transmute", "push", "projectile", "solidify", "dry", "clear", "calm", "reveal", "track", "prospect", "echo", "deflect", "anchor", "pillar", "conjure", "tree", "attune", "hearth", "rest", "illuminate" -> 3;
				case "moat", "flatten", "raise_wall", "shrapnel", "construct_weapon", "barrier_wall", "armor", "ward_element", "mend_land", "growth", "thicket", "weather", "scout", "true_sight", "lull" -> 4;
				case "crater", "beam", "ring", "disintegrate" -> 5;
				case "dome", "area_damage", "eruption", "strike", "field", "polymorph" -> 6;
				case "detonate" -> 7;
				case "mine" -> 3;
				case "unmake", "glass_sight", "liquefy", "transmute_kind", "petrify" -> 4; // transmutations
				case "transfigure" -> 5;
				case "tripwire" -> 5;
				case "fuse" -> 6;
				case "vortex", "sink" -> 12;
				case "sky_beam" -> 12;
				case "vacuum", "quicksand" -> 15;
				case "black_hole" -> 30;
				// the great workings, when the Oracle makes one the spell itself
				case "geyser", "ice_spikes", "bloodletting", "tendrils", "chain_lightning", "solar_flare" -> 7;
				case "tidal_wave", "blizzard", "earthquake", "inferno" -> 9;
				case "meteor" -> 12;
				default -> 3;
			};
			// Stronger spells cost a little more; Maxima more again, Minima less.
			if (cost > 0 && cost < 10) cost *= 0.8 + 0.1 * Math.max(1, Math.min(5, spell.tier));
			if (spell.hasCharge("Maxima")) cost *= 1.3;
			if (spell.hasCharge("Minima")) cost *= 0.7;
			cost *= discount(spell);
			return cost;
		}
		if (spell != null && "conjuration".equals(spell.type)) {
			// A conjuration pays up front in Spirit. Bigger, or more of them, costs more.
			double cost = 8 + 3 * Math.max(1, Math.min(5, spell.tier));
			boolean many = spell.hasCharge("Sparsus"), big = spell.hasCharge("Maxima");
			if (many && big) cost *= 2.2;
			else if (many) cost *= 1.6;
			else if (big) cost *= 1.5;
			if (spell.hasCharge("Minima")) cost *= 0.6;
			if (Conjuring.mountFor(spell) != null) cost *= 1.5; // a rider and its mount
			cost *= discount(spell);
			return cost;
		}
		if (spell == null || !"attack".equals(spell.type)) return 0;
		double cost = 4 + 3 * Math.max(1, Math.min(5, spell.tier));
		if (spell.hasCharge("Minima")) cost *= 0.6;
		cost *= discount(spell);
		return cost;
	}

	/** Mythicus is Razza's word, and not a dark one: its spells cost what a middling spell costs, whatever their tier. */
	public static final double MYTHIC_DISCOUNT = 0.65;

	public static boolean mythic(Spell spell) {
		return spell != null && spell.words != null && spell.words.contains("base:Mythic");
	}

	/** What a spell pays of its full price: a tenth for Infinity, about two thirds for Mythicus, else all of it. */
	public static double discount(Spell spell) {
		return infinity(spell) ? com.omnispell.player.Mana.INFINITY_DISCOUNT : mythic(spell) ? MYTHIC_DISCOUNT : 1.0;
	}

	/** Infinity is the moderators' word: its spells cost almost nothing and come back almost at once. */
	public static boolean infinity(Spell spell) {
		return spell != null && spell.words != null && spell.words.contains("base:Infinity");
	}

	static double cooldownTurns(Spell spell) {
		int tier = spell.tier;
		double cd = tier <= 1 ? 0 : tier <= 2 ? 1 : tier <= 4 ? 2 : 3;
		if (spell.type.equals("conjuration")) cd += 1;
		if (spell.type.equals("defense")) {
			int shield = spell.code.duration > 0 ? spell.code.duration : Math.max(1, Math.min(tier, 3));
			cd = Math.max(cd, shield + 1);
		}
		return cd;
	}

	private static void setCooldown(Cast cast, Map<String, Cooldown> cooldowns, long now, double factor) {
		ServerPlayer player = cast.player;
		Spell spell = cast.spell;
		double seconds;
		if (spell.isExploration()) {
			seconds = ExploreEffects.cooldownSeconds(spell.toggle == null ? "" : spell.toggle);
			if (spell.hasCharge("Rapidus")) seconds *= 0.7;
			if (spell.hasCharge("Maxima")) seconds *= 1.3;
		} else {
			double turns = cooldownTurns(spell);
			turns -= Modifiers.value(player, "cooldown_reduction") + Modifiers.value(player, "mana_efficiency");
			seconds = Math.max(0, turns) * Omnispell.CONFIG.turnSeconds;
			if (spell.type.equals("conjuration") && spell.hasCharge("Sparsus")) seconds *= spell.hasCharge("Maxima") ? 2.0 : 1.5; // a crowd takes longer to call again
			if (spell.type.equals("attack")) seconds *= 0.7; // attack spells are paid for in Force mana now, so they come back sooner
		}
		seconds *= 1.0 - Math.min(60.0, cast.core.haste + com.omnispell.item.Amulets.haste(player) + com.omnispell.player.Mana.alacrityPercent(player)) / 100.0;
		seconds *= factor;
		if (infinity(spell)) seconds *= 0.15;
		seconds = Math.max(Omnispell.CONFIG.minimumCooldownSeconds, seconds);
		if (Modifiers.consume(player, "haste") != 0 && !spell.code.modifiers.toString().contains("haste")) {
			seconds = 0.25; // Haste: the next spell comes at once
		}
		long ticks = Math.round(seconds * 20);
		cooldowns.put(spell.id, new Cooldown(now, now + ticks));
	}

	/** Spell Vampirism: knocks time off one of the caster's running cooldowns. */
	public static void shortenRandomCooldown(ServerPlayer player, int ticks) {
		Map<String, Cooldown> cooldowns = COOLDOWNS.get(player.getUUID());
		if (cooldowns == null) return;
		long now = Tasks.now();
		List<String> running = new ArrayList<>();
		for (Map.Entry<String, Cooldown> e : cooldowns.entrySet()) {
			if (e.getValue().ready > now) running.add(e.getKey());
		}
		if (running.isEmpty()) return;
		String id = running.get(player.getRandom().nextInt(running.size()));
		Cooldown cd = cooldowns.get(id);
		cooldowns.put(id, new Cooldown(cd.start, Math.max(now, cd.ready - ticks)));
	}

	/** Silence: every spell the player has on cooldown waits longer, and ready spells get a short wait. */
	public static void lengthenCooldowns(ServerPlayer player, int ticks) {
		Map<String, Cooldown> cooldowns = COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>());
		long now = Tasks.now();
		ItemStack wand = WandItem.heldWand(player);
		if (!wand.isEmpty()) {
			for (int i = 0; i < WandItem.SLOTS; i++) {
				Spell spell = WandItem.spell(wand, i);
				if (spell == null) continue;
				Cooldown cd = cooldowns.get(spell.id);
				long ready = Math.max(now, cd == null ? now : cd.ready) + ticks;
				cooldowns.put(spell.id, new Cooldown(now, ready));
			}
		}
		PlayerStore.syncVitals(player);
	}

	/** For the HUD: for each wand slot, [ticks left, total ticks]. */
	public static JsonArray cooldownsJson(ServerPlayer player) {
		JsonArray array = new JsonArray();
		ItemStack wand = WandItem.heldWand(player);
		Map<String, Cooldown> cooldowns = COOLDOWNS.get(player.getUUID());
		long now = Tasks.now();
		for (int i = 0; i < WandItem.SLOTS; i++) {
			JsonArray pair = new JsonArray();
			Spell spell = wand.isEmpty() ? null : WandItem.spell(wand, i);
			Cooldown cd = spell == null || cooldowns == null ? null : cooldowns.get(spell.id);
			if (cd != null && cd.ready > now) {
				pair.add(cd.ready - now);
				pair.add(Math.max(1, cd.ready - cd.start));
			} else {
				pair.add(0);
				pair.add(1);
			}
			array.add(pair);
		}
		return array;
	}

	/** The world is closing. (Leaving and coming back does not cool a spell.) */
	public static void clear() {
		COOLDOWNS.clear();
	}

	/** Ticks until a spell can be cast again; 0 if it is ready. */
	public static long cooldownLeft(ServerPlayer player, String spellId) {
		Map<String, Cooldown> cooldowns = COOLDOWNS.get(player.getUUID());
		Cooldown cd = cooldowns == null ? null : cooldowns.get(spellId);
		return cd == null ? 0 : Math.max(0, cd.ready - Tasks.now());
	}

	/** Starts a spell's cooldown: a ritual sets its own, measured in minutes. */
	public static void putCooldown(ServerPlayer player, String spellId, long ticks) {
		long now = Tasks.now();
		COOLDOWNS.computeIfAbsent(player.getUUID(), k -> new HashMap<>()).put(spellId, new Cooldown(now, now + ticks));
	}

	/** Core of a wand, for things outside a cast that want its bonuses. */
	public static WandParts.Core coreOf(ItemStack wand) {
		return WandItem.effectiveCore(wand);
	}
}
