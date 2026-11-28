package com.omnispell.world;

import com.omnispell.item.OmniItems;
import com.omnispell.item.WordScrollItem;
import com.omnispell.net.OmniNet;
import com.omnispell.spell.Fx;
import com.omnispell.spell.Hex;
import com.omnispell.spell.Tasks;
import com.omnispell.spell.TempBlocks;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * Magic creatures: now and then a vanilla mob is born touched by magic. It looks it (its own colour, sometimes its
 * own size) and it casts: a troll witch cages you or lays a cursed bog under you, an ice drowned throws frost, a
 * blood zombie villager drinks your health. A hex stops their spells like any other special attack. Every one of
 * them may drop a common scroll; the rare blood zombie villager always drops a rare one, and sometimes a robe.
 */
public final class MagicMobs {
	private MagicMobs() {
	}

	/** A magic kind: the mob it grows from, how often, its colour, element and size, and how often it casts. */
	public enum Kind {
		TROLL_WITCH("troll_witch", "Troll Witch", EntityTypes.WITCH, 0.08f, 0x5FA040, "nature", 0.8, 120),
		ICE_DROWNED("ice_drowned", "Ice Drowned", EntityTypes.DROWNED, 0.10f, 0xA8E4FF, "ice", 1.0, 100),
		BLOOD_VILLAGER("blood_villager", "Blood Zombie Villager", EntityTypes.ZOMBIE_VILLAGER, 0.02f, 0xB01020, "blood", 1.0, 120),
		MAGIC_BUNNY("magic_bunny", "Magic Bunny", EntityTypes.RABBIT, 0.06f, 0xE0B0FF, "", 1.0, 0),
		GRAVE_ZOMBIE("grave_zombie", "Grave Zombie", EntityTypes.ZOMBIE, 0.05f, 0x6A7A5A, "", 1.1, 140),
		HEX_ARCHER("hex_archer", "Hex Archer", EntityTypes.SKELETON, 0.06f, 0x9A70E0, "", 1.0, 0),
		WEAVER_SPIDER("weaver_spider", "Weaver Spider", EntityTypes.SPIDER, 0.08f, 0xF0F0F0, "", 1.0, 120),
		FLASH_CREEPER("flash_creeper", "Flash Creeper", EntityTypes.CREEPER, 0.05f, 0xC8D8FF, "storm", 1.0, 160),
		SAND_HUSK("sand_husk", "Sand Husk", EntityTypes.HUSK, 0.08f, 0xE0C080, "", 1.0, 120),
		VOID_ENDERMAN("void_enderman", "Void Enderman", EntityTypes.ENDERMAN, 0.05f, 0x6040A0, "void", 1.0, 160),
		STORM_PILLAGER("storm_pillager", "Storm Pillager", EntityTypes.PILLAGER, 0.06f, 0xC8D8FF, "storm", 1.0, 160);

		public final String id, name, element;
		public final EntityType<?> type;
		public final float chance;
		public final int color, cooldown;
		public final double scale;

		Kind(String id, String name, EntityType<?> type, float chance, int color, String element, double scale, int cooldown) {
			this.id = id;
			this.name = name;
			this.type = type;
			this.chance = chance;
			this.color = color;
			this.element = element;
			this.scale = scale;
			this.cooldown = cooldown;
		}
	}

	private static final String CHECKED = "omnispell_magic_checked";
	private static final String PREFIX = "omnispell_magic:";
	private static final Map<Mob, Kind> LIVE = new WeakHashMap<>();
	private static final Map<Mob, Long> READY = new WeakHashMap<>();

	public static void register() {
		net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents.START_TRACKING.register((entity, viewer) -> {
			if (entity instanceof Mob mob && LIVE.containsKey(mob)) mark(viewer, mob, LIVE.get(mob));
		});
	}

	/** The magic kind of a mob, or null. */
	public static Kind kindOf(Entity entity) {
		if (!(entity instanceof Mob mob)) return null;
		Kind live = LIVE.get(mob);
		if (live != null) return live;
		for (String tag : entity.entityTags()) {
			if (!tag.startsWith(PREFIX)) continue;
			for (Kind k : Kind.values()) if (k.id.equals(tag.substring(PREFIX.length()))) return k;
		}
		return null;
	}

