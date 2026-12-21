package com.omnispell.spell;

import com.omnispell.data.WordBank;
import com.omnispell.player.Mana;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * What a ritual does in the world: its working (the first part) and the layers each later part adds. Most workings
 * reuse the game's own great effects, laid down again and again over an area for as long as the ritual lasts.
 */
public final class RitualWorks {
	private RitualWorks() {
	}

	/** One ritual being laid down: who, where, and what it has made so far. */
	public static final class Ctx {
		final ServerPlayer player;
		final ServerLevel level;
		final Spell spell;
		final Cast cast;
		final Vec3 at;
		final Direction facing;
		final RitualCast.Standing st;
		RitualBuild.Site site;
		boolean noRoom; // its building found the place already taken, and was not raised
		final List<Mob> creatures = new ArrayList<>();
		double fierce = 1.0;
		final com.omnispell.boss.Lairs.Guard lairs;

		Ctx(ServerPlayer player, ServerLevel level, Spell spell, Cast cast, Vec3 at, Direction facing, RitualCast.Standing st) {
			this.player = player;
			this.level = level;
			this.lairs = new com.omnispell.boss.Lairs.Guard(level);
			this.spell = spell;
			this.cast = cast;
			this.at = at;
			this.facing = facing;
			this.st = st;
		}

		boolean permanent() {
			return st == null;
		}

		double radius() {
			return st != null ? st.radius : Ritual.radius(spell);
		}
	}

	/** Where the working is laid down: about the caster, or where they look. */
	static Vec3 placeFor(ServerPlayer p, Spell spell) {
		String w = Ritual.working(spell);
		ServerLevel level = ((net.minecraft.server.level.ServerLevel) p.level());
		return switch (w) {
			case "aegis", "sanctuary", "bastion", "vigil", "keep", "rampart", "bridge", "tunnel", "stairway", "wall" -> p.position();
			case "army", "titan" -> ground(level, Targeting.point(p, 12));
			case "house", "tower" -> ground(level, Targeting.point(p, 14));
			case "drain" -> { // the lake's own surface, where the caster looks at it
				Vec3 eye = p.getEyePosition();
				net.minecraft.world.phys.BlockHitResult hit = level.clip(new net.minecraft.world.level.ClipContext(eye, eye.add(p.getLookAngle().scale(48)),
						net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, p));
				yield hit.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? ground(level, Targeting.point(p, 32)) : Vec3.atCenterOf(hit.getBlockPos());
			}
			default -> ground(level, Targeting.point(p, 32));
		};
	}

	static Vec3 ground(ServerLevel level, Vec3 at) {
		BlockPos pos = BlockPos.containing(at);
		for (int i = 0; i < 24 && level.getBlockState(pos.below()).canBeReplaced(); i++) pos = pos.below();
		for (int i = 0; i < 8 && !level.getBlockState(pos).canBeReplaced(); i++) pos = pos.above();
		return Vec3.atBottomCenterOf(pos);
	}

	// ------------------------------------------------------------------ the working

	static void working(Ctx c) {
		String w = Ritual.working(c.spell);
		RitualCast.Standing st = c.st;
		switch (w) {
			case "army" -> army(c, c.spell.ritual.body, Ritual.armySize(c.spell), 1.0, 1.0, false);
			case "titan" -> army(c, c.spell.ritual.body, 1, 3.0, 5.0, false);
			case "vigil" -> army(c, c.spell.ritual.body, 2 + Math.min(2, Ritual.parts(c.spell) - 2), 1.1, 1.5, true);
			case "aegis" -> aegis(c);
			case "sanctuary" -> sanctuary(c);
			case "bastion" -> bastion(c);
			default -> {
				if (Ritual.STRUCTURES.contains(w)) {
					c.site = RitualBuild.build(c, w);
				} else if (st != null) {
					storm(c, w);
				}
			}
		}
		if (st != null) ring(c, Fx.color(color(c.spell)));
	}

	/** After the last part (or when the channel breaks off): what needs everything else in place first. */
	static void complete(Ctx c) {
		if (c.site != null) RitualBuild.complete(c);
	}

	private static String color(Spell spell) {
		if (spell.ritual != null && spell.ritual.color != null) return spell.ritual.color;
		WordBank.Flavor f = WordBank.flavor(explore(Ritual.element(spell)));
		return f == null ? "violet" : f.color;
	}

	/** The exploration element (fire, ice, water, stone, wind, light, shadow, void, blood) closest to a ritual element. */
	static String explore(String element) {
		return switch (element == null ? "" : element) {
			case "fire", "ice", "water", "stone", "wind", "light", "shadow", "void", "blood" -> element;
			case "storm", "nature" -> "wind";
			default -> "void";
		};
	}

	/** The spell the great effects are cast with: the first part's words, at a ritual's might. */
	private static Spell carrier(Ctx c) {
		Spell s = new Spell();
		s.type = "exploration";
		s.words = new ArrayList<>(c.spell.parts.get(0).words);
		s.id = c.spell.id + "#carrier";
		s.name = c.spell.name;
		s.tier = 5;
		s.element = explore(Ritual.element(c.spell));
		s.code.element = Ritual.element(c.spell);
		s.visual = c.spell.parts.get(0).spell != null ? c.spell.parts.get(0).spell.visual : s.visual;
		return s;
	}

	/** Runs an effect paid for already: the ritual took its mana up front. */
	static <T> T free(Supplier<T> work) {
		double was = Mana.DISCOUNT.get();
		Mana.DISCOUNT.set(1e-9);
		try {
			return work.get();
		} finally {
			Mana.DISCOUNT.set(was);
		}
	}

	private static boolean wonder(Ctx c, Spell carrier, Vec3 at, String toggle) {
		Cast cast = new Cast(c.player, com.omnispell.item.WandItem.heldWand(c.player), carrier);
		return free(() -> Targeting.aimedAt(at, () -> {
			try {
				return Rifts.handles(toggle) ? Rifts.cast(cast, toggle) : Wonders.cast(cast, toggle);
			} catch (Exception e) {
				com.omnispell.Omnispell.LOG.error("Ritual effect {} failed", toggle, e);
				return false;
			}
		}));
	}

