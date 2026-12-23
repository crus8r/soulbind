package com.omnispell.costume;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/**
 * A strong character (Savior) throws back whatever they hurt, by hand, weapon, arrow or spell, further than anyone else
 * would, and leaves it glowing. Any sword in their hand is sharper than it is in anyone else's.
 */
public final class Strength {
	private Strength() {
	}

	private static final Map<LivingEntity, Long> THROWN = new WeakHashMap<>();

	/** What a sword blow deals with its enchantments, the character's extra levels of Sharpness among them. */
	public static float sharpened(ServerPlayer player, Entity target, DamageSource source, float base, float enchanted) {
		ItemStack sword = player.getWeaponItem();
		if (!sword.is(ItemTags.SWORDS)) return enchanted;
		Costumes.Character c = Costumes.characterOf(player);
		if (c == null || c.sharpness() <= 0) return enchanted;
		var sharpness = player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(Enchantments.SHARPNESS).orElse(null);
		if (sharpness == null) return enchanted;
		ItemStack sharper = sword.copy();
		EnchantmentHelper.updateEnchantments(sharper, all -> all.set(sharpness, all.getLevel(sharpness) + c.sharpness()));
		return enchanted + EnchantmentHelper.modifyDamage(player.serverLevel(), sharper, target, source, base)
				- EnchantmentHelper.modifyDamage(player.serverLevel(), sword, target, source, base);
	}

	public static void afterDamage(LivingEntity victim, DamageSource source, float taken) {
		if (taken <= 0 || !(source.getEntity() instanceof ServerPlayer player) || victim == player || !victim.isAlive()) return;
		Costumes.Character c = Costumes.characterOf(player);
		if (c == null || c.knockback() <= 0) return;
		// Once a blow, not once for every tick of a burn or a poison it left behind.
		long now = victim.level().getGameTime();
		Long last = THROWN.get(victim);
		if (last != null && now - last < 10) return;
		THROWN.put(victim, now);
		Vec3 from = player.position().subtract(victim.position()).multiply(1, 0, 1);
		if (from.lengthSqr() < 1.0e-4) from = player.getLookAngle().scale(-1).multiply(1, 0, 1);
		victim.knockback(c.knockback(), from.x, from.z);
		victim.hurtMarked = true;
		if (c.glow() > 0) victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, c.glow(), 0, false, false), player);
	}
}
