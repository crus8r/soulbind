package com.omnispell.client;

import com.omnispell.costume.Leap;
import com.omnispell.net.OmniNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/** Flies the leap the server granted: along the arc, following a target that moves, then softly down. */
public final class LeapMotion {
	private LeapMotion() {
	}

	/** The slowest and fastest he sinks once the arc is done, in blocks a tick. */
	private static final double SINK = -0.15;
	private static final double FOLLOW = 8;

	private static LocalPlayer flyer; // the player this leap belongs to: a new one (a death, a new world) ends it
	private static Entity target;
	private static Vec3 from, to, targetFrom, last;
	private static double height;
	private static int age, length, stuck;
	private static boolean settling;
	private static long usedAt = -1000;

	public static void start(Minecraft client, OmniNet.LeapTo leap) {
		if (client.player == null) return;
		flyer = client.player;
		from = last = flyer.position();
		to = new Vec3(leap.x(), leap.y(), leap.z());
		target = flyer.level().getEntity(leap.entityId());
		targetFrom = target == null ? null : target.position();
		height = leap.height();
		length = Mth.clamp((int) Math.round(8 + from.distanceTo(to) * 0.55), 10, 44);
		age = stuck = 0;
		settling = false;
		usedAt = ClientState.clientTick;
		step();
	}

	/** Whether to show the Phase reserve: a leap has just drawn on it. */
	public static boolean recent() {
		return ClientState.clientTick >= usedAt && ClientState.clientTick - usedAt < 60;
	}

	/** After each of the player's own ticks: sets the speed that carries them through the next. */
	public static void tick(Minecraft client) {
		if (flyer == null || client.isPaused()) return;
		if (client.player != flyer || !flyer.isAlive() || flyer.isPassenger() || flyer.isSpectator() || flyer.getAbilities().flying || flyer.isInLava() || age > Leap.LONGEST) {
			flyer = null;
			return;
		}
		if (settling) {
			age++;
			if (flyer.onGround() || flyer.isInWater()) {
				flyer = null;
				return;
			}
			Vec3 v = flyer.getDeltaMovement();
			flyer.setDeltaMovement(v.x, Math.max(v.y, SINK), v.z);
			return;
		}
		// Something is in the way after all: let him down where he is.
		stuck = age > 1 && flyer.position().distanceTo(last) < 0.05 ? stuck + 1 : 0;
		last = flyer.position();
		if (age >= length || stuck >= 3) {
			settling = true;
			Vec3 v = flyer.getDeltaMovement();
			flyer.setDeltaMovement(v.x * 0.2, Math.max(Math.min(v.y, 0), SINK), v.z * 0.2);
			return;
		}
		step();
	}

	private static void step() {
		age++;
		double left = 1 - age / (double) length;
		Vec3 end = to;
		if (target != null && target.isAlive()) {
			Vec3 moved = target.position().subtract(targetFrom).multiply(1, 0, 1);
			end = to.add(moved.length() > FOLLOW ? moved.normalize().scale(FOLLOW) : moved);
		}
		// Quick off the ground, slow at the end.
		flyer.setDeltaMovement(Leap.along(from, end, height, 1 - Math.pow(left, 1.6)).subtract(flyer.position()));
	}
}