	/** A storm of the game's great effects over the area, again and again while the ritual lasts. */
	private static void storm(Ctx c, String w) {
		Spell carrier = carrier(c);
		Spell own = barrageSpell(c);
		ServerLevel level = c.level;
		c.st.pulses.add((st, age) -> {
			long pulse = age / 10;
			Vec3 spot = spot(c, st);
			switch (w) {
				case "meteor_shower" -> {
					if (pulse % 4 == 0) {
						wonder(c, carrier, spot, "meteor");
						scarLater(c, spot, 2.2, 25);
					}
				}
				case "firestorm" -> {
					if (pulse % 6 == 0) wonder(c, carrier, spot, "inferno");
					if (pulse % 6 == 3) {
						wonder(c, carrier, spot, "meteor");
						scarLater(c, spot, 1.8, 25);
					}
					embers(level, st);
				}
				case "thunderstorm" -> {
					lightning(c, spot, st);
					if (pulse % 3 == 0) lightning(c, spot(c, st), st);
					if (pulse % 8 == 0) wonder(c, carrier, spot, "chain_lightning");
					darken(level, st);
				}
				case "blizzard" -> {
					if (pulse % 14 == 0) wonder(c, carrier, st.center, "blizzard");
					if (pulse % 3 == 0) wonder(c, carrier, spot, "ice_spikes");
					snow(level, st);
				}
				case "earthquake" -> {
					if (pulse % 6 == 0) wonder(c, carrier, spot, "earthquake");
					if (pulse % 2 == 0) fissure(c, spot);
				}
				case "tidal_wave" -> {
					if (pulse % 6 == 0) wonder(c, carrier, spot, "tidal_wave");
					if (pulse % 3 == 1) wonder(c, carrier, spot, "geyser");
				}
				case "black_hole" -> {
					if (pulse == 0) wonder(c, carrier, st.center, "black_hole");
					pull(c, st);
					rip(c, st, 2);
				}
				case "cyclone" -> {
					if (pulse % 2 == 0) wonder(c, carrier, spot, "vortex");
					gusts(c, st);
				}
				case "tendril_field" -> {
					if (pulse % 4 == 0) wonder(c, carrier, spot, "tendrils");
				}
				case "blood_moon" -> {
					if (pulse % 8 == 0) wonder(c, carrier, spot, "bloodletting");
					bloodSky(level, st);
				}
				case "sky_lances" -> {
					if (pulse % 2 == 0) {
						wonder(c, carrier, spot, "sky_beam");
						scarLater(c, spot, 1.4, 12);
					}
					if (pulse == 0 || pulse % 20 == 10) wonder(c, carrier, st.center, "solar_flare");
				}
				default -> { // barrage: the first part's own spell, cast at foe after foe
					if (pulse % 2 == 0) {
						LivingEntity foe = randomFoe(c, st);
						if (foe != null) barrage(c, own, foe);
					}
				}
			}
			return true;
		});
	}

	private static Spell barrageSpell(Ctx c) {
		Spell.RitualPart first = c.spell.parts.get(0);
		if (first.spell != null) return first.spell;
		Spell s = Ritual.partSpell(c.spell, 0);
		s.type = "attack";
		Fallback.fill(s);
		return s;
	}

	private static void barrage(Ctx c, Spell own, LivingEntity foe) {
		Cast cast = new Cast(c.player, com.omnispell.item.WandItem.heldWand(c.player), own);
		Vec3 at = foe.getBoundingBox().getCenter();
		free(() -> Targeting.aimedAt(at, () -> {
			try {
				return Weapons.cast(cast) || CombatEffects.cast(cast);
			} catch (Exception e) {
				com.omnispell.Omnispell.LOG.error("Ritual barrage failed", e);
				return false;
			}
		}));
		scarLater(c, foe.position(), 1.2, 6);
	}

	/** Where the storm strikes next: a foe in the area, else somewhere in it. */
	private static Vec3 spot(Ctx c, RitualCast.Standing st) {
		LivingEntity foe = randomFoe(c, st);
		if (foe != null && c.level.getRandom().nextInt(4) != 0) return foe.position();
		double a = c.level.getRandom().nextDouble() * Math.PI * 2, r = Math.sqrt(c.level.getRandom().nextDouble()) * st.radius;
		return surface(c.level, st.center.add(Math.cos(a) * r, 0, Math.sin(a) * r));
	}

