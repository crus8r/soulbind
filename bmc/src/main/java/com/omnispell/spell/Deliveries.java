package com.omnispell.spell;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * More ways for an attack to reach what it hits, for the Oracle to plan: a touch at arm's reach, a bolt that
 * seeks the nearest foe, a volley of three, a ring bursting out from you, orbs that circle you, a field that
 * lingers where it lands, a rune that waits for whoever steps on it, and spikes erupting from the ground in a
 * line. Each hit carries the whole spell: its damage, status, form and toggles.
 */
public final class Deliveries {
	private Deliveries() {
	}

	public static final Set<String> ALL = Set.of("touch", "seeker", "volley", "nova", "orbit", "field", "rune", "eruption", "breath", "boomerang", "ricochet", "rain");

	/** How hard each hit of a delivery lands, as a share of the spell's damage. */
	public static double share(String delivery) {
		return switch (delivery == null ? "" : delivery) {
			case "touch" -> 1.25;
			case "volley" -> 0.65;
			case "orbit" -> 0.25;
			case "field" -> 0.25;
			case "breath" -> 0.28;
			case "boomerang" -> 0.6;
			case "ricochet" -> 0.85;
			case "rain" -> 0.3;
			default -> 1.0;
		};
	}

	/** The planned delivery, if it is one of these (and the spell is an attack with no weapon word, which has its own way). */
	public static String of(Spell spell) {
		if (!"attack".equals(spell.type) || Weapons.kind(spell) != null) return null;
		String d = spell.planned("delivery");
		return d != null && ALL.contains(d) ? d : null;
	}

	public static int orbitSeconds(Spell spell) {
		return (int) Math.round((5 + Math.max(1, Math.min(5, spell.tier))) * (spell.hasCharge("Duratus") ? 1.6 : 1.0));
	}

	public static int fieldSeconds(Spell spell) {
		return (int) Math.round((3 + Math.max(1, Math.min(5, spell.tier))) * (spell.hasCharge("Duratus") ? 1.6 : 1.0));
	}

	public static int runeSeconds(Spell spell) {
		return (int) Math.round(60 * (spell.hasCharge("Duratus") ? 1.6 : 1.0));
	}

	// ------------------------------------------------------------------ who is hit

	/** Anything but you, your friends, familiars and conjured creatures. */
	static boolean foe(ServerPlayer p, LivingEntity e) {
		if (e == null || e == p || !e.isAlive() || e.isSpectator()) return false;
		if (com.omnispell.familiar.Familiars.isFamiliar(e) || Conjuring.isConjured(e)) return false;
		return !Defenses.ally(p, e);
	}

	/** A foe that means you harm: a monster, or a creature hunting you. What lingers strikes only these. */
	static boolean hostile(ServerPlayer p, LivingEntity e) {
		return foe(p, e) && (e instanceof Enemy || (e instanceof Mob m && m.getTarget() == p));
	}

	private static boolean steadfast(LivingEntity e) {
		return MobControl.immune(e) || com.omnispell.boss.Bosses.defOf(e) != null;
	}

	/** One hit of the spell: its damage, its status and riders, and (when asked) its form and its element's mark. */
	static void hit(Cast cast, LivingEntity target, double damage, boolean first, boolean withForm) {
		Spell.EffectCode code = cast.spell.code;
		CombatEffects.strike(cast, target, damage, first);
		int turns = Math.max(1, code.duration);
		if (target.isAlive() && code.status != null && !code.status.equals("none") && !code.status.equals("null")) CombatEffects.status(cast, target, code.status, turns);
		CombatEffects.riders(cast, target, turns);
		if (withForm && target.isAlive()) AttackForms.apply(cast, target, damage);
	}

	static double base(Cast cast) {
		Spell.EffectCode code = cast.spell.code;
		return code.primaryValue > 0 ? code.primaryValue : cast.spell.tier * 10.0;
	}

