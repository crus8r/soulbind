package com.omnispell.item;

import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import com.omnispell.player.PlayerStore;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** The powers of wand cores that do more than add numbers. */
public final class CoreAbilities {
	private static final ResourceLocation HEAVY_ID = com.omnispell.Omnispell.id("heavy_core");

	private CoreAbilities() {
	}

	/** The core of the wand in hand as it works (with a beacon's sockets), or null. */
	public static WandParts.Core heldCore(Player player) {
		ItemStack wand = WandItem.heldWand(player);
		return wand.isEmpty() ? null : WandItem.effectiveCore(wand);
	}

	/** Every power of the wand in hand (none with no wand). */
	public static java.util.Set<String> held(Player player) {
		WandParts.Core core = heldCore(player);
		return core == null ? java.util.Set.of() : core.abilities;
	}

	public static boolean holding(Player player, String ability) {
		return held(player).contains(ability);
	}

	/** True if a wand with this ability is in either hand or on the hotbar. */
	public static boolean carrying(Player player, String ability) {
		if (has(player.getOffhandItem(), ability)) return true;
		for (int i = 0; i < 9; i++) if (has(player.getInventory().getItem(i), ability)) return true;
		return false;
	}

	private static boolean has(ItemStack stack, String ability) {
		return WandItem.isWand(stack) && WandItem.effectiveCore(stack).has(ability);
	}

	private static void keep(ServerPlayer player, Holder<MobEffect> effect, int amplifier) {
		MobEffectInstance now = player.getEffect(effect);
		if (now != null && (now.getAmplifier() > amplifier || now.getDuration() > 60)) return;
		player.addEffect(new MobEffectInstance(effect, 50, amplifier, true, false, true));
	}

	/** Every tick: the falling check has to be quick. */
	public static void tick(ServerPlayer player) {
		if (player.fallDistance > 2.5 && !player.onGround() && holding(player, "phantom")) keep(player, MobEffects.SLOW_FALLING, 0);
		// The Warden's heart: in the air, hold its ward up or sneak, and you drift down.
		if (!player.onGround() && player.getDeltaMovement().y < -0.1 && (WandItem.warding(player) || player.isShiftKeyDown()) && holding(player, "warden")) keep(player, MobEffects.SLOW_FALLING, 0);
	}

	/** Once a second: the steady powers of a held core. */
	public static void everySecond(ServerPlayer player) {
		java.util.Set<String> powers = held(player);
		AttributeInstance kb = player.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
		if (kb != null) {
			if (powers.contains("heavy")) kb.addOrUpdateTransientModifier(new AttributeModifier(HEAVY_ID, 0.8, AttributeModifier.Operation.ADD_VALUE));
			else kb.removeModifier(HEAVY_ID);
		}
		// The bottle o' enchanting: experience gathered since the last second refills every reserve, 2% of it a point.
		int xpNow = player.totalExperience;
		Integer xpBefore = XP_SEEN.put(player.getUUID(), xpNow);
		if (powers.contains("wisdom") && xpBefore != null && xpNow > xpBefore) {
			int gained = Math.min(50, xpNow - xpBefore);
			for (ManaPool pool : ManaPool.values()) refill(player, pool, Mana.max(player, pool) * 0.02 * gained);
			((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 1, player.getZ(), 3, 0.3, 0.4, 0.3, 0.02);
		}
		for (String ability : powers) switch (ability) {
			case "beacon" -> {
				keep(player, MobEffects.DIG_SPEED, 0);
				keep(player, MobEffects.MOVEMENT_SPEED, 0);
			}
			case "sea" -> {
				if (player.isInWater()) keep(player, MobEffects.CONDUIT_POWER, 0);
			}
			case "rabbit" -> keep(player, MobEffects.JUMP, 0);
			case "nautilus" -> {
				if (player.isUnderWater()) keep(player, MobEffects.WATER_BREATHING, 0);
			}
			case "lodestone" -> {
				// Loose things within eight blocks come to you (not what you just threw, nor someone's Reliquary).
				var near = player.getBoundingBox().inflate(8);
				for (var item : player.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, near,
						e -> e.isAlive() && !e.hasPickUpDelay() && !com.omnispell.player.Reliquary.holds(e.getItem()))) {
					item.setPos(player.getX(), player.getY() + 0.2, player.getZ());
				}
				for (var orb : player.level().getEntitiesOfClass(net.minecraft.world.entity.ExperienceOrb.class, near, e -> e.isAlive())) {
					orb.setPos(player.getX(), player.getY() + 0.2, player.getZ());
				}
			}
			case "wither_rose" -> player.removeEffect(MobEffects.WITHER);
			default -> {
			}
		}
	}