	static Vec3 surface(ServerLevel level, Vec3 at) {
		BlockPos top = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(at));
		if (Math.abs(top.getY() - at.y) > 12) return ground(level, at.add(0, 4, 0));
		return Vec3.atBottomCenterOf(top);
	}

	/** A foe: anything hostile, or anything that has set itself against the caster or a friend. Never a friend. */
	static boolean foe(ServerPlayer owner, LivingEntity e) {
		if (e == null || !e.isAlive() || e == owner || e.isSpectator()) return false;
		if (Defenses.ally(owner, e) || com.omnispell.familiar.Familiars.isFamiliar(e) || Conjuring.isConjured(e)) return false;
		if (e instanceof Player) return false;
		if (e instanceof Enemy) return true;
		return e instanceof Mob mob && mob.getTarget() != null && (mob.getTarget() == owner || Defenses.ally(owner, mob.getTarget()));
	}

	static List<LivingEntity> foes(Ctx c, Vec3 at, double radius) {
		List<LivingEntity> out = new ArrayList<>();
		for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(radius, radius * 0.6 + 4, radius), e -> foe(c.player, e))) {
			if (e.position().distanceToSqr(at) <= (radius + 1) * (radius + 1) + 36) out.add(e);
		}
		return out;
	}

	private static LivingEntity randomFoe(Ctx c, RitualCast.Standing st) {
		List<LivingEntity> all = foes(c, st.center, st.radius);
		return all.isEmpty() ? null : all.get(c.level.getRandom().nextInt(all.size()));
	}

	private static void hurt(Ctx c, LivingEntity e, double amount, String element) {
		float damage = (float) (amount * c.fierce * c.cast.damageBonus(element));
		Modifiers.withSpellElement(element, () -> e.omni$hurtServer(c.level, c.level.damageSources().indirectMagic(c.player, c.player), damage));
	}

	private static void lightning(Ctx c, Vec3 at, RitualCast.Standing st) {
		net.minecraft.world.entity.LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(c.level);
		if (bolt == null) return;
		bolt.omni$snapTo(at.x, at.y, at.z);
		bolt.setVisualOnly(true);
		c.level.addFreshEntity(bolt);
		for (LivingEntity e : foes(c, at, 2.5)) {
			hurt(c, e, 7, "storm");
			e.igniteForSeconds(2);
		}
		scarLater(c, at, 1.3, 2);
	}

	private static void fissure(Ctx c, Vec3 at) {
		for (LivingEntity e : foes(c, at, 3)) {
			if (!e.onGround()) continue;
			hurt(c, e, 4, "stone");
			e.push(0, 0.5, 0);
			e.hurtMarked = true;
		}
		c.level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(ParticleTypes.BLOCK, c.level.getBlockState(BlockPos.containing(at).below())), at.x, at.y + 0.2, at.z, 30, 1.5, 0.2, 1.5, 0.1);
		scar(c, at.add(0, -1, 0), 1.6);
	}

	/** The black hole draws in everything around it that is not a friend, and crushes what reaches its heart. */
	private static void pull(Ctx c, RitualCast.Standing st) {
		Vec3 heart = st.center.add(0, 2.5, 0);
		for (LivingEntity e : foes(c, heart, st.radius + 4)) {
			Vec3 to = heart.subtract(e.position());
			double d = to.length();
			if (d < 1.8) {
				hurt(c, e, 3, "void");
				continue;
			}
			Vec3 v = to.normalize().scale(Math.min(0.55, 0.12 + 2.0 / d));
			e.push(v.x, v.y * 0.6 + 0.04, v.z);
			e.hurtMarked = true;
		}
		for (int i = 0; i < 16; i++) {
			double a = c.level.getRandom().nextDouble() * Math.PI * 2, r = 1 + c.level.getRandom().nextDouble() * st.radius;
			c.level.sendParticles(ParticleTypes.REVERSE_PORTAL, heart.x + Math.cos(a) * r, heart.y + (c.level.getRandom().nextDouble() - 0.5) * 3, heart.z + Math.sin(a) * r, 0, -Math.cos(a), 0, -Math.sin(a), 0.6);
		}
		c.level.sendParticles(ParticleTypes.SQUID_INK, heart.x, heart.y, heart.z, 8, 0.4, 0.4, 0.4, 0.02);
	}

	/** Blocks torn loose and dragged in: half of them are lost in the dark, half fall out again as what they were. */
	private static void rip(Ctx c, RitualCast.Standing st, int count) {
		Vec3 heart = st.center.add(0, 2.5, 0);
		for (int i = 0; i < count; i++) {
			double a = c.level.getRandom().nextDouble() * Math.PI * 2, r = 2 + c.level.getRandom().nextDouble() * (st.radius - 2);
			BlockPos top = c.level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, BlockPos.containing(st.center.add(Math.cos(a) * r, 0, Math.sin(a) * r))).below();
			if (!breakable(c, top)) continue;
			BlockState state = c.level.getBlockState(top);
			FallingBlockEntity fb = FallingBlockEntity.fall(c.level, top, state);
			fb.disableDrop();
			fb.setNoGravity(true);
			Vec3 to = heart.subtract(fb.position()).normalize().scale(0.35);
			fb.setDeltaMovement(to.x, to.y + 0.15, to.z);
			boolean keep = c.level.getRandom().nextBoolean();
			int[] life = {0};
			st.pulses.add((s, age) -> {
				life[0] += 10;
				if (fb.isRemoved()) return false;
				Vec3 now = heart.subtract(fb.position());
				if (now.length() < 1.6 || life[0] > 80) {
					if (keep) net.minecraft.world.level.block.Block.dropResources(state, c.level, BlockPos.containing(fb.position()));
					c.level.sendParticles(ParticleTypes.REVERSE_PORTAL, fb.getX(), fb.getY(), fb.getZ(), 6, 0.2, 0.2, 0.2, 0.1);
					fb.discard();
					return false;
				}
				Vec3 v = now.normalize().scale(0.4);
				fb.setDeltaMovement(v.x, v.y, v.z);
				fb.hurtMarked = true;
				return true;
			});
		}
	}

	private static void gusts(Ctx c, RitualCast.Standing st) {
		for (LivingEntity e : foes(c, st.center, st.radius)) {
			if (c.level.getRandom().nextInt(3) != 0) continue;
			Vec3 tangent = new Vec3(-(e.getZ() - st.center.z), 0, e.getX() - st.center.x).normalize().scale(0.5);
			e.push(tangent.x, 0.25, tangent.z);
			e.hurtMarked = true;
		}
		c.level.sendParticles(ParticleTypes.CLOUD, st.center.x, st.center.y + 3, st.center.z, 20, st.radius * 0.5, 2, st.radius * 0.5, 0.1);
	}

	private static void embers(ServerLevel level, RitualCast.Standing st) {
		level.sendParticles(ParticleTypes.LAVA, st.center.x, st.center.y + 6, st.center.z, 6, st.radius * 0.6, 2, st.radius * 0.6, 0);
		level.sendParticles(ParticleTypes.LARGE_SMOKE, st.center.x, st.center.y + 10, st.center.z, 10, st.radius * 0.7, 2, st.radius * 0.7, 0.01);
	}

	private static void darken(ServerLevel level, RitualCast.Standing st) {
		level.sendParticles(ParticleTypes.LARGE_SMOKE, st.center.x, st.center.y + 14, st.center.z, 14, st.radius * 0.8, 1, st.radius * 0.8, 0.0);
		level.sendParticles(ParticleTypes.RAIN, st.center.x, st.center.y + 8, st.center.z, 30, st.radius * 0.7, 4, st.radius * 0.7, 0.0);
	}

	private static void snow(ServerLevel level, RitualCast.Standing st) {
		level.sendParticles(ParticleTypes.SNOWFLAKE, st.center.x, st.center.y + 6, st.center.z, 40, st.radius * 0.7, 3, st.radius * 0.7, 0.02);
	}

	private static void bloodSky(ServerLevel level, RitualCast.Standing st) {
		level.sendParticles(com.omnispell.compat.Particles.dust(0x8A0303, 2.0f), st.center.x, st.center.y + 10, st.center.z, 16, st.radius * 0.8, 2, st.radius * 0.8, 0);
	}

	private static void ring(Ctx c, int colour) {
		RitualCast.Standing st = c.st;
		st.pulses.add((s, age) -> {
			if (age % 40 != 0) return true;
			int points = (int) (s.radius * 4);
			for (int i = 0; i < points; i++) {
				double a = i * Math.PI * 2 / points + age * 0.01;
				Vec3 at = s.center.add(Math.cos(a) * s.radius, 0.2, Math.sin(a) * s.radius);
				c.level.sendParticles(com.omnispell.compat.Particles.dust(colour, 1.4f), at.x, at.y, at.z, 1, 0, 0.1, 0, 0);
			}
			return true;
		});
	}

	// ------------------------------------------------------------------ the land it scars

	/** Can a ritual tear this block out? Not the world's bones, nothing that holds things, nothing someone conjured. */
	static boolean breakable(Ctx c, BlockPos pos) {
		BlockState state = c.level.getBlockState(pos);
		if (state.isAir() || !state.getFluidState().isEmpty() || state.hasBlockEntity()) return false;
		float hardness = state.getDestroySpeed(c.level, pos);
		if (hardness < 0 || hardness > 30) return false;
		if (Masonry.isConjured(c.level, pos)) return false;
		if (c.lairs.tierNeeded(pos) > 0) return false;
		return c.level.mayInteract(c.player, pos);
	}

	/** A strike tears up the ground where it lands: each block is either thrown loose, dropping as itself, or lost. */
	static void scar(Ctx c, Vec3 at, double radius) {
		if (c.spell == null || !"attack".equals(Ritual.kind(c.spell))) return;
		BlockPos centre = BlockPos.containing(at);
		int r = (int) Math.ceil(radius);
		int broken = 0;
		for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= 0; dy++) for (int dz = -r; dz <= r; dz++) {
			if (dx * dx + dy * dy * 2 + dz * dz > radius * radius) continue;
			if (broken > 18) return;
			BlockPos pos = centre.offset(dx, dy, dz);
			if (!breakable(c, pos)) continue;
			if (c.level.getRandom().nextFloat() < 0.35f) continue; // ragged, not a perfect bowl
			c.level.destroyBlock(pos, c.level.getRandom().nextBoolean(), c.player);
			broken++;
		}
	}

	private static void scarLater(Ctx c, Vec3 at, double radius, int ticks) {
		Tasks.later(ticks, () -> scar(c, surface(c.level, at).add(0, -0.5, 0), radius));
	}

	// ------------------------------------------------------------------ creatures

	/** Spawns the ritual's creatures around its place: an army, a titan, or guards about the caster. */
	private static void army(Ctx c, String body, int count, double size, double might, boolean guard) {
		String element = Ritual.element(c.spell);
		for (Spell.Layer l : c.spell.ritual.layers) if ("infuse".equals(l.kind) && l.part == 1) element = l.effect;
		List<Mob> made = creatures(c, body, element, count, size, might, guard ? c.player.position() : c.at, null, 0, guard);
		c.creatures.addAll(made);
	}

	/** Makes creatures for the ritual; tethered to {@code home} when it is set. */
	static List<Mob> creatures(Ctx c, String body, String element, int count, double size, double might, Vec3 around, Vec3 home, double leash, boolean guard) {
		List<Mob> made = new ArrayList<>();
		int ticks = c.st == null ? 20 * 60 * 5 : c.st.total + 40;
		Spell look = creatureSpell(c, body, element);
		double spread = Math.max(2.5, Math.sqrt(count) * 1.8);
		for (int i = 0; i < count; i++) {
			double a = i * Math.PI * 2 / Math.max(1, count) + c.level.getRandom().nextDouble() * 0.4;
			double r = count == 1 ? 0 : spread * (0.6 + 0.4 * ((i % 3) / 2.0));
			Vec3 spot = surface(c.level, around.add(Math.cos(a) * r, 0, Math.sin(a) * r));
			String name = (element == null || element.equals("arcane") ? "" : capital(elementWord(element)) + " ") + capital(bodyName(body));
			Mob mob = Conjuring.ritualCreature(c.player, look, body, name, spot, ticks, home, leash, size, might, guard);
			if (mob == null) continue;
			made.add(mob);
			if (c.st != null) c.st.creatures.add(mob.getUUID());
		}
		return made;
	}

	private static String capital(String s) {
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	private static String bodyName(String body) {
		return switch (body == null ? "" : body) {
			case "insect" -> "hornet";
			case "undead" -> "risen";
			case "" -> "spirit";
			default -> body;
		};
	}

	private static String elementWord(String e) {
		return switch (e) {
			case "ice" -> "frost";
			case "water" -> "tide";
			case "nature" -> "thorn";
			case "light" -> "radiant";
			default -> e;
		};
	}

	/** The look of a ritual's creatures: its element's word and the creature's own, as a conjuration of them would be. */
	private static Spell creatureSpell(Ctx c, String body, String element) {
		Spell s = new Spell();
		s.type = "conjuration";
		s.words = new ArrayList<>();
		String base = baseWord(element);
		if (base != null) s.words.add(base);
		s.id = c.spell.id + "#" + body + "#" + element;
		s.name = c.spell.name;
		s.tier = 5;
		s.plan = new Spell.Plan();
		s.plan.version = 9;
		s.plan.body = body;
		s.code.element = element == null ? "arcane" : element;
		s.code.primaryValue = 30;
		return s;
	}

	private static String baseWord(String element) {
		return switch (element == null ? "" : element) {
			case "fire" -> "base:Fire";
			case "ice" -> "base:Ice";
			case "water" -> "base:Water";
			case "stone" -> "base:Earth";
			case "wind" -> "base:Air";
			case "storm" -> "base:Lightning";
			case "nature" -> "base:Nature";
			case "light" -> "base:Light";
			case "shadow" -> "base:Shadow";
			case "void" -> "base:Void";
			case "blood" -> "base:Blood";
			default -> null;
		};
	}

	/** Renewing a ritual calls back its fallen guards and soldiers. */
	static void replenish(ServerPlayer player, RitualCast.Standing st) {
		Spell spell = st.spell;
		if (spell.ritual == null) return;
		int alive = 0;
		for (UUID id : st.creatures) {
			Entity e = st.level.getEntity(id);
			if (e != null && e.isAlive()) alive++;
		}
		st.creatures.removeIf(id -> st.level.getEntity(id) == null || !st.level.getEntity(id).isAlive());
		Ctx c = new Ctx(player, st.level, spell, new Cast(player, com.omnispell.item.WandItem.heldWand(player), spell), st.center, st.facing, st);
		String w = Ritual.working(spell);
		int want = 0;
		if (w.equals("army")) want += Ritual.armySize(spell);
		if (w.equals("titan")) want += 1;
		for (Spell.Layer l : spell.ritual.layers) if ("guardians".equals(l.kind)) want += l.count > 0 ? l.count : 2;
		if (alive >= want) return;
		if (w.equals("army") || w.equals("titan")) {
			int missing = Math.min(want - alive, w.equals("titan") ? 1 : Ritual.armySize(spell));
			creatures(c, spell.ritual.body, Ritual.element(spell), missing, w.equals("titan") ? 3.0 : 1.0, w.equals("titan") ? 5.0 : 1.0, st.center, null, 0, false);
		} else {
			for (Spell.Layer l : spell.ritual.layers) {
				if (!"guardians".equals(l.kind) || alive >= want) continue;
				int n = Math.min(want - alive, l.count > 0 ? l.count : 2);
				creatures(c, l.body, l.element, n, 1.0, 1.2, st.center, st.center, st.radius + 2, true);
				alive += n;
			}
		}
	}

	// ------------------------------------------------------------------ defense workings

	/** Who an aegis or a sanctuary takes in: the caster, and friends close by. */
	private static List<LivingEntity> company(Ctx c, double radius) {
		List<LivingEntity> out = new ArrayList<>();
		out.add(c.player);
		for (LivingEntity e : c.level.getEntitiesOfClass(LivingEntity.class, c.player.getBoundingBox().inflate(radius), e -> e != c.player && e instanceof Player && Defenses.ally(c.player, e))) out.add(e);
		return out;
	}

	private static final Map<UUID, Aegis> CLAD = new HashMap<>();

	/** What an aegis gives one wearer. */
	private static final class Aegis {
		final RitualCast.Standing st;
		String look;
		final List<String> buffs = new ArrayList<>();
		boolean burning, freezing, thorns;

		Aegis(RitualCast.Standing st) {
			this.st = st;
		}
	}

	private static void aegis(Ctx c) {
		String look = c.spell.ritual.armor == null ? "wizard" : c.spell.ritual.armor;
		List<LivingEntity> company = company(c, 8);
		for (LivingEntity e : company) {
			Aegis a = new Aegis(c.st);
			a.look = look;
			a.buffs.addAll(c.spell.ritual.buffs);
			a.thorns = look.equals("diamond") || look.equals("netherite");
			CLAD.put(e.getUUID(), a);
			c.st.clad.add(e.getUUID());
			if (look.equals("gold") || a.buffs.contains("absorption")) e.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, c.st.total, look.equals("gold") ? 2 : 1, true, false, true));
			c.level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, e.getX(), e.getY() + 1, e.getZ(), 40, 0.4, 0.8, 0.4, 0.3);
		}
		sendArmor(c.level, c.st, look, Fx.color(color(c.spell)));
		c.st.pulses.add((st, age) -> {
			if (age % 40 != 0) return true;
			for (UUID id : st.clad) {
				if (!(st.level.getEntity(id) instanceof LivingEntity e) || !e.isAlive()) continue;
				Aegis a = CLAD.get(id);
				if (a == null || a.st != st) continue;
				for (MobEffectInstance m : boons(a)) e.addEffect(m);
			}
			return true;
		});
		c.st.onEnd.add(() -> {
			for (UUID id : c.st.clad) {
				Aegis a = CLAD.get(id);
				if (a != null && a.st == c.st) CLAD.remove(id);
				if (c.level.getEntity(id) instanceof LivingEntity e) {
					for (MobEffectInstance m : boons(a == null ? new Aegis(c.st) : a)) {
						MobEffectInstance had = e.getEffect(m.getEffect());
						if (had != null && had.getDuration() <= 320) e.removeEffect(m.getEffect());
					}
				}
			}
			sendArmor(c.level, c.st, "none", 0);
		});
	}

	/** The boons an aegis keeps on its wearer: the armor's own, then the ritual's. Short, and renewed while it lasts. */
	private static List<MobEffectInstance> boons(Aegis a) {
		List<MobEffectInstance> out = new ArrayList<>();
		switch (a.look == null ? "wizard" : a.look) {
			case "netherite" -> {
				out.add(boon(MobEffects.DAMAGE_RESISTANCE, 1));
				out.add(boon(MobEffects.FIRE_RESISTANCE, 0));
			}
			case "diamond", "iron" -> out.add(boon(MobEffects.DAMAGE_RESISTANCE, 0));
			case "gold" -> out.add(boon(MobEffects.REGENERATION, 0));
			default -> out.add(boon(MobEffects.DIG_SPEED, 0));
		}
		for (String b : a.buffs) {
			Holder<MobEffect> effect = switch (b) {
				case "strength" -> MobEffects.DAMAGE_BOOST;
				case "haste" -> MobEffects.DIG_SPEED;
				case "speed" -> MobEffects.MOVEMENT_SPEED;
				case "resistance" -> MobEffects.DAMAGE_RESISTANCE;
				case "regeneration" -> MobEffects.REGENERATION;
				case "fire_resistance" -> MobEffects.FIRE_RESISTANCE;
				case "water_breathing" -> MobEffects.WATER_BREATHING;
				case "night_vision" -> MobEffects.NIGHT_VISION;
				case "jump_boost" -> MobEffects.JUMP;
				case "slow_falling" -> MobEffects.SLOW_FALLING;
				default -> null;
			};
			if (effect == null) continue;
			boolean have = false;
			for (MobEffectInstance m : out) if (m.getEffect().equals(effect)) have = true;
			if (!have) out.add(boon(effect, 0));
		}
		return out;
	}

	private static MobEffectInstance boon(Holder<MobEffect> effect, int amp) {
		return new MobEffectInstance(effect, effect == MobEffects.NIGHT_VISION ? 300 : 80, amp, true, false, true);
	}

	private static void sendArmor(ServerLevel level, RitualCast.Standing st, String look, int colour) {
		for (UUID id : st.clad) {
			Entity e = level.getEntity(id);
			if (e == null) continue;
			com.omnispell.net.OmniNet.RitualArmor packet = new com.omnispell.net.OmniNet.RitualArmor(e.getId(), look, colour, look.equals("none") ? 0 : (int) Math.min(Integer.MAX_VALUE, st.left()));
			for (ServerPlayer viewer : level.players()) net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(viewer, packet);
		}
	}

	/** A player who joins (or comes near) late sees the armor already on those wearing it. */
	public static void showArmorTo(ServerPlayer viewer) {
		for (Map.Entry<UUID, Aegis> en : CLAD.entrySet()) {
			Entity e = ((net.minecraft.server.level.ServerLevel) viewer.level()).getEntity(en.getKey());
			Aegis a = en.getValue();
			if (e == null || a.st.left() <= 0) continue;
			net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(viewer, new com.omnispell.net.OmniNet.RitualArmor(e.getId(), a.look, Fx.color(color(a.st.spell)), (int) a.st.left()));
		}
	}

	/** Armor of light answers blows: diamond and netherite cut those who strike its wearer; fire in it burns those its wearer strikes. */
	public static void afterHurt(LivingEntity victim, DamageSource source, float amount) {
		if (amount <= 0 || !(victim.level() instanceof ServerLevel level)) return;
		Entity attacker = source.getEntity();
		Aegis worn = CLAD.get(victim.getUUID());
		if (worn != null && worn.thorns && attacker instanceof LivingEntity hitter && attacker != victim && !(attacker instanceof Player)) {
			hitter.omni$hurtServer(level, level.damageSources().thorns(victim), 2.0f);
		}
		if (attacker instanceof LivingEntity striker) {
			Aegis wielder = CLAD.get(striker.getUUID());
			if (wielder != null && wielder.burning && source.getDirectEntity() == striker) victim.igniteForSeconds(3);
			if (wielder != null && wielder.freezing && source.getDirectEntity() == striker) victim.setTicksFrozen(Math.min(victim.getTicksRequiredToFreeze() + 60, victim.getTicksFrozen() + 80));
			String infused = INFUSED.get(striker.getUUID());
			if (infused != null && source.getDirectEntity() == striker) infusedBlow(level, striker, victim, infused);
		}
	}

	/** Creatures a ritual filled with an element: their blows carry it. */
	private static final Map<UUID, String> INFUSED = new HashMap<>();

	private static void infusedBlow(ServerLevel level, LivingEntity striker, LivingEntity victim, String element) {
		switch (element) {
			case "fire" -> victim.igniteForSeconds(4);
			case "ice" -> {
				victim.setTicksFrozen(Math.min(victim.getTicksRequiredToFreeze() + 80, victim.getTicksFrozen() + 100));
				victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 1));
			}
			case "nature" -> victim.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
			case "shadow" -> victim.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0));
			case "void", "blood" -> victim.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0));
			case "storm" -> {
				if (striker.getRandom().nextInt(4) == 0) {
					net.minecraft.world.entity.LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
					if (bolt != null) {
						bolt.omni$snapTo(victim.getX(), victim.getY(), victim.getZ());
						bolt.setVisualOnly(true);
						level.addFreshEntity(bolt);
						victim.omni$hurtServer(level, level.damageSources().lightningBolt(), 4f);
					}
				}
			}
			case "light" -> victim.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
			case "wind" -> {
				Vec3 away = victim.position().subtract(striker.position()).multiply(1, 0, 1);
				if (away.lengthSqr() > 0.01) victim.push(away.normalize().x * 0.8, 0.3, away.normalize().z * 0.8);
				victim.hurtMarked = true;
			}
			default -> {
			}
		}
	}

	private static void sanctuary(Ctx c) {
		Map<UUID, Integer> lingering = new HashMap<>();
		c.st.pulses.add((st, age) -> {
			for (LivingEntity e : foes(c, st.center, st.radius)) {
				Vec3 away = e.position().subtract(st.center).multiply(1, 0, 1);
				if (away.lengthSqr() < 0.01) away = new Vec3(1, 0, 0);
				e.push(away.normalize().x * 0.45, 0.15, away.normalize().z * 0.45);
				e.hurtMarked = true;
				int stay = lingering.merge(e.getUUID(), 1, Integer::sum);
				if (stay >= 6 && unmakeable(e)) {
					st.level.sendParticles(ParticleTypes.END_ROD, e.getX(), e.getY() + e.getBbHeight() / 2, e.getZ(), 20, 0.3, 0.5, 0.3, 0.05);
					st.level.playSound(null, e.blockPosition(), SoundEvents.ALLAY_ITEM_TAKEN, SoundSource.HOSTILE, 1.0f, 0.6f);
					e.discard();
				}
			}
			if (age % 40 == 0) {
				for (LivingEntity f : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(st.center, st.center).inflate(st.radius), x -> x == c.player || Defenses.ally(c.player, x))) {
					if (f.position().distanceTo(st.center) > st.radius) continue;
					f.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 60, 0, true, false, true));
				}
				st.level.sendParticles(ParticleTypes.HAPPY_VILLAGER, st.center.x, st.center.y + 1, st.center.z, 14, st.radius * 0.5, 0.6, st.radius * 0.5, 0);
			}
			return true;
		});
	}

	/** Only lesser hostile things are unmade by a sanctuary: never a boss, a named creature, or something tough. */
	private static boolean unmakeable(LivingEntity e) {
		if (!(e instanceof Mob mob) || mob.isPersistenceRequired() || mob.hasCustomName()) return false;
		if (e.getMaxHealth() > 40) return false;
		return !(e instanceof net.minecraft.world.entity.boss.wither.WitherBoss) && !(e instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon);
	}

	private static void bastion(Ctx c) {
		c.st.pulses.add((st, age) -> {
			keepOut(c, st, st.radius);
			deflect(c, st, st.radius);
			if (age % 40 == 0) {
				for (LivingEntity f : c.level.getEntitiesOfClass(LivingEntity.class, new AABB(st.center, st.center).inflate(st.radius), x -> x == c.player || Defenses.ally(c.player, x))) {
					if (f.position().distanceTo(st.center) <= st.radius) f.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false, true));
				}
			}
			dome(c.level, st);
			return true;
		});
	}

	private static void dome(ServerLevel level, RitualCast.Standing st) {
		for (int i = 0; i < 24; i++) {
			double a = level.getRandom().nextDouble() * Math.PI * 2, up = level.getRandom().nextDouble() * Math.PI / 2;
			double x = Math.cos(a) * Math.cos(up) * st.radius, y = Math.sin(up) * st.radius, z = Math.sin(a) * Math.cos(up) * st.radius;
			level.sendParticles(ParticleTypes.ENCHANT, st.center.x + x, st.center.y + y, st.center.z + z, 1, 0, 0, 0, 0);
		}
	}

	/** Hostile creatures cannot cross in: any found inside is thrown back out past the edge. */
	private static void keepOut(Ctx c, RitualCast.Standing st, double radius) {
		for (LivingEntity e : foes(c, st.center, radius + 1.5)) {
			Vec3 away = e.position().subtract(st.center).multiply(1, 0, 1);
			double d = away.length();
			if (d > radius + 1.2) continue;
			if (d < 0.01) away = new Vec3(1, 0, 0);
			Vec3 v = away.normalize().scale(0.7);
			e.push(v.x, 0.2, v.z);
			e.hurtMarked = true;
		}
	}

	/** Hostile creatures inside cannot leave: one that reaches the edge is thrown back in. */
	private static void contain(Ctx c, RitualCast.Standing st) {
		for (LivingEntity e : foes(c, st.center, st.radius + 2)) {
			Vec3 out = e.position().subtract(st.center).multiply(1, 0, 1);
			double d = out.length();
			if (d < st.radius - 1.5 || d > st.radius + 2) continue;
			Vec3 v = out.normalize().scale(-0.7);
			e.push(v.x, 0.15, v.z);
			e.hurtMarked = true;
		}
	}

	/** Arrows and other missiles from foes are turned to nothing inside. */
	private static void deflect(Ctx c, RitualCast.Standing st, double radius) {
		for (Projectile p : c.level.getEntitiesOfClass(Projectile.class, new AABB(st.center, st.center).inflate(radius))) {
			Entity owner = p.getOwner();
			if (owner == c.player || (owner instanceof LivingEntity l && Defenses.ally(c.player, l))) continue;
			if (p.position().distanceTo(st.center) > radius) continue;
			c.level.sendParticles(ParticleTypes.ENCHANTED_HIT, p.getX(), p.getY(), p.getZ(), 6, 0.1, 0.1, 0.1, 0.1);
			p.discard();
		}
	}

	// ------------------------------------------------------------------ the layers

	static void layer(Ctx c, Spell.Layer l) {
		if (l == null || l.kind == null || c == null) return;
		RitualCast.Standing st = c.st;
		switch (l.kind) {
			case "ground" -> {
				if (st != null) ground(c, l.effect);
			}
			case "traps" -> {
				if (c.site != null) RitualBuild.traps(c, l.effect);
			}
			case "guardians" -> guardians(c, l);
			case "ward" -> {
				if (st == null) return;
				st.pulses.add((s, age) -> {
					switch (l.effect) {
						case "deflect" -> deflect(c, s, s.radius + 2);
						case "repel" -> keepOut(c, s, s.radius);
						case "contain" -> contain(c, s);
						case "conceal" -> {
							if (age % 40 == 0) for (LivingEntity f : company(c, s.radius)) if (f.position().distanceTo(s.center) <= s.radius) f.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false, true));
						}
						case "glow" -> {
							if (age % 40 == 0) for (LivingEntity e : foes(c, s.center, s.radius + 10)) e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, true, false));
						}
						default -> {
						}
					}
					return true;
				});
			}
			case "armor" -> {
				if ("aegis".equals(Ritual.working(c.spell)) && st != null) {
					for (UUID id : st.clad) {
						Aegis a = CLAD.get(id);
						if (a != null) {
							a.look = l.effect;
							a.thorns = l.effect.equals("diamond") || l.effect.equals("netherite");
						}
					}
					sendArmor(c.level, st, l.effect, Fx.color(color(c.spell)));
				} else {
					for (Mob m : c.creatures) armorUp(m, l.effect);
				}
			}
			case "infuse" -> {
				String e = l.effect;
				if ("aegis".equals(Ritual.working(c.spell)) && st != null) {
					for (UUID id : st.clad) {
						Aegis a = CLAD.get(id);
						if (a == null) continue;
						for (String b : Ritual.buffsFor(e)) if (!a.buffs.contains(b)) a.buffs.add(b);
						if (e.equals("fire")) a.burning = true;
						if (e.equals("ice")) a.freezing = true;
					}
				} else {
					for (Mob m : c.creatures) {
						INFUSED.put(m.getUUID(), e);
						c.level.sendParticles(ParticleTypes.FLAME, m.getX(), m.getY() + 1, m.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
						if (e.equals("fire")) m.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, c.st == null ? 6000 : c.st.total, 0, false, false));
					}
					if (st != null) st.onEnd.add(() -> {
						for (Mob m : c.creatures) INFUSED.remove(m.getUUID());
					});
				}
			}
			case "amplify" -> {
				if (st == null) return;
				switch (l.effect) {
					case "wider" -> {
						if (!Ritual.structure(c.spell)) st.widen(1.35);
					}
					case "longer" -> st.lengthen(0.5);
					default -> c.fierce *= 1.5;
				}
			}
			case "echo" -> {
				if (st != null) st.lengthen(0.6);
			}
			default -> {
			}
		}
		if (st != null) c.level.sendParticles(ParticleTypes.END_ROD, st.center.x, st.center.y + 1, st.center.z, 40, st.radius * 0.4, 1, st.radius * 0.4, 0.05);
	}

	private static void armorUp(Mob m, String look) {
		net.minecraft.world.item.Item[] set = switch (look) {
			case "netherite" -> new net.minecraft.world.item.Item[]{Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE, Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS};
			case "diamond" -> new net.minecraft.world.item.Item[]{Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE, Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS};
			case "gold" -> new net.minecraft.world.item.Item[]{Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS};
			default -> new net.minecraft.world.item.Item[]{Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
		};
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		boolean wears = m.canUseSlot(EquipmentSlot.CHEST);
		for (int i = 0; i < 4; i++) {
			if (wears) {
				m.setItemSlot(slots[i], new ItemStack(set[i]));
				m.setDropChance(slots[i], 0f);
			}
		}
		if (!wears) { // a cat or a wolf cannot wear a breastplate: the armor's strength is laid on it instead
			var armor = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR);
			if (armor != null) armor.setBaseValue(armor.getBaseValue() + (look.equals("netherite") ? 14 : look.equals("diamond") ? 12 : 8));
			var tough = m.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS);
			if (tough != null && (look.equals("netherite") || look.equals("diamond"))) tough.setBaseValue(tough.getBaseValue() + 4);
		}
		m.level().omni$playSound(null, m.blockPosition(), SoundEvents.ARMOR_EQUIP_NETHERITE, SoundSource.NEUTRAL, 0.8f, 1.0f);
	}

	private static void guardians(Ctx c, Spell.Layer l) {
		int count = l.count > 0 ? l.count : 2;
		String element = l.element != null ? l.element : c.spell.ritual.accent != null ? c.spell.ritual.accent : Ritual.element(c.spell);
		if (c.permanent()) {
			RitualBuild.pets(c, l.body, count);
			return;
		}
		boolean tethered = Ritual.structure(c.spell) || "sanctuary".equals(Ritual.working(c.spell)) || "bastion".equals(Ritual.working(c.spell));
		Vec3 home = tethered ? (c.site != null ? c.site.middle : c.at) : null;
		double leash = c.site != null ? c.site.reach + 3 : c.radius();
		List<Mob> made = creatures(c, l.body, element, count, 1.0, 1.2, home != null ? home : c.player.position(), home, leash, !tethered);
		if (l.element != null || c.spell.ritual.accent != null) for (Mob m : made) INFUSED.put(m.getUUID(), element);
		c.creatures.addAll(made);
		if (c.st != null) c.st.onEnd.add(() -> {
			for (Mob m : made) INFUSED.remove(m.getUUID());
		});
	}

	private static void ground(Ctx c, String effect) {
		c.st.pulses.add((st, age) -> {
			if (age % 20 != 0) return true;
			ServerLevel level = st.level;
			List<LivingEntity> foes = foes(c, st.center, st.radius);
			switch (effect) {
				case "strike" -> {
					if (!foes.isEmpty() && age % 40 == 0) lightning(c, foes.get(level.getRandom().nextInt(foes.size())).position(), st);
				}
				case "burn" -> {
					for (LivingEntity e : foes) if (e.onGround()) {
						e.igniteForSeconds(3);
						hurt(c, e, 1.5, "fire");
					}
					level.sendParticles(ParticleTypes.FLAME, st.center.x, st.center.y + 0.2, st.center.z, 30, st.radius * 0.6, 0.1, st.radius * 0.6, 0.01);
				}
				case "freeze" -> {
					for (LivingEntity e : foes) {
						e.setTicksFrozen(Math.min(e.getTicksRequiredToFreeze() + 40, e.getTicksFrozen() + 50));
						e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
					}
					level.sendParticles(ParticleTypes.SNOWFLAKE, st.center.x, st.center.y + 0.3, st.center.z, 30, st.radius * 0.6, 0.1, st.radius * 0.6, 0.01);
				}
				case "snare" -> {
					for (LivingEntity e : foes) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3));
					level.sendParticles(ParticleTypes.SCULK_SOUL, st.center.x, st.center.y + 0.2, st.center.z, 12, st.radius * 0.6, 0.1, st.radius * 0.6, 0.01);
				}
				case "slow" -> {
					for (LivingEntity e : foes) e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 1));
					level.sendParticles(ParticleTypes.SPLASH, st.center.x, st.center.y + 0.2, st.center.z, 40, st.radius * 0.6, 0.1, st.radius * 0.6, 0.01);
				}
				case "heal" -> {
					for (LivingEntity f : company(c, st.radius)) if (f.position().distanceTo(st.center) <= st.radius) f.heal(1.0f);
					level.sendParticles(ParticleTypes.HAPPY_VILLAGER, st.center.x, st.center.y + 0.4, st.center.z, 14, st.radius * 0.6, 0.2, st.radius * 0.6, 0);
				}
				case "poison" -> {
					for (LivingEntity e : foes) e.addEffect(new MobEffectInstance(MobEffects.POISON, 60, 0));
					level.sendParticles(ParticleTypes.ITEM_SLIME, st.center.x, st.center.y + 0.2, st.center.z, 20, st.radius * 0.6, 0.1, st.radius * 0.6, 0.01);
				}
				case "thorns" -> {
					for (LivingEntity e : foes) if (e.getDeltaMovement().horizontalDistanceSqr() > 0.001) hurt(c, e, 1.5, "nature");
					level.sendParticles(ParticleTypes.COMPOSTER, st.center.x, st.center.y + 0.2, st.center.z, 20, st.radius * 0.6, 0.1, st.radius * 0.6, 0.01);
				}
				case "quake" -> {
					for (LivingEntity e : foes) if (e.onGround()) {
						e.push((level.getRandom().nextDouble() - 0.5) * 0.4, 0.25, (level.getRandom().nextDouble() - 0.5) * 0.4);
						e.hurtMarked = true;
						hurt(c, e, 1.0, "stone");
					}
				}
				case "repel" -> keepOut(c, st, st.radius);
				case "drain" -> {
					float taken = 0;
					for (LivingEntity e : foes) {
						float before = e.getHealth();
						hurt(c, e, 1.0, "blood");
						taken += Math.max(0, before - e.getHealth());
					}
					if (taken > 0) c.player.heal(taken * 0.5f);
				}
				case "light" -> {
					for (LivingEntity e : foes) if (e.isInvertedHealAndHarm()) {
						hurt(c, e, 2.5, "light");
						e.igniteForSeconds(2);
					}
					level.sendParticles(ParticleTypes.END_ROD, st.center.x, st.center.y + 0.3, st.center.z, 16, st.radius * 0.6, 0.2, st.radius * 0.6, 0);
				}
				default -> {
				}
			}
			return true;
		});
	}
}