	/** When a mob comes into the world: once in its life it may turn out to be magic. */
	public static void onEntityLoad(Entity entity, ServerLevel level) {
		if (!(entity instanceof Mob mob)) return;
		Kind already = kindOf(mob);
		if (already != null) {
			LIVE.put(mob, already);
			return;
		}
		if (mob.entityTags().contains(CHECKED)) return;
		// A tick later, so a conjured creature, a boss's body or a familiar is known for what it is first.
		Tasks.later(1, () -> {
			if (!mob.isAlive() || mob.entityTags().contains(CHECKED)) return;
			mob.addTag(CHECKED);
			if (mob.hasCustomName() || mob.entityTags().contains(com.omnispell.spell.Summons.TAG) || com.omnispell.boss.Bosses.defOf(mob) != null
					|| com.omnispell.spell.Conjuring.isConjured(mob) || com.omnispell.familiar.Familiars.isFamiliar(mob)) return;
			for (Kind k : Kind.values()) {
				if (k.type != mob.getType()) continue;
				if (mob.getRandom().nextFloat() < k.chance) become(mob, k);
				return;
			}
		});
	}

	/** Makes a mob a magic one of this kind (also for tests and commands). */
	public static void become(Mob mob, Kind kind) {
		mob.addTag(CHECKED);
		mob.addTag(PREFIX + kind.id);
		LIVE.put(mob, kind);
		if (kind.scale != 1.0) {
			var scale = mob.getAttribute(Attributes.SCALE);
			if (scale != null) scale.setBaseValue(kind.scale);
		}
		// The blood zombie villager was an arcanist once: it wears what is left of the robes.
		if (kind == Kind.BLOOD_VILLAGER && mob instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager zv) {
			zv.setVillagerData(zv.getVillagerData().withProfession(mob.level().registryAccess(), com.omnispell.world.Arcanist.PROFESSION));
		}
		if (mob.level() instanceof ServerLevel level) for (ServerPlayer viewer : level.players()) if (viewer.distanceToSqr(mob) < 96 * 96) mark(viewer, mob, kind);
	}

	/** An arcanist bitten by a zombie rises as a blood zombie villager. */
	public static void onConversion(Mob previous, Mob converted) {
		if (previous instanceof net.minecraft.world.entity.npc.villager.Villager villager && villager.getVillagerData().profession().is(com.omnispell.world.Arcanist.PROFESSION)
				&& converted instanceof net.minecraft.world.entity.monster.zombie.ZombieVillager) {
			become(converted, Kind.BLOOD_VILLAGER);
		}
	}

	/** A blood zombie villager steps through the dark to somewhere near a spot. True if it went. */
	private static boolean bloodStep(ServerLevel level, Mob mob, Vec3 near, double spread) {
		for (int i = 0; i < 8; i++) {
			double x = near.x + (mob.getRandom().nextDouble() - 0.5) * spread, z = near.z + (mob.getRandom().nextDouble() - 0.5) * spread;
			double fx = mob.getX(), fy = mob.getY(), fz = mob.getZ();
			if (mob.randomTeleport(x, near.y + 1, z, true, net.minecraft.tags.BlockTags.ENDERMAN_DOES_NOT_TELEPORT_TO)) {
				level.sendParticles(new net.minecraft.core.particles.DustParticleOptions(Kind.BLOOD_VILLAGER.color, 1.4f), fx, fy + 1, fz, 20, 0.3, 0.6, 0.3, 0);
				level.sendParticles(ParticleTypes.PORTAL, mob.getX(), mob.getY() + 1, mob.getZ(), 20, 0.3, 0.6, 0.3, 0.3);
				level.playSound(null, mob.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8f, 0.7f);
				return true;
			}
		}
		return false;
	}

	private static void mark(ServerPlayer viewer, Mob mob, Kind kind) {
		net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(viewer, new OmniNet.ConjureTint(mob.getId(), kind.color, kind.element));
	}

