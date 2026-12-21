package com.omnispell.spell;

import com.omnispell.Omnispell;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Conjured things that stay where they are put: a turret that shoots, a stormcloud that strikes what is beneath it, a totem that mends and steadies friends. */
public final class Sentries {
	private Sentries() {
	}

	public static final java.util.Set<String> FORMS = java.util.Set.of("turret", "stormcloud", "totem");
	public static final int REACH = 14, TOTEM = 6, CLOUD = 4;

	private record Sentry(Cast cast, String kind, Vec3 at, long since, long until, UUID owner, List<Entity> body) {
	}

	private static final List<Sentry> STANDING = new ArrayList<>();

	/** The kind a conjuration plans, or null. */
	public static String of(Spell spell) {
		String form = "conjuration".equals(spell.type) ? spell.planned("form") : null;
		return form != null && FORMS.contains(form) ? form : null;
	}

	private static int tier(Spell spell) {
		return Math.max(1, Math.min(5, spell.tier));
	}

	private static double might(Spell spell) {
		return spell.hasCharge("Maxima") ? 1.5 : spell.hasCharge("Minima") ? 0.7 : 1.0;
	}

	static double seconds(Spell spell) {
		return Math.max(3, spell.code.duration) * Omnispell.CONFIG.turnSeconds * (spell.hasCharge("Duratus") ? 1.6 : 1.0);
	}

	private static double base(Spell spell) {
		return (spell.code.primaryValue > 0 ? spell.code.primaryValue : tier(spell) * 6.0) * might(spell);
	}

	static float mends(Spell spell) {
		return (float) ((1 + 0.25 * tier(spell)) * might(spell));
	}

