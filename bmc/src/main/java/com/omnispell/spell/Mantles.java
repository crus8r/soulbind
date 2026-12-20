package com.omnispell.spell;

import com.omnispell.net.OmniNet;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * A mantle: armor of the spell's own stuff laid over its wearer for a while, drawn over whatever they already wear
 * (nether brick for fire, stone for earth, ice, moss, quartz...). It has its stuff's nature: fire's keeps flame off and
 * burns whatever strikes or brushes against its wearer, earth's hardens, ice's chills what strikes, nature's mends.
 */
public final class Mantles {
	private Mantles() {
	}

	private record Worn(LivingEntity wearer, String element, String look, long until, UUID caster) {
	}

	private static final Map<UUID, Worn> WORN = new HashMap<>();

	/** The look of a mantle: the stuff its words name, else its element's stone. */
	public static String lookFor(Spell spell) {
		for (String id : spell.words) {
			String look = switch (id) {
				case "base:Metal", "base:Magnetism", "base:Mercury" -> "iron";
				case "base:Crystal" -> "amethyst";
				case "base:Obsidian" -> "obsidian";
				case "base:Sand", "base:Dust" -> "sandstone";
				case "base:Mud" -> "mud_brick";
				case "base:Ice", "base:Frost", "base:Frostbite", "base:Sleet" -> "ice";
				case "base:Earth", "base:Gravity", "base:Pressure" -> "stone";
				case "base:Wood", "base:Nature", "base:Vine", "base:Verdant", "base:Thorn" -> "moss";
				case "base:Lava" -> "nether_brick";
				default -> null;
			};
			if (look != null) return look;
		}
		return switch (AttackForms.element(spell)) {
			case "fire" -> "nether_brick";
			case "stone" -> "stone";
			case "ice" -> "ice";
			case "water" -> "prismarine";
			case "nature" -> "moss";
			case "light" -> "quartz";
			case "shadow" -> "blackstone";
			case "void" -> "purpur";
			case "blood" -> "red_nether_brick";
			case "wind" -> "calcite";
			case "storm" -> "copper";
			case "arcane" -> "amethyst";
			default -> "deepslate";
		};
	}

	/** The mantle's stuff, in words for the book. */
	public static String material(Spell spell) {
		return switch (lookFor(spell)) {
			case "nether_brick" -> "nether brick";
			case "red_nether_brick" -> "red nether brick";
			case "mud_brick" -> "mud brick";
			case "iron" -> "iron";
			default -> lookFor(spell);
		};
	}

	/** What a mantle of this element does, in words for the book. */
	public static String nature(String element) {
		return switch (element) {
			case "fire" -> "fire can't hurt you, and anything that strikes you or brushes against you catches fire.";
			case "stone" -> "it hardens you, so blows land much softer.";
			case "ice" -> "blows land softer, and whatever strikes you is chilled and slowed.";
			case "water" -> "blows land softer, you breathe underwater, and whatever strikes you is washed back.";
			case "nature" -> "blows land softer, it slowly mends you, and whatever strikes you is cut by its thorns.";
			case "light" -> "blows land softer, it slowly mends you, and whatever strikes you is lit up for all to see.";
			case "shadow" -> "blows land softer, and whatever strikes you is blinded for a moment.";
			case "void" -> "blows land softer, you fall slowly, and whatever strikes you is flung away.";
			case "blood" -> "blows land softer, and every blow you strike heals you a little.";
			case "wind" -> "blows land softer, you move faster, and whatever strikes you is blown back.";
			case "storm" -> "blows land softer, you move faster, and whatever strikes you may be shocked.";
			default -> "blows land softer.";
		};
	}

