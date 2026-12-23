package com.omnispell.costume;

import com.omnispell.net.OmniNet;
import com.omnispell.player.Mana;
import com.omnispell.player.ManaPool;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Savior's leap: a high arc to a creature or player he can see, landing softly beside them, for a little Phase mana.
 * The aim is loose for creatures and looser for players, who may also be twice as far off; for either it is half as
 * loose in the far half of the reach. With no one there he leaps the way he faces.
 *
 * <p>The server picks who, finds the landing and takes the mana; his own game then flies the arc it is sent
 * (client {@code LeapMotion}), as an owl's glide is flown.
 */
public final class Leap {
	private Leap() {
	}

	/** Phase mana for one leap: a plain full reserve holds ten. */
	public static final double COST = 0.5;
	public static final double REACH = 48, PLAYER_REACH = 96;
	/** How far he leaps the way he faces. */
	public static final double AHEAD = 32;
	/** How far off the crosshair, in degrees, the edge of a target may be. */
	public static final double AIM = 15, PLAYER_AIM = 30;
	private static final double NEAR = 2.5;
	/** How far above the spot he looks at a ledge may be, and how far below him the ground, for a leap ahead. */
	private static final int LEDGE = 4, DROP = 40;
	/** The longest a leap and its soft landing may last, in ticks. */
	public static final int LONGEST = 400;
	/** Who is in the air from a leap, and the tick they left the ground. */
	private static final Map<UUID, Integer> LEAPING = new HashMap<>();

	public static boolean can(Player player) {
		Costumes.Character c = Costumes.characterOf(player);
		return c != null && c.leap();
	}

	public static boolean leaping(Player player) {
		return LEAPING.containsKey(player.getUUID());
	}

	/** The key was pressed. */
	public static void use(ServerPlayer player) {
		if (!can(player) || leaping(player) || !player.isAlive() || player.isSpectator() || player.isPassenger() || player.isSleeping()
				|| player.isFallFlying() || OwlForm.is(player)) return;
		if (!player.onGround() && !player.isInWater() && !player.onClimbable()) return;
		LivingEntity target = target(player);
		Vec3 to = target == null ? null : landing(player, target);
		double height = to == null ? -1 : arc(player, to);
		if (height < 0) {
			target = null;
			for (Vec3 spot : ahead(player)) {
				height = arc(player, spot);
				if (height < 0) continue;
				to = spot;
				break;
			}
		}
		if (height < 0) {
			player.omni$sendOverlayMessage(Component.literal("No clear way to leap there."));
			return;
		}
		if (!player.isCreative()) {
			if (Mana.available(player, ManaPool.PHASE) < COST) {
				player.omni$sendOverlayMessage(Component.literal("Out of Phase mana."));
				return;
			}
			Mana.spend(player, ManaPool.PHASE, COST);
		}
		LEAPING.put(player.getUUID(), player.tickCount);
		ServerPlayNetworking.send(player, new OmniNet.LeapTo(target == null ? -1 : target.getId(), to.x, to.y, to.z, height));
		ServerLevel level = player.serverLevel();
		level.playSound(null, player.blockPosition(), SoundEvents.GOAT_LONG_JUMP, SoundSource.PLAYERS, 1.0f, 0.9f);
		puff(player);
	}

