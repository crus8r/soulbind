package com.omnispell.spell;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Attacks that land more than once: a breath held in a cone, a blade that flies out and back, a bolt that ricochets, a rain of shards. */
final class Barrages {
	private Barrages() {
	}

	static final int BREATHS = 5;
	static final int RAIN_TICKS = 60;

	private static int tier(Spell spell) {
		return Math.max(1, Math.min(5, spell.tier));
	}

	static double breathReach(Spell spell) {
		return 6 + 0.5 * tier(spell) + (spell.hasCharge("Maxima") ? 2 : 0);
	}

	static double rainRadius(Spell spell) {
		return 3 + 0.5 * tier(spell) + (spell.hasCharge("Maxima") ? 1.5 : 0);
	}

	static int bounces(Spell spell) {
		return 3 + tier(spell) / 2 + (spell.hasCharge("Sparsus") ? 2 : 0);
	}

	/** A hit from a barrage: the first on each foe carries the whole spell, the rest only the blow. */
	private static void land(Cast cast, LivingEntity e, double damage, boolean first, Set<UUID> marked) {
		e.invulnerableTime = 0;
		if (marked.add(e.getUUID())) Deliveries.hit(cast, e, damage, first, true);
		else CombatEffects.strike(cast, e, damage, false);
	}

	private static boolean here(Cast cast) {
		return cast.player.isAlive() && !cast.player.isRemoved() && cast.player.level() == cast.level;
	}

	/** Two seconds of it, out of the wand in a cone that turns as you turn. */
	static boolean breath(Cast cast) {
		ServerPlayer p = cast.player;
		ServerLevel level = cast.level;
		double reach = breathReach(cast.spell), each = Deliveries.base(cast) * Deliveries.share("breath");
		int color = Conjuring.tintFor(cast.spell);
		ParticleOptions mote = Deliveries.mote(AttackForms.element(cast.spell));
		Set<UUID> marked = new HashSet<>();
		for (int t = 1; t <= BREATHS * 10; t += 2) {
			int at = t;
			Tasks.later(t, () -> {
				if (!here(cast)) return;
				Vec3 hand = Targeting.hand(p), look = p.getLookAngle();
				var random = level.getRandom();
				for (int i = 0; i < 7; i++) {
					double far = 0.6 + random.nextDouble() * reach;
					Vec3 dot = hand.add(look.scale(far)).add((random.nextDouble() - 0.5) * far * 0.7, (random.nextDouble() - 0.5) * far * 0.45, (random.nextDouble() - 0.5) * far * 0.7);
					level.sendParticles(i < 3 ? com.omnispell.compat.Particles.dust(color, 1.3f) : mote, dot.x, dot.y, dot.z, 0, look.x, look.y, look.z, 0.12);
				}
				if (at % 10 != 1) return;
				Fx.sound(level, p.position(), cast.spell.code.element, 0.5f);
				boolean first = marked.isEmpty();
				for (LivingEntity e : Targeting.cone(p, reach, 28)) {
					if (!Deliveries.foe(p, e) || !p.hasLineOfSight(e)) continue;
					land(cast, e, each, first, marked);
					first = false;
				}
			});
		}
		return true;
	}

