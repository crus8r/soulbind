package com.omnispell.spell;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.omnispell.Omnispell;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import java.util.HashMap;
import java.util.Map;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.trading.MerchantOffer;

/** Charms on those that do not fight: a villager sells cheaper, then dearer once it sees through it; a wild animal is tamed. */
public final class Haggling {
	/** Until when the villager is charmed, and by how many percent its prices drop. */
	private record Deal(long until, int cut) {
		static final Codec<Deal> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.LONG.fieldOf("until").forGetter(Deal::until), Codec.INT.fieldOf("cut").forGetter(Deal::cut)).apply(i, Deal::new));
	}

	/** On a villager, by the caster's id. */
	private static final AttachmentType<Map<String, Deal>> DEALS = AttachmentRegistry.create(Omnispell.id("deals"), builder -> builder.persistent(Codec.unboundedMap(Codec.STRING, Deal.CODEC)));
	/** Ten minutes of higher prices after the charm. */
	private static final int SOUR_TICKS = 12000;
	private static final int SOUR_PERCENT = 30;

	private Haggling() {
	}

	public static void register() {
		// Touching the class registers the attachment.
	}

	private static int tier(Spell spell) {
		return Math.max(1, Math.min(5, spell.tier));
	}

	/** Can this creature be charmed in a way of its own? */
	public static boolean handles(ServerPlayer p, LivingEntity target) {
		if (Conjuring.isConjured(target)) return false;
		return target instanceof Villager || target instanceof TamableAnimal pet && !pet.isTame() || target instanceof AbstractHorse horse && !horse.isTamed() && !(horse instanceof net.minecraft.world.entity.monster.Enemy);
	}

	public static boolean cast(Cast c, LivingEntity target) {
		ServerPlayer p = c.player;
		if (target instanceof Villager villager) {
			if (villager.isBaby() || villager.getOffers().isEmpty()) return c.fail("This villager has nothing to sell.");
			long now = c.level.getGameTime();
			Deal deal = deal(villager, p);
			if (deal != null && now < deal.until) return c.fail("This villager is already charmed.");
			if (deal != null && now < deal.until + SOUR_TICKS) return c.fail("This villager is still annoyed with you.");
			if (Mana.available(p, ManaPool.SPIRIT) < 15) return c.fail("Your Spirit mana is spent.");
			Mana.spend(p, ManaPool.SPIRIT, 15);
			Map<String, Deal> deals = new HashMap<>(villager.getAttachedOrElse(DEALS, Map.of()));
			deals.values().removeIf(d -> now >= d.until + SOUR_TICKS);
			int cut = 15 + 5 * tier(c.spell);
			int seconds = (int) ((90 + 30 * tier(c.spell)) * (c.spell.hasCharge("Duratus") ? 1.6 : 1.0));
			deals.put(p.getStringUUID(), new Deal(now + seconds * 20L, cut));
			villager.setAttached(DEALS, deals);
			c.tell("Prices " + cut + "% lower for " + seconds + " seconds.");
		} else {
			if (Mana.available(p, ManaPool.SPIRIT) < 20) return c.fail("Your Spirit mana is spent.");
			Mana.spend(p, ManaPool.SPIRIT, 20);
			if (target instanceof TamableAnimal pet) {
				pet.tame(p);
				pet.setTarget(null);
				if (pet instanceof net.minecraft.world.entity.NeutralMob angry) angry.stopBeingAngry();
			} else if (target instanceof AbstractHorse horse) horse.tameWithName(p);
		}
		c.level.sendParticles(ParticleTypes.HEART, target.getX(), target.getY() + target.getBbHeight() + 0.2, target.getZ(), 7, 0.4, 0.3, 0.4, 0.02);
		c.level.playSound(null, target.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.2f);
		return true;
	}

	private static Deal deal(Villager villager, Player p) {
		return villager.getAttachedOrElse(DEALS, Map.of()).get(p.getStringUUID());
	}

	/** Called as a villager works out its prices for a customer. */
	public static void price(Villager villager, Player customer) {
		Deal deal = deal(villager, customer);
		if (deal == null) return;
		long now = villager.level().getGameTime();
		if (now >= deal.until + SOUR_TICKS) return;
		boolean charmed = now < deal.until;
		for (MerchantOffer offer : villager.getOffers()) {
			int cost = offer.getBaseCostA().getCount();
			offer.addToSpecialPriceDiff(charmed ? -(int) Math.round(cost * deal.cut / 100.0) : (int) Math.ceil(cost * SOUR_PERCENT / 100.0));
		}
	}
}