	/** The ground beneath a spot, or the spot itself if there is none near. */
	static Vec3 ground(ServerLevel level, Vec3 at) {
		BlockHitResult hit = level.clip(new net.minecraft.world.level.ClipContext(at.add(0, 0.2, 0), at.add(0, -12, 0), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, net.minecraft.world.phys.shapes.CollisionContext.empty()));
		return hit.getType() == HitResult.Type.MISS ? at : hit.getLocation();
	}

	/** A mote of the element, for the paths and rings these leave. */
	static ParticleOptions mote(String element) {
		return switch (element == null ? "" : element) {
			case "fire" -> ParticleTypes.FLAME;
			case "ice" -> ParticleTypes.SNOWFLAKE;
			case "storm" -> ParticleTypes.ELECTRIC_SPARK;
			case "wind" -> ParticleTypes.CLOUD;
			case "stone" -> ParticleTypes.CRIT;
			case "nature" -> ParticleTypes.COMPOSTER;
			case "water" -> ParticleTypes.SPLASH;
			case "light" -> ParticleTypes.END_ROD;
			case "shadow" -> ParticleTypes.SQUID_INK;
			case "void" -> ParticleTypes.REVERSE_PORTAL;
			case "blood" -> ParticleTypes.CRIMSON_SPORE;
			default -> ParticleTypes.WITCH;
		};
	}

	// ------------------------------------------------------------------ casting

	public static boolean cast(Cast cast, String delivery) {
		return switch (delivery) {
			case "touch" -> touch(cast);
			case "seeker" -> seeker(cast);
			case "volley" -> volley(cast);
			case "nova" -> nova(cast);
			case "orbit" -> orbit(cast);
			case "field" -> field(cast);
			case "rune" -> rune(cast);
			case "eruption" -> eruption(cast);
			case "breath" -> Barrages.breath(cast);
			case "boomerang" -> Barrages.boomerang(cast);
			case "ricochet" -> Barrages.ricochet(cast);
			case "rain" -> Barrages.rain(cast);
			default -> false;
		};
	}

	/** A strike at arm's reach: it cannot miss what is close, and lands a quarter harder for the risk. */
	private static boolean touch(Cast cast) {
		ServerPlayer p = cast.player;
		LivingEntity target = Targeting.entity(p, 4.5);
		int color = Conjuring.tintFor(cast.spell);
		String element = AttackForms.element(cast.spell);
		if (target == null || !foe(p, target)) {
			Vec3 at = p.getEyePosition().add(p.getLookAngle().scale(2));
			cast.level.sendParticles(com.omnispell.compat.Particles.dust(color, 1.2f), at.x, at.y, at.z, 8, 0.2, 0.2, 0.2, 0);
			cast.cooldownFactor = 0.5;
			return true;
		}
		Vec3 c = target.getBoundingBox().getCenter();
		cast.level.sendParticles(com.omnispell.compat.Particles.dust(color, 1.6f), c.x, c.y, c.z, 18, 0.3, 0.4, 0.3, 0);
		cast.level.sendParticles(mote(element), c.x, c.y, c.z, 10, 0.3, 0.4, 0.3, 0.05);
		cast.level.playSound(null, target.blockPosition(), SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.8f, 1.2f);
		hit(cast, target, base(cast) * share("touch"), true, true);
		return true;
	}

