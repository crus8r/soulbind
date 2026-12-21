package com.omnispell.costume;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A strong character (Savior) throws back whatever they hurt, by hand, weapon, arrow or spell, further than anyone else
 * would, and any sword in their hand hits at least as hard as a plain netherite one.
 */
public final class Strength {
	private Strength() {
	}

	private static final Map<LivingEntity, Long> THROWN = new WeakHashMap<>();

	/**
	 * The base damage of a sword blow, raised so that with the sword's enchantments it reaches the character's floor.
	 * A sword that already hits harder is left as it is.
	 */
	public static float swordFloor(net.minecraft.world.entity.player.Player player, float base, float enchanted) {
		if (!player.getMainHandItem().is(net.minecraft.tags.ItemTags.SWORDS)) return base;
		Costumes.Character c = Costumes.characterOf(player);
		if (c == null || c.swordFloor() <= 0) return base;
		float floor = (float) c.swordFloor();
		return base + enchanted >= floor ? base : floor - enchanted;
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
	}
}
