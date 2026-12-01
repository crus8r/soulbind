package com.omnispell.spell;

import com.omnispell.item.WandItem;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The Dragon Egg core's own workings, besides its waypoints:
 * - every attack (a spell's strike, or the plain bolt) leaves a small cloud of dragon's breath where it lands, that
 *   burns the creatures in it for three seconds; it never touches a player;
 * - double-click: a bite of the dragon's jaws takes out the plain blocks where you look (ores and anything special
 *   stay; harder stone, fewer blocks), for a little Phase;
 * - sneak and double-click: a blink a short way where you look, for more Phase and a few seconds' wait.
 * Both clicks can be switched off in the spellbook.
 */
public final class DragonEgg {
	private DragonEgg() {
	}

	public static final double DIG_COST = 0.5;
	public static final int DIG_COOLDOWN = 12;
	public static final double BLINK_COST = 1.5;
	public static final int BLINK_COOLDOWN = 60;
	public static final double BLINK_REACH = 10;
	/** How much stone a bite takes: each block costs its hardness (at most 12), so stone goes a dozen at a time, deepslate half that, obsidian one. */
	public static final double BITE = 18;

	private static final Map<UUID, Long> DUG = new HashMap<>(), BLINKED = new HashMap<>();

	private static boolean egg(ServerPlayer p, ItemStack wand) {
		return WandItem.isWand(wand) && WandItem.effectiveCore(wand).has("egg");
	}

	/** Double-click: the dragon's bite. Returns true if anything was taken. */
	public static boolean dig(ServerPlayer p, ItemStack wand) {
		if (!egg(p, wand)) return false;
		long now = Tasks.now();
		if (DUG.getOrDefault(p.getUUID(), 0L) > now) return false;
		boolean free = p.getAbilities().instabuild;
		if (!free && Mana.available(p, ManaPool.PHASE) < DIG_COST) {
			p.sendOverlayMessage(Component.literal("Not enough Phase mana."));
			return false;
		}
		DUG.put(p.getUUID(), now + DIG_COOLDOWN);
		int taken = Terraform.bite(p, 6, BITE);
		if (taken < 0) return false; // it told the player why
		if (taken == 0) {
			p.sendOverlayMessage(Component.literal("Nothing there the dragon can bite through."));
			return false;
		}
		if (!free) Mana.spend(p, ManaPool.PHASE, DIG_COST);
		return true;
	}

	/** Sneak and double-click: a blink where you look. */
	public static boolean blink(ServerPlayer p, ItemStack wand) {
		if (!egg(p, wand)) return false;
		long now = Tasks.now();
		long ready = BLINKED.getOrDefault(p.getUUID(), 0L);
		if (ready > now) {
			p.sendOverlayMessage(Component.literal("The egg gathers itself (" + Math.max(1, (ready - now + 19) / 20) + "s)."));
			return false;
		}
		boolean free = p.getAbilities().instabuild;
		if (!free && Mana.available(p, ManaPool.PHASE) < BLINK_COST) {
			p.sendOverlayMessage(Component.literal("Not enough Phase mana."));
			return false;
		}
		String why = Terraform.blink(p, p.level(), BLINK_REACH);
		if (why != null) {
			p.sendOverlayMessage(Component.literal(why));
			return false;
		}
		if (!free) Mana.spend(p, ManaPool.PHASE, BLINK_COST);
		BLINKED.put(p.getUUID(), now + BLINK_COOLDOWN);
		p.level().playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 1.4f);
		return true;
	}

	// ------------------------------------------------------------------ dragon's breath

	private static final class Cloud {
		final ServerLevel level;
		final Vec3 at;
		final ServerPlayer owner;
		final long until;

		Cloud(ServerLevel level, Vec3 at, ServerPlayer owner, long until) {
			this.level = level;
			this.at = at;
			this.owner = owner;
			this.until = until;
		}
	}

	private static final List<Cloud> CLOUDS = new ArrayList<>();
	public static final double RADIUS = 2.0;
	public static final int SECONDS = 3;
	public static final float BURN = 1.5f; // every half second

	/** An attack landed: a small cloud of dragon's breath settles where it struck (no more than six of one player's at once). */
	public static void breath(ServerPlayer owner, Vec3 at) {
		long mine = CLOUDS.stream().filter(c -> c.owner == owner).count();
		if (mine >= 6) return;
		CLOUDS.add(new Cloud(owner.level(), at, owner, Tasks.now() + SECONDS * 20L));
		owner.level().playSound(null, net.minecraft.core.BlockPos.containing(at), SoundEvents.ENDER_DRAGON_SHOOT, SoundSource.PLAYERS, 0.35f, 1.5f);
	}

	/** Whom the breath burns: creatures that are not players, nor your friends, familiars or conjured things. */
	public static boolean burns(ServerPlayer owner, LivingEntity e) {
		return !(e instanceof Player) && Deliveries.foe(owner, e);
	}

	public static void tick(MinecraftServer server) {
		long now = Tasks.now();
		for (Iterator<Cloud> it = CLOUDS.iterator(); it.hasNext(); ) {
			Cloud c = it.next();
			if (now >= c.until || !c.owner.isAlive() || c.owner.level() != c.level) {
				it.remove();
				continue;
			}
			if (now % 2 == 0) c.level.sendParticles(net.minecraft.core.particles.PowerParticleOption.create(ParticleTypes.DRAGON_BREATH, 1f), c.at.x, c.at.y + 0.3, c.at.z, 6, RADIUS * 0.45, 0.2, RADIUS * 0.45, 0.01);
			if (now % 10 != 0) continue;
			for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(c.at, c.at).inflate(RADIUS, 1.5, RADIUS),
					e -> e.isAlive() && e.position().distanceToSqr(c.at) <= RADIUS * RADIUS + 1 && burns(c.owner, e))) {
				e.hurtServer(c.level, c.level.damageSources().indirectMagic(c.owner, c.owner), BURN);
			}
		}
	}

	public static void clear() {
		CLOUDS.clear();
		DUG.clear();
		BLINKED.clear();
	}
}
