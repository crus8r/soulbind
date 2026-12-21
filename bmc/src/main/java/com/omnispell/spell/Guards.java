package com.omnispell.spell;

import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/** More shapes for a defense: orbs that each stop a blow, a mirror for arrows, a giant's body or a small one, and a pounce. */
public final class Guards {
	private Guards() {
	}

	private static final class Orbs {
		final Cast cast;
		final long until;
		int left;

		Orbs(Cast cast, long until, int left) {
			this.cast = cast;
			this.until = until;
			this.left = left;
		}
	}

	private record Mirror(Cast cast, long until) {
	}

	private static final Map<UUID, Orbs> ORBS = new HashMap<>();
	private static final Map<UUID, Mirror> MIRRORS = new HashMap<>();

	private static int tier(Spell spell) {
		return Math.max(1, Math.min(5, spell.tier));
	}

	public static int orbs(Spell spell) {
		return 2 + tier(spell) / 2 + (spell.hasCharge("Sparsus") ? 1 : 0);
	}

	static void orbs(Cast cast, int ticks) {
		ORBS.put(cast.player.getUUID(), new Orbs(cast, Tasks.now() + ticks, orbs(cast.spell)));
		cast.level.playSound(null, cast.player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0f, 1.2f);
	}

	public static int orbsLeft(ServerPlayer p) {
		Orbs o = ORBS.get(p.getUUID());
		return o == null || o.until <= Tasks.now() ? 0 : o.left;
	}

	/** A blow meets an orb: the orb takes all of it and bursts at whoever struck. */
	static boolean stops(ServerPlayer p, DamageSource source) {
		if (orbsLeft(p) <= 0 || !(source.getEntity() instanceof LivingEntity striker) || striker == p || p.invulnerableTime > 10) return false;
		if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return false;
		Orbs o = ORBS.get(p.getUUID());
		o.left--;
		p.invulnerableTime = 20; // the rest of the same flurry is spent on it too
		ServerLevel level = p.serverLevel();
		Vec3 at = p.getBoundingBox().getCenter();
		level.sendParticles(com.omnispell.compat.Particles.dust(Conjuring.tintFor(o.cast.spell), 1.5f), at.x, at.y, at.z, 20, 0.6, 0.6, 0.6, 0);
		level.playSound(null, p.blockPosition(), SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.0f, 0.9f);
		if (source.getDirectEntity() instanceof Projectile shot) shot.discard();
		if (striker.distanceToSqr(p) < 36) {
			Fx.line(level, at, striker.getBoundingBox().getCenter(), Conjuring.tintFor(o.cast.spell), null, 2);
			float back = 1 + tier(o.cast.spell);
			Tasks.later(1, () -> {
				if (striker.isAlive()) striker.omni$hurtServer(level, level.damageSources().indirectMagic(p, p), back);
			});
		}
		return true;
	}

	static void mirror(Cast cast, int ticks) {
		MIRRORS.put(cast.player.getUUID(), new Mirror(cast, Tasks.now() + ticks));
	}

	static double giant(Spell spell) {
		return spell.hasCharge("Maxima") ? 2.0 : 1.6;
	}