	/** A spell hit a creature: the core leaves its mark. */
	public static void onStrike(ServerPlayer player, LivingEntity target, float dealt, boolean crit, boolean first) {
		if (!target.isAlive()) return;
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		for (String ability : held(player)) switch (ability) {
			case "wither" -> target.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 1), player);
			case "wither_rose" -> target.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 0), player);
			case "glow" -> target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 120, 0), player);
			case "warden" -> {
				if (first) wardenHit(player, target);
			}
			case "egg" -> {
				if (first) com.omnispell.spell.DragonEgg.breath(player, target.position()); // a small cloud of dragon's breath where it struck
			}
			case "fermented" -> target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0), player);
			case "puffer" -> target.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 0), player);
			case "slime" -> target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1), player);
			case "creaking" -> {
				if (first) target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 6), player); // rooted, a moment
			}
			case "shulker" -> {
				if (first) target.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 25, 0), player);
			}
			case "heavy" -> {
				if (!first) continue;
				Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1);
				if (away.lengthSqr() < 0.0001) away = player.getLookAngle().multiply(1, 0, 1);
				away = away.normalize().scale(1.6);
				target.push(away.x, 0.45, away.z);
				target.hurtMarked = true;
			}
			case "creeper" -> {
				if (!crit || !first) continue;
				Vec3 at = target.position();
				level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 1, at.z, 1, 0, 0, 0, 0);
				level.omni$playSound(null, target.blockPosition(), net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 0.8f, 1.2f);
				for (LivingEntity other : com.omnispell.spell.Targeting.around(player, at, 3.5, false)) {
					if (other == target) continue;
					other.omni$hurtServer(level, level.damageSources().explosion(player, player), Math.max(1f, dealt * 0.4f));
				}
			}
			default -> {
			}
		}
	}

	/** The Warden's heart behind a hit: the blow throws its target back hard, and three times in ten leaves it blind. */
	public static void wardenHit(ServerPlayer player, LivingEntity target) {
		if (!target.isAlive()) return;
		Vec3 away = target.position().subtract(player.position()).multiply(1, 0, 1);
		if (away.lengthSqr() < 0.0001) away = player.getLookAngle().multiply(1, 0, 1);
		double hold = 1.0 - Math.min(1.0, target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)); // a heavy thing budges less
		away = away.normalize().scale(1.3 * hold);
		target.push(away.x, 0.4 * hold, away.z);
		target.hurtMarked = true;
		if (player.getRandom().nextFloat() < 0.3f) target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), player);
	}

	/** Something the player held a wand against died. */
	public static void onKill(ServerPlayer player, LivingEntity victim) {
		java.util.Set<String> powers = held(player);
		if (powers.contains("wisdom") && !(victim instanceof Player)) {
			// half as much experience again, on top of what it drops itself
			int xp = victim.getExperienceReward(((net.minecraft.server.level.ServerLevel) player.level()), player);
			if (xp > 0) net.minecraft.world.entity.ExperienceOrb.award(((net.minecraft.server.level.ServerLevel) player.level()), victim.position(), Math.max(1, xp / 2));
		}
		if (powers.contains("zombie")) {
			player.getFoodData().eat(3, 0.4f);
			player.heal(2f);
		}
		if (powers.contains("sculk")) {
			refill(player, ManaPool.SPIRIT, 5);
			refill(player, ManaPool.FORCE, 5);
			((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(ParticleTypes.SCULK_SOUL, player.getX(), player.getY() + 1, player.getZ(), 4, 0.3, 0.4, 0.3, 0.02);
		}
	}

	private static final java.util.Map<java.util.UUID, Integer> XP_SEEN = new java.util.HashMap<>();
	private static final java.util.Map<java.util.UUID, Long> PEARL_READY = new java.util.HashMap<>();
	private static final java.util.Map<java.util.UUID, Long> ROAR_READY = new java.util.HashMap<>();

	/** Harm has landed on a player: the ravager's roar answers it, and the ender pearl takes them out of it. */
	public static void afterHurt(ServerPlayer player, DamageSource source, float taken) {
		if (taken <= 0 || !player.isAlive()) return;
		java.util.Set<String> powers = held(player);
		if (powers.isEmpty()) return;
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		long now = level.getGameTime();
		if (powers.contains("ravager") && source.getEntity() instanceof LivingEntity attacker && attacker != player
				&& now >= ROAR_READY.getOrDefault(player.getUUID(), 0L)) {
			ROAR_READY.put(player.getUUID(), now + 160);
			roar(player);
		}
		if (powers.contains("pearl") && player.getHealth() <= player.getMaxHealth() / 3f && now >= PEARL_READY.getOrDefault(player.getUUID(), 0L)) {
			if (blink(player, source.getEntity())) PEARL_READY.put(player.getUUID(), now + 900);
		}
	}

	/** The ravager's roar: every hostile creature within four blocks is thrown off and stunned. */
	public static void roar(ServerPlayer player) {
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.RAVAGER_ROAR, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
		level.sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 1, player.getZ(), 30, 1.5, 0.5, 1.5, 0.05);
		for (LivingEntity foe : com.omnispell.spell.Targeting.around(player, player.position(), 4.0, false)) {
			if (com.omnispell.spell.Defenses.ally(player, foe)) continue;
			Vec3 away = foe.position().subtract(player.position()).multiply(1, 0, 1);
			if (away.lengthSqr() < 0.0001) away = player.getLookAngle().multiply(1, 0, 1);
			away = away.normalize().scale(1.2);
			foe.push(away.x, 0.35, away.z);
			foe.hurtMarked = true;
			foe.omni$hurtServer(level, level.damageSources().playerAttack(player), 2f);
			if (com.omnispell.boss.Bosses.defOf(foe) == null) {
				foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 9), player); // stunned: cannot move
				foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 30, 4), player);  // nor strike to any effect
			}
		}
	}

	/** The ender pearl's way out: up to eight blocks off, away from what struck you where it can. */
	public static boolean blink(ServerPlayer player, net.minecraft.world.entity.Entity from) {
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) player.level());
		Vec3 start = player.position();
		Vec3 away = from == null ? Vec3.ZERO : start.subtract(from.position()).multiply(1, 0, 1);
		for (int i = 0; i < 16; i++) {
			double angle = player.getRandom().nextDouble() * Math.PI * 2;
			Vec3 dir = new Vec3(Math.cos(angle), 0, Math.sin(angle));
			if (away.lengthSqr() > 0.0001 && i < 10) dir = dir.add(away.normalize().scale(1.5)).normalize(); // lean away from the attacker
			double reach = 5 + player.getRandom().nextDouble() * 3;
			double x = start.x + dir.x * reach, z = start.z + dir.z * reach;
			double y = Math.max(level.omni$getMinY(), Math.min(start.y + player.getRandom().nextInt(5) - 2, level.omni$getMaxY() - 1));
			if (player.randomTeleport(x, y, z, true)) {
				level.sendParticles(ParticleTypes.PORTAL, start.x, start.y + 1, start.z, 30, 0.3, 0.6, 0.3, 0.3);
				level.playSound(null, net.minecraft.core.BlockPos.containing(start), net.minecraft.sounds.SoundEvents.PLAYER_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
				level.playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);
				player.resetFallDistance();
				return true;
			}
		}
		return false;
	}

	private static void refill(ServerPlayer player, ManaPool pool, double amount) {
		double[] mana = PlayerStore.get(player).mana;
		mana[pool.ordinal()] = Math.min(Mana.max(player, pool), mana[pool.ordinal()] + amount);
	}

	private static boolean projectile(DamageSource source) {
		return source.is(DamageTypeTags.IS_PROJECTILE);
	}

	/** Incoming harm to a player, before the ward and charms see it. */
	public static float incoming(ServerPlayer player, DamageSource source, float amount) {
		if (amount <= 0 || source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return amount;
		java.util.Set<String> powers = held(player);
		if (projectile(source)) {
			if (powers.contains("ender") && player.getRandom().nextFloat() < 0.35f) {
				((net.minecraft.server.level.ServerLevel) player.level()).sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 1, player.getZ(), 20, 0.3, 0.6, 0.3, 0.3);
				player.level().playSound(null, player.blockPosition(), net.minecraft.sounds.SoundEvents.ENDERMAN_TELEPORT, net.minecraft.sounds.SoundSource.PLAYERS, 0.5f, 1.4f);
				return 0;
			}
			if (powers.contains("skeleton")) amount *= 0.75f;
		}
		if (source.is(DamageTypeTags.IS_FALL) && powers.contains("feather")) amount *= 0.67f;
		// The armadillo's scute: a blow from something's own body (not an arrow, not magic) lands softer.
		if (powers.contains("armadillo") && !projectile(source) && source.getDirectEntity() instanceof LivingEntity && source.getDirectEntity() == source.getEntity()
				&& !source.is(DamageTypes.MAGIC) && !source.is(DamageTypes.INDIRECT_MAGIC)) amount *= 0.9f;
		// The enchanted apple: fire, lava and arrows only wear you down, like poison, while Barrier lasts.
		boolean burning = source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypes.LAVA) || source.is(DamageTypes.HOT_FLOOR);
		if ((burning || projectile(source)) && carrying(player, "apple") && Mana.available(player, ManaPool.BARRIER) > 0) {
			float half = amount * 0.5f;
			double paid = player.getAbilities().instabuild ? half : Mana.spend(player, ManaPool.BARRIER, half * 3.0) / 3.0;
			amount -= (float) paid;
			if (Mana.available(player, ManaPool.BARRIER) > 0 || paid >= half) {
				float floor = player.getHealth() + player.getAbsorptionAmount() - 1.0f;
				amount = Math.max(0, Math.min(amount, floor));
			}
		}
		return amount;
	}
}