	/** Out along your aim and back to your hand, cutting whatever it passes both ways. */
	static boolean boomerang(Cast cast) {
		ServerPlayer p = cast.player;
		ServerLevel level = cast.level;
		Vec3 from = Targeting.hand(p);
		double far = Math.min(cast.range, 14);
		Vec3 end = from.add(p.getLookAngle().scale(far));
		var wall = level.clip(new ClipContext(from, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
		if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation().subtract(p.getLookAngle().scale(0.4));
		Vec3 turn = end;
		int leg = Math.max(4, (int) Math.round(from.distanceTo(turn) * 0.9));
		double each = Deliveries.base(cast) * Deliveries.share("boomerang");
		int color = Conjuring.tintFor(cast.spell);
		ParticleOptions dust = com.omnispell.compat.Particles.dust(color, 1.2f), mote = Deliveries.mote(AttackForms.element(cast.spell));
		Set<UUID> marked = new HashSet<>(), out = new HashSet<>(), back = new HashSet<>();
		Vec3[] last = {from};
		for (int t = 1; t <= leg * 2; t++) {
			int at = t;
			Tasks.later(t, () -> {
				if (!here(cast)) return;
				boolean going = at <= leg;
				Vec3 now = going ? from.lerp(turn, at / (double) leg) : turn.lerp(Targeting.hand(p), (at - leg) / (double) leg);
				for (int i = 0; i < 6; i++) {
					double a = at * 1.1 + i * Math.PI / 3;
					level.sendParticles(dust, now.x + Math.cos(a) * 0.5, now.y, now.z + Math.sin(a) * 0.5, 1, 0, 0, 0, 0);
				}
				level.sendParticles(mote, now.x, now.y, now.z, 1, 0.1, 0.05, 0.1, 0);
				if (at % 4 == 0) level.playSound(null, now.x, now.y, now.z, SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.5f, 1.6f);
				Vec3 mid = last[0].lerp(now, 0.5);
				double wide = last[0].distanceTo(now) / 2 + 1.1;
				last[0] = now;
				for (LivingEntity e : Targeting.around(p, mid, wide, false)) {
					if (!Deliveries.foe(p, e) || !(going ? out : back).add(e.getUUID())) continue;
					land(cast, e, each, marked.isEmpty(), marked);
				}
			});
		}
		return true;
	}

	/** It strikes one foe and leaps on to the next near it, weaker each time. */
	static boolean ricochet(Cast cast) {
		ServerPlayer p = cast.player;
		LivingEntity first = Targeting.entity(p, cast.range);
		if (first == null || !Deliveries.foe(p, first)) first = Deliveries.nearestAhead(p, cast.range, 40);
		Vec3 hand = Targeting.hand(p);
		if (first == null) {
			Fx.play(cast.level, cast.spell.visual, hand, Targeting.point(p, cast.range));
			cast.cooldownFactor = 0.5;
			return true;
		}
		leap(cast, hand, first, Deliveries.base(cast) * Deliveries.share("ricochet"), bounces(cast.spell), new HashSet<>());
		return true;
	}

	private static void leap(Cast cast, Vec3 from, LivingEntity e, double damage, int left, Set<UUID> struck) {
		Vec3 at = e.getBoundingBox().getCenter();
		Fx.line(cast.level, from, at, Conjuring.tintFor(cast.spell), Deliveries.mote(AttackForms.element(cast.spell)), 3);
		cast.level.playSound(null, e.blockPosition(), SoundEvents.AMETHYST_CLUSTER_HIT, SoundSource.PLAYERS, 1.0f, 0.8f + 0.15f * struck.size());
		land(cast, e, damage, struck.isEmpty(), struck);
		if (left <= 0) return;
		Tasks.later(4, () -> {
			if (!here(cast)) return;
			LivingEntity next = null;
			double best = Double.MAX_VALUE;
			for (LivingEntity near : Targeting.around(cast.player, at, 8, false)) {
				if (struck.contains(near.getUUID()) || !Deliveries.hostile(cast.player, near)) continue;
				Vec3 there = near.getBoundingBox().getCenter();
				if (cast.level.clip(new ClipContext(at, there, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, cast.player)).getType() != HitResult.Type.MISS) continue;
				if (there.distanceToSqr(at) < best) {
					best = there.distanceToSqr(at);
					next = near;
				}
			}
			if (next != null) leap(cast, at, next, damage * 0.85, left - 1, struck);
		});
	}

	/** Three seconds of shards falling where you aim, each on one of the foes beneath or on the ground between them. */
	static boolean rain(Cast cast) {
		ServerPlayer p = cast.player;
		ServerLevel level = cast.level;
		LivingEntity aimed = Targeting.entity(p, cast.range);
		Vec3 at = aimed != null ? aimed.position() : Deliveries.ground(level, Targeting.point(p, cast.range));
		double radius = rainRadius(cast.spell), each = Deliveries.base(cast) * Deliveries.share("rain");
		int color = Conjuring.tintFor(cast.spell);
		ParticleOptions mote = Deliveries.mote(AttackForms.element(cast.spell));
		Set<UUID> marked = new HashSet<>();
		java.util.Map<UUID, Long> ready = new java.util.HashMap<>();
		Fx.ring(level, at.add(0, 0.2, 0), radius, color, null);
		for (int t = 3; t <= RAIN_TICKS; t += 3) {
			int beat = t;
			Tasks.later(t, () -> {
				if (!here(cast)) return;
				var random = level.getRandom();
				List<LivingEntity> under = new ArrayList<>();
				for (LivingEntity e : Targeting.around(p, at.add(0, 1, 0), radius, false))
					if (Deliveries.hostile(p, e) && ready.getOrDefault(e.getUUID(), 0L) <= Tasks.now()) under.add(e);
				LivingEntity e = under.isEmpty() ? null : under.get(random.nextInt(under.size()));
				double a = random.nextDouble() * Math.PI * 2, r = Math.sqrt(random.nextDouble()) * radius;
				Vec3 down = e != null ? e.getBoundingBox().getCenter() : at.add(Math.cos(a) * r, 0.1, Math.sin(a) * r);
				Fx.line(level, down.add(0.8, 7, 0.4), down, color, mote, 1);
				if (beat % 9 == 0) level.playSound(null, down.x, down.y, down.z, SoundEvents.TRIDENT_HIT_GROUND, SoundSource.PLAYERS, 0.5f, 1.4f);
				if (e == null) return;
				ready.put(e.getUUID(), Tasks.now() + 10);
				land(cast, e, each, marked.isEmpty(), marked);
			});
		}
		cast.cooldownFactor = 1.25;
		return true;
	}
}