	/** The nearest foe ahead (within a wide cone and in sight), or what you aim at. */
	static LivingEntity nearestAhead(ServerPlayer p, double range, double halfAngle) {
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity e : Targeting.cone(p, range, halfAngle)) {
			if (!foe(p, e) || !p.hasLineOfSight(e)) continue;
			double d = e.distanceToSqr(p) - (e instanceof Enemy ? 400 : 0); // monsters first
			if (d < bestDist) {
				bestDist = d;
				best = e;
			}
		}
		return best;
	}

	/** A bolt that curves after the nearest foe ahead of you, even when your aim is off. */
	private static boolean seeker(Cast cast) {
		ServerPlayer p = cast.player;
		LivingEntity target = Targeting.entity(p, cast.range);
		if (target == null || !foe(p, target)) target = nearestAhead(p, cast.range, 70);
		Vec3 hand = Targeting.hand(p);
		int color = Conjuring.tintFor(cast.spell);
		if (target == null) {
			Fx.play(cast.level, cast.spell.visual, hand, Targeting.point(p, cast.range));
			cast.cooldownFactor = 0.5;
			return true;
		}
		// A curving path: out along your aim, then bending onto the foe.
		Vec3 to = target.getBoundingBox().getCenter();
		Vec3 bend = hand.add(p.getLookAngle().scale(hand.distanceTo(to) * 0.5)).add(0, 1.2, 0);
		ParticleOptions dust = com.omnispell.compat.Particles.dust(color, 1.1f);
		ParticleOptions mote = mote(AttackForms.element(cast.spell));
		int steps = Math.max(8, (int) (hand.distanceTo(to) * 2.5));
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			Vec3 a = hand.scale((1 - t) * (1 - t)).add(bend.scale(2 * (1 - t) * t)).add(to.scale(t * t));
			cast.level.sendParticles(dust, a.x, a.y, a.z, 1, 0, 0, 0, 0);
			if (i % 4 == 0) cast.level.sendParticles(mote, a.x, a.y, a.z, 1, 0, 0, 0, 0);
		}
		hit(cast, target, base(cast), true, true);
		return true;
	}

	/** Three bolts fanned out: at what you aim at, and at the nearest foes ahead. */
	private static boolean volley(Cast cast) {
		ServerPlayer p = cast.player;
		Vec3 hand = Targeting.hand(p);
		List<LivingEntity> targets = new ArrayList<>();
		LivingEntity aimed = Targeting.entity(p, cast.range);
		if (aimed != null && foe(p, aimed)) targets.add(aimed);
		List<LivingEntity> ahead = new ArrayList<>(Targeting.cone(p, cast.range, 35));
		ahead.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
		for (LivingEntity e : ahead) {
			if (targets.size() >= 3) break;
			if (foe(p, e) && !targets.contains(e) && p.hasLineOfSight(e)) targets.add(e);
		}
		// The bolts that find nothing fly on, fanned to either side.
		float yaw = p.getYRot();
		for (int i = targets.size(); i < 3; i++) {
			float off = (i == 0 ? 0 : i == 1 ? -12 : 12);
			Vec3 dir = Vec3.directionFromRotation(p.getXRot(), yaw + off);
			Fx.play(cast.level, cast.spell.visual, hand, hand.add(dir.scale(Math.min(cast.range, 16))));
		}
		if (targets.isEmpty()) {
			cast.cooldownFactor = 0.5;
			return true;
		}
		double each = base(cast) * share("volley");
		for (int i = 0; i < targets.size(); i++) {
			LivingEntity e = targets.get(i);
			Fx.play(cast.level, cast.spell.visual, hand, e.getBoundingBox().getCenter());
			hit(cast, e, each, i == 0, true);
		}
		return true;
	}

	public static double novaRadius(Spell spell) {
		return 3.5 + 0.5 * Math.max(1, Math.min(5, spell.tier)) + (spell.hasCharge("Maxima") ? 1.5 : 0);
	}

	/** A ring bursting out from where you stand: everything around you is hit, the nearest hardest. */
	private static boolean nova(Cast cast) {
		ServerPlayer p = cast.player;
		ServerLevel level = cast.level;
		double radius = novaRadius(cast.spell);
		int color = Conjuring.tintFor(cast.spell);
		ParticleOptions mote = mote(AttackForms.element(cast.spell));
		Vec3 feet = p.position().add(0, 0.2, 0);
		for (int r = 1; r <= (int) Math.ceil(radius); r++) {
			final double ring = Math.min(r, radius);
			Tasks.later(r, () -> {
				Fx.ring(level, feet, ring, color, null);
				for (int i = 0; i < 10; i++) {
					double a = i * Math.PI / 5;
					level.sendParticles(mote, feet.x + Math.cos(a) * ring, feet.y + 0.3, feet.z + Math.sin(a) * ring, 1, 0, 0.1, 0, 0.01);
				}
			});
		}
		level.omni$playSound(null, p.blockPosition(), SoundEvents.BREEZE_WIND_CHARGE_BURST, SoundSource.PLAYERS, 0.9f, 0.8f);
		List<LivingEntity> hit = new ArrayList<>();
		for (LivingEntity e : Targeting.around(p, p.position(), radius, false)) if (foe(p, e)) hit.add(e);
		hit.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));
		if (hit.isEmpty()) {
			cast.cooldownFactor = 0.5;
			return true;
		}
		double base = base(cast);
		for (int i = 0; i < hit.size(); i++) hit(cast, hit.get(i), i == 0 ? base : base * 0.75, i == 0, i < 6);
		return true;
	}

	// ------------------------------------------------------------------ what lingers

	private static final class Orbit {
		final Cast cast;
		final long until;
		final int orbs;
		final Map<UUID, Long> struck = new HashMap<>();
		final Set<UUID> formed = new HashSet<>();

		Orbit(Cast cast, long until, int orbs) {
			this.cast = cast;
			this.until = until;
			this.orbs = orbs;
		}
	}

	private static final class Field {
		final Cast cast;
		final ServerLevel level;
		final Vec3 at;
		final double radius;
		final long until;
		final Set<UUID> formed = new HashSet<>();

		Field(Cast cast, ServerLevel level, Vec3 at, double radius, long until) {
			this.cast = cast;
			this.level = level;
			this.at = at;
			this.radius = radius;
			this.until = until;
		}
	}

	private record Rune(Cast cast, ServerLevel level, Vec3 at, long until, UUID owner) {
	}

	private static final List<Orbit> ORBITS = new ArrayList<>();
	private static final List<Field> FIELDS = new ArrayList<>();
	private static final List<Rune> RUNES = new ArrayList<>();

	/** Orbs of the element circle you a while, striking whatever comes close. A new orbit replaces your old one. */
	private static boolean orbit(Cast cast) {
		ServerPlayer p = cast.player;
		ORBITS.removeIf(o -> o.cast.player.getUUID().equals(p.getUUID()));
		int orbs = cast.spell.hasCharge("Sparsus") ? 5 : 3;
		ORBITS.add(new Orbit(cast, Tasks.now() + orbitSeconds(cast.spell) * 20L, orbs));
		cast.cooldownFactor = 1.25; // what lingers takes longer to gather again
		cast.level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9f, 1.4f);
		return true;
	}

	public static double fieldRadius(Spell spell) {
		return 2.5 + 0.5 * Math.max(1, Math.min(5, spell.tier)) + (spell.hasCharge("Maxima") ? 1.5 : 0);
	}

	/** A field that lingers where it lands, striking everything inside it every second; a pulling field drags all into its heart. */
	private static boolean field(Cast cast) {
		ServerPlayer p = cast.player;
		LivingEntity target = Targeting.entity(p, cast.range);
		Vec3 at;
		if (target != null) at = target.position();
		else {
			BlockHitResult hit = Targeting.block(p, cast.range);
			at = hit.getType() == HitResult.Type.MISS ? p.getEyePosition().add(p.getLookAngle().scale(Math.min(cast.range, 12))) : hit.getLocation();
		}
		Fx.play(cast.level, cast.spell.visual, Targeting.hand(p), at.add(0, 0.5, 0));
		FIELDS.add(new Field(cast, cast.level, at, fieldRadius(cast.spell), Tasks.now() + fieldSeconds(cast.spell) * 20L));
		cast.cooldownFactor = 1.5; // a field strikes again and again, so it takes longer to gather again
		cast.level.playSound(null, BlockPos.containing(at), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.7f, 1.6f);
		return true;
	}

	/** A rune on the ground where you aim; it springs on the first foe to step on it. You may have three at once. */
	private static boolean rune(Cast cast) {
		ServerPlayer p = cast.player;
		LivingEntity target = Targeting.entity(p, cast.range);
		Vec3 at;
		if (target != null) at = target.position();
		else {
			BlockHitResult hit = Targeting.block(p, cast.range);
			if (hit.getType() == HitResult.Type.MISS) {
				cast.tell("There is no ground there for a rune.");
				cast.cooldownFactor = 0.3;
				return true;
			}
			at = hit.getDirection() == net.minecraft.core.Direction.UP ? hit.getLocation() : Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()));
		}
		List<Rune> mine = new ArrayList<>();
		for (Rune r : RUNES) if (r.owner.equals(p.getUUID())) mine.add(r);
		if (mine.size() >= 3) RUNES.remove(mine.get(0));
		RUNES.add(new Rune(cast, cast.level, at, Tasks.now() + runeSeconds(cast.spell) * 20L, p.getUUID()));
		Fx.ring(cast.level, at.add(0, 0.05, 0), 0.8, Conjuring.tintFor(cast.spell), ParticleTypes.ENCHANT);
		cast.level.playSound(null, BlockPos.containing(at), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.PLAYERS, 0.7f, 1.3f);
		return true;
	}

	/** Spikes of the ground erupt in a line toward what you aim at, one after another, striking everything along it. */
	private static boolean eruption(Cast cast) {
		ServerPlayer p = cast.player;
		LivingEntity target = Targeting.entity(p, cast.range);
		Vec3 from = p.position();
		Vec3 to = target != null ? target.position() : Targeting.point(p, Math.min(cast.range, 16));
		Vec3 dir = to.subtract(from).multiply(1, 0, 1);
		if (dir.lengthSqr() < 1e-3) dir = p.getLookAngle().multiply(1, 0, 1);
		if (dir.lengthSqr() < 1e-3) return false;
		double length = Math.max(4, Math.min(Math.min(cast.range, 18), from.distanceTo(to) + 1.5));
		Vec3 step = dir.normalize();
		Set<UUID> struck = new HashSet<>();
		boolean[] first = {true};
		double base = base(cast);
		int steps = (int) Math.ceil(length);
		for (int i = 1; i <= steps; i++) {
			final Vec3 point = from.add(step.scale(i));
			final int n = i;
			Tasks.later(i * 2, () -> spike(cast, point, struck, first, base, n % 2 == 0));
		}
		return true;
	}

	private static void spike(Cast cast, Vec3 point, Set<UUID> struck, boolean[] first, double base, boolean sound) {
		ServerLevel level = cast.level;
		ServerPlayer p = cast.player;
		if (!p.isAlive() || p.level() != level) return;
		// Onto the ground: the first solid top within a few blocks of the line.
		BlockPos column = BlockPos.containing(point.x, point.y + 2, point.z);
		BlockPos ground = null;
		for (int dy = 0; dy < 6; dy++) {
			BlockPos below = column.below(dy + 1);
			if (!level.getBlockState(below).getCollisionShape(level, below).isEmpty() && level.getBlockState(below.above()).getCollisionShape(level, below.above()).isEmpty()) {
				ground = below;
				break;
			}
		}
		if (ground == null) return;
		Vec3 top = Vec3.atBottomCenterOf(ground.above());
		String element = AttackForms.element(cast.spell);
		// What comes up is the element's own: geysers of fire or water, spikes of ice or stone, lightning, gusts,
		// thorned roots, pillars of light, tendrils of shadow, rifts.
		int tint = Conjuring.tintFor(cast.spell);
		level.sendParticles(com.omnispell.compat.Particles.dust(tint, 1.3f), top.x, top.y + 0.9, top.z, 6, 0.15, 0.5, 0.15, 0);
		switch (element) {
			case "fire" -> {
				column(level, top, ParticleTypes.FLAME, 2.8, 14);
				level.sendParticles(ParticleTypes.LAVA, top.x, top.y + 0.5, top.z, 3, 0.2, 0.3, 0.2, 0);
				if (sound) level.playSound(null, ground.above(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6f, 0.8f);
			}
			case "water" -> {
				column(level, top, ParticleTypes.SPLASH, 3.0, 20);
				column(level, top, ParticleTypes.BUBBLE, 2.0, 6);
				if (sound) level.playSound(null, ground.above(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS, 0.6f, 1.0f);
			}
			case "ice" -> {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.PACKED_ICE.defaultBlockState()), top.x, top.y + 0.6, top.z, 16, 0.25, 0.6, 0.25, 0.15);
				column(level, top, ParticleTypes.SNOWFLAKE, 1.8, 8);
				if (sound) level.playSound(null, ground.above(), SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.5f, 1.4f);
			}
			case "storm" -> {
				column(level, top, ParticleTypes.ELECTRIC_SPARK, 3.0, 16);
				if (sound) Beams.bolt(level, top, top.add(0, 3.2, 0), tint);
			}
			case "wind" -> {
				column(level, top, ParticleTypes.CLOUD, 3.2, 12);
				if (sound) level.omni$playSound(null, ground.above(), SoundEvents.BREEZE_WIND_CHARGE_BURST, SoundSource.PLAYERS, 0.5f, 1.2f);
			}
			case "nature" -> {
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState()), top.x, top.y + 0.5, top.z, 14, 0.25, 0.5, 0.25, 0.12);
				column(level, top, ParticleTypes.COMPOSTER, 1.6, 8);
				if (sound) level.playSound(null, ground.above(), SoundEvents.GRASS_BREAK, SoundSource.PLAYERS, 0.7f, 0.8f);
			}
			case "light" -> {
				column(level, top, ParticleTypes.END_ROD, 3.4, 12);
				if (sound) level.playSound(null, ground.above(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.3f);
			}
			case "shadow" -> {
				column(level, top, ParticleTypes.SQUID_INK, 2.4, 10);
				column(level, top, ParticleTypes.SMOKE, 2.0, 6);
				if (sound) level.playSound(null, ground.above(), SoundEvents.WITHER_SHOOT, SoundSource.PLAYERS, 0.3f, 1.6f);
			}
			case "void" -> {
				column(level, top, ParticleTypes.REVERSE_PORTAL, 2.6, 16);
				if (sound) level.playSound(null, ground.above(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.4f, 0.7f);
			}
			case "blood" -> {
				column(level, top, ParticleTypes.CRIMSON_SPORE, 2.2, 12);
				level.sendParticles(com.omnispell.compat.Particles.dust(0x8A0303, 1.6f), top.x, top.y + 0.8, top.z, 10, 0.2, 0.6, 0.2, 0);
				if (sound) level.playSound(null, ground.above(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 0.6f, 0.6f);
			}
			default -> {
				Block shell = AttackForms.shellOf(cast.spell);
				BlockState look = shell != null ? shell.defaultBlockState() : level.getBlockState(ground);
				level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, look), top.x, top.y + 0.6, top.z, 16, 0.25, 0.6, 0.25, 0.15);
				level.sendParticles(mote(element), top.x, top.y + 0.8, top.z, 4, 0.2, 0.4, 0.2, 0.02);
				if (sound) level.playSound(null, ground.above(), SoundEvents.EVOKER_FANGS_ATTACK, SoundSource.PLAYERS, 0.5f, 1.1f);
			}
		}
		// Geysers and gusts throw what they catch high; spikes and the rest toss it up a little.
		double toss = switch (element) {
			case "water", "wind" -> 0.85;
			case "fire", "void" -> 0.6;
			case "ice", "stone" -> 0.45;
			default -> 0.35;
		};
		for (LivingEntity e : Targeting.around(p, top.add(0, 0.8, 0), 1.4, false)) {
			if (!foe(p, e) || !struck.add(e.getUUID())) continue;
			hit(cast, e, base, first[0], first[0]);
			first[0] = false;
			if (e.isAlive() && !steadfast(e)) {
				e.setDeltaMovement(e.getDeltaMovement().x * 0.5, toss, e.getDeltaMovement().z * 0.5);
				e.hurtMarked = true;
			}
		}
	}

	/** A rising column of a particle, from the ground up. */
	private static void column(ServerLevel level, Vec3 base, ParticleOptions particle, double height, int count) {
		for (int i = 0; i < count; i++) {
			double y = height * i / Math.max(1, count - 1);
			level.sendParticles(particle, base.x, base.y + y, base.z, 1, 0.12, 0.05, 0.12, 0.01);
		}
	}

	/** What an eruption of this element is, for the book. */
	public static String eruptionOf(String element) {
		return switch (element == null ? "" : element) {
			case "fire" -> "Geysers of fire erupt";
			case "water" -> "Spouts of water burst";
			case "ice" -> "Spikes of ice thrust up";
			case "storm" -> "Lightning crackles up";
			case "wind" -> "Gusts burst up";
			case "nature" -> "Thorned roots burst up";
			case "light" -> "Pillars of light flare up";
			case "shadow" -> "Tendrils of shadow lash up";
			case "void" -> "Rifts tear open";
			case "blood" -> "Spurts of blood burst up";
			case "stone" -> "Spikes of stone thrust up";
			default -> "Arcane force erupts";
		};
	}

	// ------------------------------------------------------------------ every tick

	public static void tick(MinecraftServer server) {
		if (ORBITS.isEmpty() && FIELDS.isEmpty() && RUNES.isEmpty()) return;
		long now = Tasks.now();
		ORBITS.removeIf(o -> now >= o.until || !o.cast.player.isAlive() || o.cast.player.isRemoved() || o.cast.player.level() != o.cast.level);
		FIELDS.removeIf(f -> now >= f.until);
		RUNES.removeIf(r -> now >= r.until);
		for (Orbit o : new ArrayList<>(ORBITS)) tickOrbit(o, now);
		for (Field f : new ArrayList<>(FIELDS)) tickField(f, now);
		if (now % 4 == 0) for (Rune r : new ArrayList<>(RUNES)) tickRune(r, now);
	}

	private static void tickOrbit(Orbit o, long now) {
		ServerPlayer p = o.cast.player;
		com.omnispell.costume.Tint.enter(p);
		ServerLevel level = o.cast.level;
		Vec3 center = p.position().add(0, 1.1, 0);
		double radius = 2.0;
		if (now % 2 == 0) {
			ParticleOptions dust = com.omnispell.compat.Particles.dust(Conjuring.tintFor(o.cast.spell), 1.5f);
			ParticleOptions mote = mote(AttackForms.element(o.cast.spell));
			for (int i = 0; i < o.orbs; i++) {
				double a = now * 0.22 + i * 2 * Math.PI / o.orbs;
				double x = center.x + Math.cos(a) * radius, z = center.z + Math.sin(a) * radius;
				level.sendParticles(dust, x, center.y, z, 2, 0.05, 0.05, 0.05, 0);
				level.sendParticles(mote, x, center.y, z, 1, 0.02, 0.02, 0.02, 0);
			}
		}
		if (now % 5 != 0) return;
		double each = base(o.cast) * share("orbit");
		for (LivingEntity e : Targeting.around(p, center, radius + 0.9, false)) {
			if (!hostile(p, e)) continue;
			Long last = o.struck.get(e.getUUID());
			if (last != null && now - last < 30) continue; // each foe at most every second and a half
			o.struck.put(e.getUUID(), now);
			e.invulnerableTime = 0;
			hit(o.cast, e, each, false, o.formed.add(e.getUUID()));
			Vec3 c = e.getBoundingBox().getCenter();
			level.sendParticles(ParticleTypes.CRIT, c.x, c.y, c.z, 6, 0.2, 0.3, 0.2, 0.1);
		}
	}

	private static void tickField(Field f, long now) {
		ServerPlayer p = f.cast.player;
		com.omnispell.costume.Tint.enter(p);
		ServerLevel level = f.level;
		if (now % 5 == 0) {
			Fx.ring(level, f.at.add(0, 0.15, 0), f.radius, Conjuring.tintFor(f.cast.spell), null);
			ParticleOptions mote = mote(AttackForms.element(f.cast.spell));
			level.sendParticles(mote, f.at.x, f.at.y + 0.5, f.at.z, 6, f.radius * 0.5, 0.3, f.radius * 0.5, 0.01);
		}
		String form = AttackForms.commandForm(f.cast.spell);
		boolean drags = "pull".equals(form) || "slam".equals(form);
		List<LivingEntity> inside = new ArrayList<>();
		for (LivingEntity e : Targeting.around(p, f.at, f.radius + 1.0, false)) {
			if (!hostile(p, e) || Math.abs(e.getY() - f.at.y) > 3) continue;
			if (e.position().subtract(f.at).multiply(1, 0, 1).length() > f.radius) continue;
			inside.add(e);
		}
		boolean strikes = (f.until - now) % 20 == 0;
		if (strikes) {
			double each = base(f.cast) * share("field");
			for (LivingEntity e : inside) {
				e.invulnerableTime = 0;
				hit(f.cast, e, each, false, !drags && f.formed.add(e.getUUID()));
			}
		}
		// A pulling field is a well: everything inside is dragged toward its heart, and no blow knocks it back out.
		if (drags) {
			for (LivingEntity e : inside) {
				if (!e.isAlive() || steadfast(e)) continue;
				Vec3 v = e.getDeltaMovement();
				if (strikes) v = new Vec3(0, Math.min(v.y, 0.1), 0);
				Vec3 in = f.at.subtract(e.position()).multiply(1, 0, 1);
				if (in.lengthSqr() < 0.3) {
					e.setDeltaMovement(v.x * 0.3, v.y, v.z * 0.3); // held at its heart
				} else {
					Vec3 pull = in.normalize().scale(0.1);
					e.setDeltaMovement(v.x * 0.5 + pull.x, v.y, v.z * 0.5 + pull.z);
				}
				e.hurtMarked = true;
			}
		}
	}

	private static void tickRune(Rune r, long now) {
		ServerLevel level = r.level;
		ServerPlayer p = r.cast.player;
		com.omnispell.costume.Tint.enter(p);
		if (now % 20 == 0) level.sendParticles(ParticleTypes.ENCHANT, r.at.x, r.at.y + 0.2, r.at.z, 4, 0.4, 0.05, 0.4, 0.2);
		if (p == null || p.isRemoved() || p.level() != level) return;
		LivingEntity sprung = null;
		for (LivingEntity e : Targeting.around(p, r.at, 1.6, false)) {
			if (!hostile(p, e)) continue;
			if (e.position().subtract(r.at).multiply(1, 0, 1).length() <= 1.3 && Math.abs(e.getY() - r.at.y) < 1.6) {
				sprung = e;
				break;
			}
		}
		if (sprung == null) return;
		RUNES.remove(r);
		int color = Conjuring.tintFor(r.cast.spell);
		Fx.ring(level, r.at.add(0, 0.1, 0), 1.6, color, null);
		level.sendParticles(mote(AttackForms.element(r.cast.spell)), r.at.x, r.at.y + 0.6, r.at.z, 24, 0.6, 0.5, 0.6, 0.05);
		level.playSound(null, BlockPos.containing(r.at), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1f, 1.2f);
		double base = base(r.cast);
		hit(r.cast, sprung, base, true, true);
		for (LivingEntity e : Targeting.around(p, r.at, 2.5, false)) if (e != sprung && hostile(p, e)) hit(r.cast, e, base * 0.5, false, false);
	}

	public static void clear() {
		ORBITS.clear();
		FIELDS.clear();
		RUNES.clear();
	}

	/** How many of a player's runes are waiting (for tests and the book). */
	public static int runes(ServerPlayer p) {
		int n = 0;
		for (Rune r : RUNES) if (r.owner.equals(p.getUUID())) n++;
		return n;
	}

	public static boolean orbiting(ServerPlayer p) {
		for (Orbit o : ORBITS) if (o.cast.player.getUUID().equals(p.getUUID())) return true;
		return false;
	}
}