	static void giant(Cast cast, int ticks) {
		ServerPlayer p = cast.player;
		double times = giant(cast.spell);
		if (Sizes.room(p, times)) Sizes.set(p, times, ticks);
		else cast.tell("There is no room here to grow.");
		p.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, ticks, tier(cast.spell) >= 4 ? 1 : 0, false, true, true));
		p.addEffect(new MobEffectInstance(MobEffects.HEALTH_BOOST, ticks, 1, false, true, true));
		p.heal(8);
		cast.level.playSound(null, p.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.5f, 0.7f);
	}

	static double dodge(Spell spell) {
		return 20 + 5 * tier(spell);
	}

	static void tiny(Cast cast, int ticks) {
		ServerPlayer p = cast.player;
		Sizes.set(p, 0.4, ticks);
		p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, ticks, 1, false, true, true));
		Modifiers.add(p, "evasion", Math.max(Modifiers.value(p, "evasion"), dodge(cast.spell)), ticks);
		cast.level.sendParticles(ParticleTypes.POOF, p.getX(), p.getY() + 0.8, p.getZ(), 14, 0.3, 0.5, 0.3, 0.02);
		cast.level.playSound(null, p.blockPosition(), SoundEvents.PUFFER_FISH_BLOW_OUT, SoundSource.PLAYERS, 1.0f, 1.5f);
	}

	static double pounceRadius(Spell spell) {
		return 3 + 0.3 * tier(spell);
	}

	static double pounceHearts(Spell spell) {
		return (3 + 1.5 * tier(spell)) / 2;
	}

	/** You spring the way you look, and where you come down the ground shakes. */
	static void pounce(Cast cast) {
		ServerPlayer p = cast.player;
		Vec3 ahead = p.getLookAngle().multiply(1, 0, 1);
		ahead = ahead.lengthSqr() > 1e-4 ? ahead.normalize().scale(0.9) : Vec3.ZERO;
		p.setDeltaMovement(ahead.x, 0.85, ahead.z);
		p.hurtMarked = true;
		cast.level.playSound(null, p.blockPosition(), SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.8f, 0.9f);
		fall(cast, 0);
	}

	private static void fall(Cast cast, int waited) {
		Tasks.later(1, () -> {
			ServerPlayer p = cast.player;
			if (!p.isAlive() || p.isRemoved() || p.level() != cast.level || waited > 100) return;
			p.fallDistance = 0;
			if (waited < 6 || !p.onGround() && !p.isInWater()) {
				fall(cast, waited + 1);
				return;
			}
			double radius = pounceRadius(cast.spell);
			Vec3 at = p.position();
			ServerLevel level = cast.level;
			var under = level.getBlockState(p.getOnPos());
			if (!under.isAir()) level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, under), at.x, at.y + 0.1, at.z, 60, radius / 2, 0.1, radius / 2, 0.2);
			Fx.ring(level, at.add(0, 0.2, 0), radius, Conjuring.tintFor(cast.spell), null);
			level.playSound(null, p.blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 1.0f, 0.9f);
			for (LivingEntity e : Targeting.around(p, at, radius, false)) {
				if (!Deliveries.hostile(p, e)) continue;
				e.omni$hurtServer(level, level.damageSources().indirectMagic(p, p), (float) (pounceHearts(cast.spell) * 2));
				if (MobControl.immune(e) || com.omnispell.boss.Bosses.defOf(e) != null) continue;
				Vec3 away = e.position().subtract(at).multiply(1, 0, 1);
				away = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize().scale(0.5);
				e.setDeltaMovement(away.x, 0.5, away.z);
				e.hurtMarked = true;
			}
		});
	}

	// ------------------------------------------------------------------ toggles that answer a kill or a cast

	/** Aftermath: what you slay bursts. Harvest: it gives back mana. */
	public static void onKill(ServerPlayer p, LivingEntity slain) {
		double burst = Modifiers.value(p, "aftermath");
		if (burst > 0) {
			ServerLevel level = p.serverLevel();
			Vec3 at = slain.getBoundingBox().getCenter();
			float harm = (float) (burst * com.omnispell.Omnispell.CONFIG.valueScale);
			Tasks.later(4, () -> { // one falling may set off the next
				if (p.level() != level) return;
				level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
				level.playSound(null, at.x, at.y, at.z, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.5f, 1.6f);
				for (LivingEntity e : Targeting.around(p, at, 3.5, false)) {
					if (!Deliveries.hostile(p, e)) continue;
					e.invulnerableTime = 0;
					e.omni$hurtServer(level, level.damageSources().indirectMagic(p, p), harm);
				}
			});
		}
		double harvest = Modifiers.value(p, "harvest");
		if (harvest > 0) {
			var data = PlayerStore.get(p);
			for (ManaPool pool : ManaPool.values()) { // a share of each, since the reserves are of very different sizes
				double max = com.omnispell.player.Mana.max(p, pool);
				data.mana[pool.ordinal()] = Math.min(Math.max(data.mana[pool.ordinal()], max), data.mana[pool.ordinal()] + max * harvest / 100);
			}
			Fx.line(p.serverLevel(), slain.getBoundingBox().getCenter(), p.getBoundingBox().getCenter(), 0x6FD3FF, ParticleTypes.ENCHANT, 1);
		}
	}

	/** Quickstep: each spell you cast puts a spring in your step. */
	static void onCast(ServerPlayer p) {
		if (Modifiers.has(p, "quickstep")) p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 2, false, false, true));
	}

	// ------------------------------------------------------------------ every tick

	public static void tick(MinecraftServer server) {
		long now = Tasks.now();
		for (Iterator<Map.Entry<UUID, Orbs>> it = ORBS.entrySet().iterator(); it.hasNext(); ) {
			var entry = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
			Orbs o = entry.getValue();
			if (p == null || !p.isAlive() || o.until <= now || o.left <= 0) {
				it.remove();
				continue;
			}
			if (now % 2 != 0) continue;
			com.omnispell.costume.Tint.enter(p);
			var dust = com.omnispell.compat.Particles.dust(Conjuring.tintFor(o.cast.spell), 1.8f);
			for (int i = 0; i < o.left; i++) {
				double a = now * 0.12 + i * Math.PI * 2 / o.left;
				double r = 0.6 + p.getBbWidth();
				p.serverLevel().sendParticles(dust, p.getX() + Math.cos(a) * r, p.getY() + p.getBbHeight() * 0.65, p.getZ() + Math.sin(a) * r, 2, 0.04, 0.04, 0.04, 0);
			}
		}
		for (Iterator<Map.Entry<UUID, Mirror>> it = MIRRORS.entrySet().iterator(); it.hasNext(); ) {
			var entry = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(entry.getKey());
			if (p == null || !p.isAlive() || entry.getValue().until <= now) {
				it.remove();
				continue;
			}
			com.omnispell.costume.Tint.enter(p);
			reflect(p, entry.getValue());
		}
	}

	private static void reflect(ServerPlayer p, Mirror mirror) {
		ServerLevel level = p.serverLevel();
		int color = Conjuring.tintFor(mirror.cast.spell);
		if (Tasks.now() % 8 == 0) Fx.ring(level, p.position().add(0, p.getBbHeight() * 0.6, 0), 1.2, color, null);
		List<Projectile> shots = new ArrayList<>(level.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(3.5), x -> x.isAlive() && x.getOwner() != p));
		for (Projectile shot : shots) {
			Vec3 v = shot.getDeltaMovement();
			Vec3 to = p.getBoundingBox().getCenter().subtract(shot.position());
			if (shot.getOwner() instanceof net.minecraft.world.entity.player.Player || v.lengthSqr() < 0.01 || v.dot(to) <= 0) continue; // a friend's, spent, or flying past
			turn(p, shot, Math.max(1.0, v.length() * 1.2));
			level.sendParticles(ParticleTypes.ENCHANTED_HIT, shot.getX(), shot.getY(), shot.getZ(), 8, 0.1, 0.1, 0.1, 0.1);
			level.playSound(null, p.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.8f, 1.6f);
		}
	}

	/** Turns a shot round, at whoever loosed it if they are still there. */
	private static void turn(ServerPlayer p, Projectile shot, double speed) {
		var from = shot.getOwner();
		Vec3 v = shot.getDeltaMovement();
		Vec3 back = from != null && from != p && from.isAlive() && from.level() == shot.level() ? from.getBoundingBox().getCenter().subtract(shot.position()).normalize().add(0, 0.08, 0)
				: v.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : v.normalize().scale(-1);
		shot.setOwner(p);
		shot.setDeltaMovement(back.scale(speed));
		shot.hurtMarked = true;
	}

	/** A shot that has just struck a ward goes back the way it came. The blow itself must do nothing, or the game would spend the arrow. */
	static void sendBack(ServerPlayer p, net.minecraft.world.entity.Entity direct, double share) {
		if (!(direct instanceof Projectile shot)) return;
		p.invulnerableTime = 20;
		double speed = Math.max(0.6, shot.getDeltaMovement().length() * share);
		var from = shot.getOwner();
		Tasks.later(1, () -> { // once the game has done with the hit
			if (shot.isRemoved()) return;
			shot.setOwner(from);
			turn(p, shot, speed);
		});
	}

	public static void clear() {
		ORBS.clear();
		MIRRORS.clear();
	}
}