	/** Lays a mantle on someone for a while. */
	public static void put(ServerPlayer caster, LivingEntity wearer, Spell spell, int ticks) {
		String element = AttackForms.element(spell);
		String look = lookFor(spell);
		WORN.put(wearer.getUUID(), new Worn(wearer, element, look, Tasks.now() + ticks, caster.getUUID()));
		show(wearer, "mantle:" + look, ticks);
		ServerLevel level = (ServerLevel) wearer.level();
		level.sendParticles(particle(element), wearer.getX(), wearer.getY() + 1, wearer.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
		level.omni$playSound(null, wearer.blockPosition(), net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_NETHERITE, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 0.8f);
	}

	private static void show(LivingEntity wearer, String look, int ticks) {
		if (!(wearer.level() instanceof ServerLevel level)) return;
		OmniNet.RitualArmor packet = new OmniNet.RitualArmor(wearer.getId(), look, 0xFFFFFF, ticks);
		for (ServerPlayer viewer : level.players()) ServerPlayNetworking.send(viewer, packet);
	}

	public static boolean wearing(LivingEntity e) {
		return WORN.containsKey(e.getUUID());
	}

	private static ParticleOptions particle(String element) {
		return switch (element) {
			case "fire" -> ParticleTypes.FLAME;
			case "ice" -> ParticleTypes.SNOWFLAKE;
			case "water" -> ParticleTypes.SPLASH;
			case "nature" -> ParticleTypes.COMPOSTER;
			case "light" -> ParticleTypes.END_ROD;
			case "shadow", "void" -> ParticleTypes.SMOKE;
			case "blood" -> ParticleTypes.DAMAGE_INDICATOR;
			case "wind" -> ParticleTypes.CLOUD;
			case "storm" -> ParticleTypes.ELECTRIC_SPARK;
			case "arcane" -> ParticleTypes.WITCH;
			default -> ParticleTypes.CRIT;
		};
	}

	/** Its nature, kept on its wearer while it lasts. */
	private static List<MobEffectInstance> boons(Worn w) {
		List<MobEffectInstance> out = new ArrayList<>();
		out.add(boon(MobEffects.DAMAGE_RESISTANCE, w.element().equals("stone") ? 1 : 0));
		Holder<MobEffect> more = switch (w.element()) {
			case "fire" -> MobEffects.FIRE_RESISTANCE;
			case "nature", "light" -> MobEffects.REGENERATION;
			case "water" -> MobEffects.WATER_BREATHING;
			case "wind", "storm" -> MobEffects.MOVEMENT_SPEED;
			case "void" -> MobEffects.SLOW_FALLING;
			default -> null;
		};
		if (more != null) out.add(boon(more, 0));
		return out;
	}

	private static MobEffectInstance boon(Holder<MobEffect> effect, int amp) {
		return new MobEffectInstance(effect, 50, amp, true, false, true);
	}

	public static void tick(MinecraftServer server) {
		if (WORN.isEmpty()) return;
		long now = Tasks.now();
		for (Worn w : List.copyOf(WORN.values())) {
			LivingEntity e = w.wearer();
			if (e.isRemoved() || !e.isAlive() || now >= w.until()) {
				WORN.remove(e.getUUID());
				if (!e.isRemoved()) show(e, "none", 0);
				continue;
			}
			if (now % 20 != 0) continue;
			for (MobEffectInstance m : boons(w)) e.addEffect(m);
			ServerLevel level = (ServerLevel) e.level();
			level.sendParticles(particle(w.element()), e.getX(), e.getY() + 1, e.getZ(), 6, 0.35, 0.6, 0.35, 0.01);
			// a fire mantle burns whatever hostile thing brushes against its wearer
			if (w.element().equals("fire")) {
				for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, e.getBoundingBox().inflate(0.6), x -> x != e && x instanceof Enemy)) near.igniteForSeconds(3);
			}
		}
	}

	/** What strikes a mantle's wearer feels its nature. */
	public static void afterHurt(LivingEntity victim, DamageSource source, float amount) {
		if (amount <= 0 || !(victim.level() instanceof ServerLevel level)) return;
		Worn w = WORN.get(victim.getUUID());
		Entity attacker = source.getEntity();
		if (w != null && attacker instanceof LivingEntity hitter && attacker != victim && source.getDirectEntity() == attacker) {
			switch (w.element()) {
				case "fire" -> hitter.igniteForSeconds(4);
				case "ice" -> {
					hitter.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
					hitter.setTicksFrozen(Math.min(hitter.getTicksRequiredToFreeze() + 60, hitter.getTicksFrozen() + 80));
				}
				case "nature" -> hitter.omni$hurtServer(level, level.damageSources().thorns(victim), 2.0f);
				case "shadow" -> hitter.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
				case "light" -> hitter.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
				case "water", "wind" -> {
					Vec3 away = hitter.position().subtract(victim.position()).multiply(1, 0, 1);
					if (away.lengthSqr() > 0.01) hitter.push(away.normalize().x * 0.9, 0.3, away.normalize().z * 0.9);
					hitter.hurtMarked = true;
				}
				case "void" -> {
					hitter.push((level.getRandom().nextDouble() - 0.5) * 1.6, 0.4, (level.getRandom().nextDouble() - 0.5) * 1.6);
					hitter.hurtMarked = true;
				}
				case "storm" -> {
					if (level.getRandom().nextInt(4) == 0) hitter.omni$hurtServer(level, level.damageSources().lightningBolt(), 3f);
					level.sendParticles(ParticleTypes.ELECTRIC_SPARK, hitter.getX(), hitter.getY() + 1, hitter.getZ(), 10, 0.3, 0.4, 0.3, 0.1);
				}
				default -> {
				}
			}
		}
		// a blood mantle drinks from what its wearer strikes
		if (attacker instanceof LivingEntity striker && source.getDirectEntity() == striker) {
			Worn s = WORN.get(striker.getUUID());
			if (s != null && s.element().equals("blood")) striker.heal(amount * 0.2f);
		}
	}

	/** A player who joins sees the mantles already worn. */
	public static void showTo(ServerPlayer viewer) {
		for (Worn w : WORN.values()) {
			if (w.wearer().level() != viewer.level()) continue;
			ServerPlayNetworking.send(viewer, new OmniNet.RitualArmor(w.wearer().getId(), "mantle:" + w.look(), 0xFFFFFF, (int) Math.max(1, w.until() - Tasks.now())));
		}
	}

	public static void clear() {
		WORN.clear();
	}
}