	/** The one nearest his crosshair among those in reach and in plain sight. */
	public static LivingEntity target(ServerPlayer player) {
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
		LivingEntity best = null;
		double least = Double.MAX_VALUE;
		for (LivingEntity e : player.serverLevel().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(PLAYER_REACH))) {
			if (e == player || !e.isAlive() || e.isSpectator() || e instanceof ArmorStand || e.isInvisibleTo(player)) continue;
			boolean friend = e instanceof Player;
			double reach = friend ? PLAYER_REACH : REACH, aim = friend ? PLAYER_AIM : AIM;
			Vec3 to = e.getBoundingBox().getCenter().subtract(eye);
			double far = to.length();
			if (far > reach || player.distanceTo(e) - e.getBbWidth() / 2 < NEAR) continue;
			double angle = Math.toDegrees(Math.acos(Mth.clamp(to.normalize().dot(look), -1, 1)));
			double size = Math.toDegrees(Math.atan(Math.max(e.getBbWidth(), e.getBbHeight()) / 2 / far));
			double miss = Math.max(0, angle - size);
			if (miss > (far > reach / 2 ? aim / 2 : aim)) continue;
			double score = miss / aim + 0.3 * far / reach - (friend ? 0.3 : 0);
			if (score < least && seen(player, eye, e)) {
				least = score;
				best = e;
			}
		}
		return best;
	}

	private static boolean seen(ServerPlayer player, Vec3 eye, LivingEntity e) {
		Vec3[] points = {e.getEyePosition(), e.getBoundingBox().getCenter(), e.position().add(0, 0.2, 0)};
		for (Vec3 p : points) {
			if (player.level().clip(new ClipContext(eye, p, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player)).getType() == HitResult.Type.MISS) return true;
		}
		return false;
	}

	/** Where to come down: firm ground beside the target, on his side of them if there is room; null if nowhere is safe. */
	private static Vec3 landing(ServerPlayer player, LivingEntity target) {
		ServerLevel level = player.serverLevel();
		Vec3 back = player.position().subtract(target.position()).multiply(1, 0, 1);
		back = back.lengthSqr() < 0.01 ? new Vec3(1, 0, 0) : back.normalize();
		double gap = target.getBbWidth() / 2 + player.getBbWidth() / 2 + 0.9;
		Vec3 air = null;
		for (int turn : new int[]{0, 45, -45, 90, -90, 135, -135, 180}) {
			Vec3 at = target.position().add(back.yRot((float) Math.toRadians(turn)).scale(gap));
			// Down from the target's height; one in the air (a phantom, a ghast) may be far above the ground.
			Vec3 ground = ground(player, at.add(0, 1.6, 0));
			if (ground == null) continue;
			if (target.getY() - ground.y > 5) {
				if (air == null && level.noCollision(player, boxAt(player, at))) air = at; // beside them in the air, then softly down
			} else if (level.noCollision(player, boxAt(player, ground))) {
				return ground;
			}
		}
		return air;
	}

	/** The safe ground straight below a point, or null: the void, the inside of a wall, lava or fire. */
	private static Vec3 ground(ServerPlayer player, Vec3 from) {
		ServerLevel level = player.serverLevel();
		BlockHitResult hit = level.clip(new ClipContext(from, new Vec3(from.x, level.getMinBuildHeight() - 1, from.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player));
		if (hit.getType() == HitResult.Type.MISS || hit.isInside()) return null;
		BlockPos below = hit.getBlockPos();
		if (level.getFluidState(below).is(FluidTags.LAVA) || level.getBlockState(below).is(net.minecraft.tags.BlockTags.FIRE)
				|| level.getBlockState(BlockPos.containing(hit.getLocation().add(0, 0.1, 0))).is(net.minecraft.tags.BlockTags.FIRE)) return null;
		return hit.getLocation().add(0, 0.02, 0);
	}

	/** Where he may come down the way he faces, best first: the spot he looks at, the ledge above it, then nearer ground. */
	private static List<Vec3> ahead(ServerPlayer player) {
		Vec3 eye = player.getEyePosition(), look = player.getLookAngle(), flat = Vec3.directionFromRotation(0, player.getYRot());
		BlockHitResult hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(AHEAD)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		List<Vec3> from = new ArrayList<>();
		if (hit.getType() != HitResult.Type.MISS) {
			Vec3 face = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
			if (hit.getDirection().getAxis().isHorizontal()) {
				for (int up = 1; up <= LEDGE; up++) from.add(hit.getLocation().subtract(face.scale(0.5)).add(0, up, 0));
			}
			from.add(hit.getLocation().add(face.scale(0.5)));
		}
		Vec3 end = hit.getLocation().subtract(look.scale(0.5));
		for (double share : new double[]{1, 0.8, 0.6, 0.4, 0.25}) from.add(eye.lerp(end, share));
		for (double far : new double[]{12, 8, 5}) from.add(eye.add(flat.scale(far)));
		List<Vec3> out = new ArrayList<>();
		for (Vec3 f : from) {
			Vec3 ground = ground(player, f);
			if (ground == null || player.getY() - ground.y > DROP || ground.distanceTo(player.position()) < NEAR) continue;
			if (player.serverLevel().noCollision(player, boxAt(player, ground))) out.add(ground);
		}
		return out;
	}

	private static AABB boxAt(Player player, Vec3 at) {
		return player.getBoundingBox().move(at.subtract(player.position()));
	}

	/** The height of an arc that clears what lies between, or -1 if none does. */
	private static double arc(ServerPlayer player, Vec3 to) {
		Vec3 from = player.position();
		double plain = Mth.clamp(from.distanceTo(to) * 0.18, 1.2, 8);
		int steps = Math.max(24, (int) from.distanceTo(to));
		for (double height : new double[]{plain, plain * 0.6, plain * 1.6, 0.4, 0.1}) {
			boolean clear = true;
			for (int i = 1; i < steps && clear; i++) {
				clear = player.serverLevel().noCollision(player, boxAt(player, along(from, to, height, i / (double) steps)).deflate(0.1));
			}
			if (clear) return height;
		}
		return -1;
	}

	/** The point a share of the way along the arc. */
	public static Vec3 along(Vec3 from, Vec3 to, double height, double share) {
		return from.lerp(to, share).add(0, 4 * height * share * (1 - share), 0);
	}

	/** Every tick, for every player: no fall hurts him until he has landed. */
	public static void tick(ServerPlayer player) {
		Integer since = LEAPING.get(player.getUUID());
		if (since == null) return;
		player.resetFallDistance();
		int age = player.tickCount - since;
		boolean down = age > 5 && (player.onGround() || player.isInWater() || player.isPassenger());
		if (!down && player.isAlive() && age >= 0 && age <= LONGEST) return;
		LEAPING.remove(player.getUUID());
		if (down && player.onGround()) {
			puff(player);
			player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.WOOL_FALL, SoundSource.PLAYERS, 0.8f, 0.8f);
		}
	}

	private static void puff(ServerPlayer player) {
		player.serverLevel().sendParticles(ParticleTypes.POOF, player.getX(), player.getY() + 0.1, player.getZ(), 10, 0.3, 0.05, 0.3, 0.03);
	}

	public static void forget(ServerPlayer player) {
		LEAPING.remove(player.getUUID());
	}
}