	public static boolean raise(Cast cast) {
		ServerPlayer p = cast.player;
		ServerLevel level = cast.level;
		Spell spell = cast.spell;
		String kind = of(spell);
		var hit = Targeting.block(p, 16);
		Vec3 spot;
		LivingEntity aimed = kind.equals("stormcloud") ? Targeting.entity(p, cast.range) : null;
		if (aimed != null) spot = aimed.position();
		else if (hit.getType() == HitResult.Type.MISS) spot = p.position().add(p.getLookAngle().multiply(1, 0, 1).normalize().scale(3));
		else spot = Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()));
		int n = Conjuring.count(spell, new java.util.Random());
		STANDING.removeIf(s -> {
			boolean mine = s.owner.equals(p.getUUID()) && s.kind.equals(kind); // a new one takes the old one's place
			if (mine) s.body.forEach(Summons::dismiss);
			return mine;
		});
		int ticks = (int) (seconds(spell) * 20);
		BlockState stuff = Defenses.stuff(spell).defaultBlockState();
		for (int i = 0; i < n; i++) {
			double a = i * Math.PI * 2 / n;
			Vec3 at = n == 1 ? spot : spot.add(Math.cos(a) * 2.5, 0, Math.sin(a) * 2.5);
			List<Entity> body = new ArrayList<>();
			switch (kind) {
				case "turret" -> {
					body.add(block(level, at, stuff, 0.3, 1.0, 0.3, 0, ticks));
					body.add(block(level, at, stuff, 0.7, 0.7, 0.7, 1.15, ticks));
				}
				case "totem" -> {
					body.add(block(level, at, stuff, 0.6, 0.25, 0.6, 0, ticks));
					body.add(block(level, at, stuff, 0.35, 1.3, 0.35, 0.25, ticks));
					body.add(block(level, at, stuff, 0.5, 0.5, 0.5, 1.55, ticks));
				}
				default -> at = at.add(0, overhead(level, at), 0);
			}
			STANDING.add(new Sentry(cast, kind, at, Tasks.now(), Tasks.now() + ticks, p.getUUID(), body));
			level.sendParticles(ParticleTypes.POOF, at.x, at.y + 0.6, at.z, 14, 0.4, 0.5, 0.4, 0.02);
		}
		level.playSound(null, spot.x, spot.y, spot.z, kind.equals("stormcloud") ? SoundEvents.LIGHTNING_BOLT_THUNDER : stuff.getSoundType().getPlaceSound(), SoundSource.PLAYERS, kind.equals("stormcloud") ? 0.4f : 1.0f, kind.equals("stormcloud") ? 1.4f : 0.8f);
		return true;
	}

	/** Five blocks up, or under whatever roof there is. */
	private static double overhead(ServerLevel level, Vec3 at) {
		var roof = level.clip(new ClipContext(at.add(0, 0.5, 0), at.add(0, 6, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, net.minecraft.world.phys.shapes.CollisionContext.empty()));
		return roof.getType() == HitResult.Type.MISS ? 5 : Math.max(1.5, roof.getLocation().y - at.y - 0.8);
	}

	/** One block of the spell's stuff, scaled, standing on the spot. It is only looked at: nothing bumps into it. */
	private static Entity block(ServerLevel level, Vec3 at, BlockState state, double wide, double high, double deep, double up, int ticks) {
		Entity e = EntityType.BLOCK_DISPLAY.create(level);
		CompoundTag tag = new CompoundTag();
		tag.put("block_state", NbtUtils.writeBlockState(state));
		CompoundTag shape = new CompoundTag();
		shape.put("translation", floats(-wide / 2, up, -deep / 2));
		shape.put("scale", floats(wide, high, deep));
		shape.put("left_rotation", floats(0, 0, 0, 1));
		shape.put("right_rotation", floats(0, 0, 0, 1));
		tag.put("transformation", shape);
		e.load(tag);
		e.setPos(at.x, at.y, at.z);
		Summons.track(e, ticks); // before it enters the world, or it would be taken for a stray
		level.addFreshEntity(e);
		return e;
	}

	private static ListTag floats(double... values) {
		ListTag list = new ListTag();
		for (double v : values) list.add(FloatTag.valueOf((float) v));
		return list;
	}

	public static int count(ServerPlayer owner) {
		int n = 0;
		for (Sentry s : STANDING) if (s.owner.equals(owner.getUUID())) n++;
		return n;
	}

	public static void tick(MinecraftServer server) {
		if (STANDING.isEmpty()) return;
		long now = Tasks.now();
		for (Iterator<Sentry> it = STANDING.iterator(); it.hasNext(); ) {
			Sentry s = it.next();
			ServerPlayer p = server.getPlayerList().getPlayer(s.owner);
			if (now >= s.until || p == null || p.level() != s.cast.level) {
				s.body.forEach(Summons::dismiss);
				it.remove();
				continue;
			}
			com.omnispell.costume.Tint.enter(p);
			long age = now - s.since;
			switch (s.kind) {
				case "turret" -> turret(s, p, age);
				case "totem" -> totem(s, p, age);
				default -> cloud(s, p, age);
			}
		}
	}

	private static LivingEntity target(Sentry s, ServerPlayer p, Vec3 from, double reach, boolean beneath) {
		LivingEntity best = null;
		double near = Double.MAX_VALUE;
		for (LivingEntity e : Targeting.around(p, beneath ? from.add(0, -5, 0) : from, reach + (beneath ? 4 : 0), false)) {
			if (!Deliveries.hostile(p, e)) continue;
			Vec3 at = e.getBoundingBox().getCenter();
			if (beneath && (at.y > from.y || at.subtract(from).multiply(1, 0, 1).length() > reach)) continue;
			if (s.cast.level.clip(new ClipContext(from, at, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p)).getType() != HitResult.Type.MISS) continue;
			double d = at.distanceToSqr(from);
			if (d < near) {
				near = d;
				best = e;
			}
		}
		return best;
	}

	private static void turret(Sentry s, ServerPlayer p, long age) {
		ServerLevel level = s.cast.level;
		Vec3 eye = s.at.add(0, 1.5, 0);
		int color = Conjuring.tintFor(s.cast.spell);
		if (age % 6 == 0) {
			double a = age * 0.15;
			level.sendParticles(com.omnispell.compat.Particles.dust(color, 1.0f), eye.x + Math.cos(a) * 0.7, eye.y, eye.z + Math.sin(a) * 0.7, 1, 0, 0, 0, 0);
		}
		if (age % 25 != 10) return;
		LivingEntity foe = target(s, p, eye, REACH, false);
		if (foe == null) return;
		ParticleOptions mote = Deliveries.mote(AttackForms.element(s.cast.spell));
		Fx.line(level, eye, foe.getBoundingBox().getCenter(), color, mote, 2);
		Fx.sound(level, eye, s.cast.spell.code.element, 0.5f);
		CombatEffects.strike(s.cast, foe, base(s.cast.spell) * 0.6, false);
	}

	private static void cloud(Sentry s, ServerPlayer p, long age) {
		ServerLevel level = s.cast.level;
		int color = Conjuring.tintFor(s.cast.spell);
		String element = AttackForms.element(s.cast.spell);
		if (age % 2 == 0) {
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, s.at.x, s.at.y + 0.3, s.at.z, 3, 1.3, 0.12, 1.3, 0.001);
			level.sendParticles(com.omnispell.compat.Particles.dust(color, 2.2f), s.at.x, s.at.y, s.at.z, 5, 1.4, 0.15, 1.4, 0);
			level.sendParticles(element.equals("ice") ? ParticleTypes.SNOWFLAKE : element.equals("fire") ? ParticleTypes.FALLING_LAVA : ParticleTypes.FALLING_WATER, s.at.x, s.at.y - 0.3, s.at.z, 2, 1.4, 0.05, 1.4, 0);
		}
		if (age % 20 != 10) return;
		LivingEntity foe = target(s, p, s.at.add(0, -0.4, 0), CLOUD, true);
		if (foe == null) return;
		if (element.equals("storm") || element.equals("water") || element.equals("wind")) Beams.bolt(level, s.at, foe.getBoundingBox().getCenter(), color);
		else Fx.line(level, s.at, foe.getBoundingBox().getCenter(), color, Deliveries.mote(element), 3);
		Fx.sound(level, foe.position(), s.cast.spell.code.element, 0.6f);
		CombatEffects.strike(s.cast, foe, base(s.cast.spell) * 0.6, false);
	}

	private static void totem(Sentry s, ServerPlayer p, long age) {
		if (age % 40 != 10) return;
		ServerLevel level = s.cast.level;
		Fx.ring(level, s.at.add(0, 0.2, 0), TOTEM, Conjuring.tintFor(s.cast.spell), null);
		level.playSound(null, s.at.x, s.at.y, s.at.z, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.8f, 1.1f);
		for (LivingEntity e : Targeting.around(p, s.at.add(0, 0.9, 0), TOTEM, true)) {
			if (e != p && !Defenses.ally(p, e)) continue;
			e.heal(mends(s.cast.spell));
			e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 60, 0, true, false, true));
		}
	}

	/** What it does, for the book. */
	public static String describe(Spell spell) {
		String many = spell.hasCharge("Sparsus") ? spell.hasCharge("Maxima") ? "three to five " : "two or three " : "";
		String stands = " for about " + Math.round(seconds(spell)) + " seconds";
		String hits = Mechanics.hearts(base(spell) * 0.6);
		return switch (of(spell)) {
			case "turret" -> (many.isEmpty() ? "A turret stands" : cap(many) + "turrets stand") + " where you look" + stands + ", shooting the nearest hostile creature within " + REACH + " blocks for about " + hits + " a shot.";
			case "stormcloud" -> (many.isEmpty() ? "A stormcloud hangs" : cap(many) + "stormclouds hang") + " over where you look" + stands + ", striking a hostile creature beneath it every second for about " + hits + ".";
			default -> (many.isEmpty() ? "A totem stands" : cap(many) + "totems stand") + " where you look" + stands + ": within " + TOTEM + " blocks of it, you and your friends take softer blows and mend a little every two seconds.";
		};
	}

	private static String cap(String s) {
		return Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	public static void clear() {
		for (Sentry s : STANDING) s.body.forEach(Summons::dismiss);
		STANDING.clear();
	}
}
