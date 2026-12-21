package com.omnispell.spell;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What a hit can leave on a foe that goes on working: made small, chained to a spot, its fate tied to its neighbours', doomed, or catching. */
public final class Curses {
	private Curses() {
	}

	/** The share of a blow on one linked foe that the others feel. */
	public static final double LINK = 0.4;

	private record Link(ServerPlayer owner, List<LivingEntity> bound, long until, int color) {
	}

	private static final List<Link> LINKS = new ArrayList<>();
	private static boolean sharing;

	static int shrinkTicks(int tier) {
		return 100 + 20 * tier;
	}

	static int tetherTicks(int tier) {
		return 80 + 20 * tier;
	}

	static void shrink(Cast cast, LivingEntity target, int tier) {
		Sizes.set(target, 0.5, shrinkTicks(tier));
		target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, shrinkTicks(tier), 0), cast.player);
		cast.level.sendParticles(ParticleTypes.POOF, target.getX(), target.getY() + 0.5, target.getZ(), 14, 0.3, 0.4, 0.3, 0.02);
		cast.level.playSound(null, target.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 1.0f, 1.5f);
	}

	/** Chained to the spot where it was hit: it can fight, but it cannot leave. */
	static void tether(Cast cast, LivingEntity target, int tier, int color) {
		ServerLevel level = cast.level;
		Vec3 post = target.position();
		level.playSound(null, target.blockPosition(), SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 1.0f, 0.8f);
		for (int t = 0; t < tetherTicks(tier); t += 4) {
			int at = t;
			Tasks.later(t, () -> {
				if (!target.isAlive() || target.isRemoved() || target.level() != level) return;
				if (at % 8 == 0) Fx.line(level, post.add(0, 0.1, 0), target.getBoundingBox().getCenter(), color, ParticleTypes.CRIT, 1);
				Vec3 home = post.subtract(target.position());
				double far = home.length();
				if (far < 2.5) return;
				Vec3 v = home.normalize().scale(Math.min(1.2, 0.25 * (far - 1.5)));
				target.setDeltaMovement(v.x, Math.max(-0.4, Math.min(0.4, v.y + 0.08)), v.z);
				target.hurtMarked = true;
			});
		}
	}

	/** The foes around it are tied to it: a share of what hurts one hurts them all. */
	static void link(Cast cast, LivingEntity target, int tier, int color) {
		List<LivingEntity> bound = new ArrayList<>(List.of(target));
		for (LivingEntity e : Targeting.around(cast.player, target.position(), 6, false)) {
			if (bound.size() >= 3 + tier / 2) break;
			if (e != target && Deliveries.hostile(cast.player, e)) bound.add(e);
		}
		if (bound.size() < 2) return;
		LINKS.removeIf(l -> l.bound.contains(target));
		LINKS.add(new Link(cast.player, bound, Tasks.now() + 100 + 20L * tier, color));
		cast.level.playSound(null, target.blockPosition(), SoundEvents.CHAIN_FALL, SoundSource.PLAYERS, 1.0f, 1.3f);
	}

	/** After any blow lands: whoever is tied to the one struck feels a share of it. */
	public static void afterHurt(LivingEntity struck, DamageSource source, float taken) {
		if (sharing || taken <= 0 || LINKS.isEmpty() || !(struck.level() instanceof ServerLevel level)) return;
		for (Link link : List.copyOf(LINKS)) {
			if (link.until <= Tasks.now() || !link.bound.contains(struck)) continue;
			sharing = true;
			try {
				for (LivingEntity e : link.bound) {
					if (e == struck || !e.isAlive() || e.level() != level) continue;
					e.invulnerableTime = 0;
					e.omni$hurtServer(level, level.damageSources().indirectMagic(link.owner, link.owner), (float) (taken * LINK));
					Fx.line(level, struck.getBoundingBox().getCenter(), e.getBoundingBox().getCenter(), link.color, null, 1);
				}
			} finally {
				sharing = false;
			}
			return;
		}
	}

	/** Three beats, then it bursts, wherever it has got to by then. */
	static void doom(Cast cast, LivingEntity target, double base, int color) {
		ServerLevel level = cast.level;
		Vec3[] at = {target.position()};
		for (int i = 0; i < 3; i++) {
			int beat = i;
			Tasks.later(1 + i * 20, () -> {
				if (target.isAlive() && target.level() == level) at[0] = target.position();
				Fx.ring(level, at[0].add(0, target.getBbHeight() + 0.4, 0), 0.9 - 0.25 * beat, color, ParticleTypes.SOUL);
				level.playSound(null, at[0].x, at[0].y, at[0].z, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 1.0f, 0.7f + 0.3f * beat);
			});
		}
		Tasks.later(61, () -> {
			if (target.isAlive() && target.level() == level) at[0] = target.position();
			if (cast.player.level() != level) return;
			level.sendParticles(ParticleTypes.EXPLOSION, at[0].x, at[0].y + 0.8, at[0].z, 2, 0.3, 0.3, 0.3, 0);
			Fx.ring(level, at[0].add(0, 0.4, 0), 3, color, null);
			level.playSound(null, at[0].x, at[0].y, at[0].z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7f, 1.4f);
			for (LivingEntity e : Targeting.around(cast.player, at[0].add(0, 0.8, 0), 3, false)) {
				if (e != target && !Deliveries.hostile(cast.player, e)) continue;
				e.invulnerableTime = 0;
				CombatEffects.strike(cast, e, base * (e == target ? 0.7 : 0.4), false);
			}
		});
	}

	/** A second later, every ill on it (and the fire) is on the foes close by as well. */
	static void contagion(Cast cast, LivingEntity target) {
		ServerLevel level = cast.level;
		Tasks.later(20, () -> {
			if (target.isRemoved() && !target.isDeadOrDying() || target.level() != level || cast.player.level() != level) return;
			List<MobEffectInstance> ills = new ArrayList<>();
			for (MobEffectInstance i : target.getActiveEffects()) if (!i.getEffect().value().isBeneficial() && !i.isInfiniteDuration()) ills.add(i);
			int fire = target.getRemainingFireTicks();
			if (ills.isEmpty() && fire <= 0) return;
			for (LivingEntity e : Targeting.around(cast.player, target.getBoundingBox().getCenter(), 5, false)) {
				if (e == target || !Deliveries.hostile(cast.player, e)) continue;
				for (MobEffectInstance i : ills) e.addEffect(new MobEffectInstance(i.getEffect(), Math.max(40, i.getDuration()), i.getAmplifier()), cast.player);
				if (fire > 0) e.igniteForTicks(fire);
				Fx.line(level, target.getBoundingBox().getCenter(), e.getBoundingBox().getCenter(), 0x7CB342, ParticleTypes.ITEM_SLIME, 1);
			}
			level.playSound(null, target.blockPosition(), SoundEvents.SLIME_SQUISH, SoundSource.PLAYERS, 1.0f, 0.7f);
		});
	}

	public static void tick() {
		if (LINKS.isEmpty() || Tasks.now() % 10 != 0) return;
		LINKS.removeIf(l -> l.until <= Tasks.now() || l.bound.stream().filter(LivingEntity::isAlive).count() < 2);
		for (Link l : LINKS) {
			LivingEntity before = null;
			for (LivingEntity e : l.bound) {
				if (!e.isAlive()) continue;
				if (before != null && before.level() == e.level()) Fx.line((ServerLevel) e.level(), before.getBoundingBox().getCenter(), e.getBoundingBox().getCenter(), l.color, null, 1);
				before = e;
			}
		}
	}

	public static void clear() {
		LINKS.clear();
	}
}
