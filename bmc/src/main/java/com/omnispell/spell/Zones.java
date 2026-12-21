package com.omnispell.spell;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a conjured place does while it stands. A hearth draws hostile creatures to its fire (and, cast in
 * malice, burns those that reach it); an alcove mends you and your friends inside it; a canopy hides those
 * beneath it.
 */
public final class Zones {
	private Zones() {
	}

	public enum Kind { LURE, MEND, HIDE, BLADES }

	private record Zone(Kind kind, ServerLevel level, Vec3 at, double radius, long until, UUID owner, boolean burn, double strength, BlockPos anchor, LivingEntity pinned) {
	}

	private static final List<Zone> ALL = new ArrayList<>();

	/** Commands that draw things in. */
	public static boolean pulls(Spell spell) {
		for (String id : spell.words) {
			if (id.equals("command:Attract") || id.equals("command:Gather") || id.equals("command:Retract") || id.equals("command:Summon") || id.equals("command:Call")) return true;
		}
		return "pull".equals(spell.planned("form")) || spell.plannedExtra("lure");
	}

	public static boolean malicious(Spell spell) {
		for (String id : spell.words) {
			if (id.equals("intention:Malice") || id.equals("intention:Weakening") || id.equals("intention:Banishment") || id.equals("intention:Binding")) return true;
		}
		return false;
	}

	/** A fire at {@code anchor} that draws hostile creatures in for {@code ticks}; it ends early if the fire is put out. */
	public static void lure(ServerLevel level, BlockPos anchor, double radius, int ticks, ServerPlayer owner, boolean burn, double strength) {
		ALL.add(new Zone(Kind.LURE, level, Vec3.atBottomCenterOf(anchor), radius, Tasks.now() + ticks, owner.getUUID(), burn, strength, anchor.immutable(), null));
	}

	public static void mend(ServerLevel level, Vec3 at, double radius, int ticks, ServerPlayer owner, double perSecond) {
		ALL.add(new Zone(Kind.MEND, level, at, radius, Tasks.now() + ticks, owner.getUUID(), false, perSecond, null, null));
	}

	public static void hide(ServerLevel level, Vec3 at, double radius, int ticks, ServerPlayer owner) {
		ALL.add(new Zone(Kind.HIDE, level, at, radius, Tasks.now() + ticks, owner.getUUID(), false, 0, null, null));
	}

	/**
	 * A ring of blades: hostile creatures that cross it are cut ({@code damage} health) and slowed. Around a pinned
	 * creature, it is held where it stands and cut whenever it strains against the ring.
	 */
	public static void blades(ServerLevel level, Vec3 at, double radius, int ticks, ServerPlayer owner, double damage, LivingEntity pinned) {
		ALL.add(new Zone(Kind.BLADES, level, at, radius, Tasks.now() + ticks, owner.getUUID(), false, damage, null, pinned));
	}

	public static void tick(MinecraftServer server) {
		if (ALL.isEmpty()) return;
		long now = Tasks.now();
		if (now % 5 != 0) return;
		ALL.removeIf(z -> now >= z.until || (z.anchor != null && !z.level.getBlockState(z.anchor).is(net.minecraft.world.level.block.Blocks.CAMPFIRE)
				&& !z.level.getBlockState(z.anchor).is(net.minecraft.world.level.block.Blocks.SOUL_CAMPFIRE)));
		for (Zone z : new ArrayList<>(ALL)) {
			ServerPlayer owner = server.getPlayerList().getPlayer(z.owner);
			com.omnispell.costume.Tint.enter(owner);
			AABB box = new AABB(z.at, z.at).inflate(z.radius, Math.max(3, z.radius / 2), z.radius);
			switch (z.kind) {
				case LURE -> {
					for (Mob m : z.level.getEntitiesOfClass(Mob.class, box, e -> e instanceof Enemy && e.isAlive())) {
						if (com.omnispell.boss.Bosses.defOf(m) != null || (owner != null && Defenses.ally(owner, m))) continue;
						double d = m.position().distanceTo(z.at);
						if (d > z.radius) continue;
						m.getNavigation().moveTo(z.at.x, z.at.y, z.at.z, 1.0 + 0.3 * z.strength);
						Vec3 to = z.at.subtract(m.position()).multiply(1, 0, 1);
						if (to.lengthSqr() > 1e-3) {
							Vec3 v = to.normalize().scale(0.08 + 0.12 * z.strength);
							m.setDeltaMovement(m.getDeltaMovement().add(v.x, 0, v.z));
							m.hurtMarked = true;
						}
						if (z.burn && d < 2.2) {
							m.setRemainingFireTicks(Math.max(m.getRemainingFireTicks(), 80));
							if (now % 20 == 0) m.omni$hurtServer(z.level, z.level.damageSources().inFire(), 1.5f);
						}
					}
					if (now % 10 == 0) z.level.sendParticles(ParticleTypes.FLAME, z.at.x, z.at.y + 0.8, z.at.z, 4, 0.4, 0.3, 0.4, 0.02);
				}
				case MEND -> {
					if (now % 20 != 0) break;
					for (LivingEntity e : z.level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
						boolean friend = owner != null && (e == owner || Defenses.ally(owner, e));
						if (!friend || e.position().distanceTo(z.at) > z.radius) continue;
						e.heal((float) z.strength);
						z.level.sendParticles(ParticleTypes.HEART, e.getX(), e.getY() + e.getBbHeight() + 0.3, e.getZ(), 1, 0.2, 0.1, 0.2, 0);
					}
				}
				case BLADES -> {
					if (now % 10 != 0) break;
					var source = owner != null ? z.level.damageSources().indirectMagic(owner, owner) : z.level.damageSources().magic();
					if (z.pinned != null) {
						LivingEntity held = z.pinned;
						if (!held.isAlive()) break;
						held.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 6, false, false));
						Vec3 off = held.position().subtract(z.at).multiply(1, 0, 1);
						if (off.length() > 0.6) {
							// it strains against the ring: cut, and set back at its heart
							held.omni$hurtServer(z.level, source, (float) z.strength);
							held.teleportTo(z.at.x, held.getY(), z.at.z);
							z.level.sendParticles(ParticleTypes.CRIT, held.getX(), held.getY() + 1, held.getZ(), 6, 0.3, 0.4, 0.3, 0.1);
						}
						break;
					}
					for (Mob m : z.level.getEntitiesOfClass(Mob.class, box, e -> e instanceof Enemy && e.isAlive())) {
						if (com.omnispell.boss.Bosses.defOf(m) != null || (owner != null && Defenses.ally(owner, m))) continue;
						double d = m.position().subtract(z.at).multiply(1, 0, 1).length();
						if (Math.abs(d - z.radius) > 1.3) continue;
						m.omni$hurtServer(z.level, source, (float) z.strength);
						m.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, true));
						z.level.sendParticles(ParticleTypes.CRIT, m.getX(), m.getY() + 1, m.getZ(), 6, 0.3, 0.4, 0.3, 0.1);
					}
				}
				case HIDE -> {
					for (LivingEntity e : z.level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
						boolean friend = owner != null && (e == owner || Defenses.ally(owner, e));
						if (!friend || e.position().distanceTo(z.at) > z.radius) continue;
						e.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 30, 0, false, false));
					}
				}
			}
		}
	}

	public static void clear() {
		ALL.clear();
	}
}
