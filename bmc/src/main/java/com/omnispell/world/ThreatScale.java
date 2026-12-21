package com.omnispell.world;

import com.omnispell.item.WandItem;
import com.omnispell.player.PlayerStore;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;

/**
 * The world's threats grow with the player. Horde nights, blood moons and mobs in armour come at a fifth of their
 * usual rate to someone new, and at their full rate to someone who has beaten the lairs' bosses, carries a great
 * core, wears strong armour and has played a good while. Power is a number from 0 to 1:
 *   35% bosses beaten (of 8), 25% the best core carried (3 to 7 words), 20% armour worn, 20% time played (of 30 hours).
 * The rate is 20% + 80% of power.
 */
public final class ThreatScale {
	private ThreatScale() {
	}

	public static final double FLOOR = 0.2;
	private static MinecraftServer server;

	public static void started(MinecraftServer s) {
		server = s;
	}

	public static void stopped() {
		server = null;
		HORDES.clear();
	}

	/** How powerful this player has become, 0 to 1. */
	public static double power(ServerPlayer p) {
		double bosses = Math.min(1.0, PlayerStore.get(p).bosses.size() / 8.0);
		int words = 3;
		var inv = p.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack s = inv.getItem(i);
			if (WandItem.isWand(s)) words = Math.max(words, WandItem.effectiveCore(s).words);
		}
		double core = Math.max(0, Math.min(1.0, (words - 3) / 4.0));
		double gear = 0;
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) gear += piece(p.getItemBySlot(slot));
		gear /= 4;
		double hours = p.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) / 72000.0;
		double time = Math.min(1.0, hours / 30.0);
		return Math.min(1.0, 0.35 * bosses + 0.25 * core + 0.2 * gear + 0.2 * time);
	}

	private static double piece(ItemStack s) {
		if (s.isEmpty()) return 0;
		String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
		if (path.startsWith("netherite_")) return 1.0;
		if (path.startsWith("diamond_")) return 0.7;
		if (path.startsWith("wizard_")) return 0.6;
		if (path.startsWith("iron_") || path.startsWith("copper_")) return 0.4;
		if (path.startsWith("chainmail_") || path.startsWith("turtle_")) return 0.3;
		if (path.startsWith("golden_")) return 0.2;
		return 0.1;
	}

	/** How often the world's threats come to this player: a fifth at first, all of them at full power. */
	public static double rate(ServerPlayer p) {
		return FLOOR + (1 - FLOOR) * power(p);
	}

	/** The highest rate among those playing: what a world-wide event (a blood moon) is weighed by. */
	public static double worldRate() {
		double best = FLOOR;
		if (server != null) for (ServerPlayer p : server.getPlayerList().getPlayers()) best = Math.max(best, rate(p));
		return best;
	}

	/** A roll that gives the same answer however often it is asked about the same night. */
	public static boolean roll(double rate, long night, long salt) {
		long x = night * 0x9E3779B97F4A7C15L ^ salt * 0xC2B2AE3D27D4EB4FL;
		x ^= x >>> 31;
		x *= 0xBF58476D1CE4E5B9L;
		x ^= x >>> 29;
		return (x >>> 11) * 0x1.0p-53 < rate;
	}

	private static final Map<UUID, Long> HORDES = new HashMap<>(); // the night each player was last told the dead passed them by

	/** Does tonight's horde (Undead Nights) come for this player? Once a night it is decided, and if not, they are told. */
	public static boolean hordeTonight(ServerPlayer p) {
		long night = (p.level().omni$getOverworldClockTime() + 12000L) / 24000L; // one roll from noon to noon, so a night is never split
		boolean comes = roll(rate(p), night, p.getUUID().getMostSignificantBits() ^ ((net.minecraft.server.level.ServerLevel) p.level()).getSeed());
		if (!comes && !Long.valueOf(night).equals(HORDES.get(p.getUUID()))) {
			HORDES.put(p.getUUID(), night);
			p.sendSystemMessage(Component.literal("No horde comes for you tonight.").withStyle(ChatFormatting.DARK_GRAY));
		}
		return comes;
	}

	/** Does tonight's blood moon (Enhanced Celestials) rise? Weighed by the strongest player online. */
	public static boolean lunarTonight(long day) {
		long seed = server == null ? 0 : server.overworld().getSeed();
		return roll(worldRate(), day, seed ^ 0x6C756E6172L);
	}

	private static final String CHECKED = "omnispell_threat_checked";

	/**
	 * A monster newly come into the world (not loaded with its chunk, nor placed by a structure) wears armour only as
	 * often as the nearest player's rate allows: Armored Foes and the lunar events dress them freely otherwise.
	 */
	public static void onEntityLoad(Entity entity) {
		if (!(entity instanceof Monster) || !(entity instanceof Mob mob) || mob.getTags().contains(CHECKED)) return;
		mob.addTag(CHECKED);
		if (mob.isPersistenceRequired() || mob.hasCustomName() || mob.level().isClientSide()) return;
		if (com.omnispell.boss.Bosses.defOf(mob) != null || com.omnispell.spell.Conjuring.isConjured(mob)) return;
		ServerPlayer near = (ServerPlayer) mob.level().getNearestPlayer(mob, 128);
		if (near == null) return;
		double keep = rate(near);
		for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
			if (!mob.getItemBySlot(slot).isEmpty() && mob.getRandom().nextDouble() >= keep) mob.setItemSlot(slot, ItemStack.EMPTY);
		}
	}
}