	// ------------------------------------------------------------------ casting

	public static void tick(MinecraftServer server) {
		if (LIVE.isEmpty()) return;
		long now = Tasks.now();
		if (now % 5 != 0) return;
		for (var e : new java.util.ArrayList<>(LIVE.entrySet())) {
			Mob mob = e.getKey();
			Kind kind = e.getValue();
			if (mob == null || !mob.isAlive() || !(mob.level() instanceof ServerLevel level)) {
				LIVE.remove(mob);
				continue;
			}
			// They look the part: a few motes of their colour now and then.
			if (now % 40 == 0) level.sendParticles(new DustParticleOptions(kind.color, 1.0f), mob.getX(), mob.getY() + mob.getBbHeight() * 0.8, mob.getZ(), 3, 0.3, 0.3, 0.3, 0);
			if (kind == Kind.MAGIC_BUNNY) {
				if (now % 100 == 0) mob.addEffect(new MobEffectInstance(MobEffects.JUMP_BOOST, 120, 4, false, false));
				if (now % 20 == 0) level.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + 0.3, mob.getZ(), 1, 0.2, 0.1, 0.2, 0.01);
				continue;
			}
			if (kind.cooldown <= 0 || READY.getOrDefault(mob, 0L) > now || Hex.hexed(mob)) continue;
			if (!(mob.getTarget() instanceof ServerPlayer p) || !p.isAlive() || p.isCreative() || p.isSpectator() || !mob.hasLineOfSight(p)) continue;
			double d = mob.distanceTo(p);
			if (cast(level, mob, kind, p, d)) READY.put(mob, now + kind.cooldown + mob.getRandom().nextInt(40));
		}
	}

	private static DamageSource magic(ServerLevel level, Mob mob) {
		return level.damageSources().indirectMagic(mob, mob);
	}

	/** One spell, if the target is in reach for it. True if it cast. */
	private static boolean cast(ServerLevel level, Mob mob, Kind kind, ServerPlayer p, double d) {
		Vec3 from = mob.position().add(0, mob.getBbHeight() * 0.7, 0);
		Vec3 to = p.getBoundingBox().getCenter();
		switch (kind) {
			case TROLL_WITCH -> {
				if (d > 16) return false;
				if (mob.getRandom().nextBoolean()) cage(level, p, Blocks.MOSSY_COBBLESTONE, 60);
				else bog(level, mob, p);
				level.playSound(null, mob.blockPosition(), SoundEvents.WITCH_CELEBRATE, SoundSource.HOSTILE, 1.0f, 0.7f);
			}
			case ICE_DROWNED -> {
				if (d > 20) return false;
				Fx.line(level, from, to, kind.color, ParticleTypes.SNOWFLAKE, 3);
				p.hurtServer(level, magic(level, mob), 3f);
				p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1), mob);
				p.setTicksFrozen(Math.max(p.getTicksFrozen(), 160));
				level.playSound(null, p.blockPosition(), SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.8f, 1.4f);
			}
			case BLOOD_VILLAGER -> {
				// Too far to drink from: it steps through the dark to your side instead.
				if (d > 12) return d <= 28 && bloodStep(level, mob, p.position(), 5);
				Fx.line(level, to, from, kind.color, null, 3);
				float before = p.getHealth();
				p.hurtServer(level, magic(level, mob), 3f);
				mob.heal(Math.max(1f, before - p.getHealth()) + 1f);
				level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, mob.getX(), mob.getY() + mob.getBbHeight(), mob.getZ(), 4, 0.3, 0.2, 0.3, 0.1);
				level.playSound(null, mob.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 1.0f, 1.2f);
			}
			case GRAVE_ZOMBIE -> {
				if (d > 6) return false;
				p.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 9), mob);
				level.sendParticles(ParticleTypes.SOUL, p.getX(), p.getY() + 0.1, p.getZ(), 12, 0.4, 0.1, 0.4, 0.02);
				level.playSound(null, p.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.HOSTILE, 1.0f, 0.6f);
			}
			case WEAVER_SPIDER -> {
				if (d > 12) return false;
				Fx.line(level, from, to, kind.color, ParticleTypes.WHITE_ASH, 3);
				TempBlocks.place(level, p.blockPosition(), Blocks.COBWEB, 60);
			}
			case FLASH_CREEPER -> {
				if (d < 5 || d > 16) return false;
				Vec3 behind = p.position().subtract(p.getLookAngle().multiply(1, 0, 1).normalize().scale(2));
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mob.getX(), mob.getY() + 1, mob.getZ(), 20, 0.3, 0.6, 0.3, 0.1);
				if (!mob.randomTeleport(behind.x, p.getY(), behind.z, true, net.minecraft.tags.BlockTags.ENDERMAN_DOES_NOT_TELEPORT_TO)) return false;
				level.sendParticles(ParticleTypes.ELECTRIC_SPARK, mob.getX(), mob.getY() + 1, mob.getZ(), 20, 0.3, 0.6, 0.3, 0.1);
				level.playSound(null, mob.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.HOSTILE, 0.8f, 1.6f);
			}
			case SAND_HUSK -> {
				if (d > 8) return false;
				Fx.line(level, from, to, kind.color, ParticleTypes.WHITE_ASH, 4);
				p.hurtServer(level, magic(level, mob), 2f);
				p.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 50, 0), mob);
				level.playSound(null, p.blockPosition(), SoundEvents.SAND_BREAK, SoundSource.HOSTILE, 1.0f, 0.8f);
			}
			case VOID_ENDERMAN -> {
				if (d < 3 || d > 16) return false;
				Vec3 pull = mob.position().subtract(p.position()).normalize().scale(Math.min(1.6, 0.4 + d * 0.1));
				p.setDeltaMovement(pull.x, 0.35, pull.z);
				p.syncVelocity = true;
				Fx.line(level, from, to, kind.color, ParticleTypes.REVERSE_PORTAL, 3);
				level.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_SCREAM, SoundSource.HOSTILE, 0.6f, 0.6f);
			}
			case STORM_PILLAGER -> {
				if (d > 20) return false;
				Vec3 strike = p.position();
				Fx.ring(level, strike, 1.5, kind.color, ParticleTypes.ELECTRIC_SPARK);
				Tasks.later(20, () -> {
					com.omnispell.spell.Beams.bolt(level, strike.add(0, 14, 0), strike, kind.color);
					level.playSound(null, BlockPos.containing(strike), SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.HOSTILE, 1.0f, 1.2f);
					if (p.isAlive() && p.position().distanceToSqr(strike) < 4) p.hurtServer(level, level.damageSources().lightningBolt(), 4f);
				});
			}
			default -> {
				return false;
			}
		}
		return true;
	}

	/** A small cage of cursed stone around the player: the walls and a lid, gone in a few seconds. */
	private static void cage(ServerLevel level, ServerPlayer p, Block block, int ticks) {
		BlockPos c = p.blockPosition();
		for (BlockPos pos : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(1, 1, 1))) {
			if (pos.getX() != c.getX() || pos.getZ() != c.getZ()) TempBlocks.place(level, pos.immutable(), block, ticks);
		}
		TempBlocks.place(level, c.above(2), block, ticks);
		level.sendParticles(ParticleTypes.WITCH, p.getX(), p.getY() + 1, p.getZ(), 20, 0.6, 0.6, 0.6, 0.05);
	}

	/** A short cursed bog: soul sand laid from the witch to the player, under their feet, gone in a few seconds. */
	private static void bog(ServerLevel level, Mob mob, ServerPlayer p) {
		Vec3 from = mob.position(), to = p.position();
		int steps = (int) Math.min(10, Math.ceil(from.distanceTo(to)));
		for (int i = 0; i <= steps; i++) {
			BlockPos ground = BlockPos.containing(from.lerp(to, i / (double) Math.max(1, steps))).below();
			if (level.getBlockState(ground).isSolidRender() && !level.getBlockState(ground).hasBlockEntity() && level.getBlockState(ground.above()).isAir()) {
				var was = level.getBlockState(ground);
				level.setBlockAndUpdate(ground, Blocks.SOUL_SAND.defaultBlockState());
				BlockPos at = ground.immutable();
				Tasks.later(120, () -> {
					if (level.getBlockState(at).is(Blocks.SOUL_SAND)) level.setBlockAndUpdate(at, was);
				});
			}
			level.sendParticles(ParticleTypes.SOUL, ground.getX() + 0.5, ground.getY() + 1.1, ground.getZ() + 0.5, 2, 0.3, 0.05, 0.3, 0.01);
		}
		p.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0), mob);
	}

	// ------------------------------------------------------------------ hits and deaths

	/** An ice drowned's blow freezes; a magic bunny that is hurt blinks away. */
	public static void afterDamage(LivingEntity entity, DamageSource source, float dealt) {
		if (dealt <= 0) return;
		if (kindOf(source.getEntity()) == Kind.ICE_DROWNED) entity.setTicksFrozen(Math.max(entity.getTicksFrozen(), 160));
		// A blood zombie villager that is hurt sometimes slips away and comes at you from another side.
		if (entity instanceof Mob mob && kindOf(mob) == Kind.BLOOD_VILLAGER && mob.isAlive() && mob.level() instanceof ServerLevel level && mob.getRandom().nextFloat() < 0.35f) {
			Entity attacker = source.getEntity();
			bloodStep(level, mob, attacker != null ? attacker.position() : mob.position(), 10);
		}
		if (entity instanceof Mob mob && kindOf(mob) == Kind.MAGIC_BUNNY && mob.isAlive() && mob.level() instanceof ServerLevel level) {
			for (int i = 0; i < 8; i++) {
				double x = mob.getX() + (mob.getRandom().nextDouble() - 0.5) * 12, z = mob.getZ() + (mob.getRandom().nextDouble() - 0.5) * 12;
				if (mob.randomTeleport(x, mob.getY() + 2, z, true, net.minecraft.tags.BlockTags.ENDERMAN_DOES_NOT_TELEPORT_TO)) {
					level.sendParticles(ParticleTypes.END_ROD, mob.getX(), mob.getY() + 0.5, mob.getZ(), 10, 0.2, 0.2, 0.2, 0.05);
					break;
				}
			}
		}
	}

	/** A hex archer's arrows carry an element of its own (the same one all its life). */
	public static String archerElement(Mob mob) {
		String[] elements = {"fire", "ice", "shadow", "nature"};
		return elements[Math.floorMod(mob.getUUID().hashCode(), elements.length)];
	}

	/** When a hex archer looses an arrow, it is tipped with its element. Called as the arrow comes into the world. */
	public static void onArrow(Entity entity) {
		if (!(entity instanceof net.minecraft.world.entity.projectile.arrow.Arrow arrow) || !(arrow.getOwner() instanceof Mob mob) || kindOf(mob) != Kind.HEX_ARCHER) return;
		com.omnispell.spell.AttackForms.tip(arrow, archerElement(mob), 2);
	}

	/** Drops: a common scroll now and then from any of them; the blood zombie villager's rare scroll, and sometimes a robe. */
	public static void onDeath(LivingEntity entity, DamageSource source) {
		if (!(entity instanceof Mob mob) || !(entity.level() instanceof ServerLevel level)) return;
		Kind kind = kindOf(mob);
		if (kind == null || !(source.getEntity() instanceof Player)) return;
		if (mob.getRandom().nextFloat() < 0.10f) mob.spawnAtLocation(level, WordScrollItem.ofRarity(1));
		if (kind == Kind.BLOOD_VILLAGER) {
			mob.spawnAtLocation(level, WordScrollItem.ofRarity(3));
			if (mob.getRandom().nextFloat() < 0.15f) mob.spawnAtLocation(level, new ItemStack(OmniItems.WIZARD_ROBE));
		}
		LIVE.remove(mob);
	}

	public static void clear() {
		LIVE.clear();
		READY.clear();
	}
}
