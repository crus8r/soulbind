package com.omnispell.client.costume;

import com.omnispell.item.OmniItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;

/** The Nightborn Blade weeps as crying obsidian does: now and then a tear falls from somewhere along it. */
public final class BladeDrip {
	private BladeDrip() {
	}

	/** One tear in so many ticks, on average. */
	private static final int EVERY = 4;

	public static void tick(Minecraft client) {
		if (client.level == null || client.isPaused()) return;
		for (AbstractClientPlayer player : client.level.players()) {
			if (player.getRandom().nextInt(EVERY) != 0 || player.isInvisible() || player.isSpectator() || player.isSleeping()) continue;
			if (!HeldBlade.shown(player, player.getMainHandItem(), ItemDisplayContext.THIRD_PERSON_RIGHT_HAND).is(OmniItems.NIGHTBORN_BLADE)) continue;
			boolean own = player == client.player && client.options.getCameraType().isFirstPerson();
			Vec3 at = along(player, own, player.getRandom().nextDouble());
			client.level.addParticle(ParticleTypes.FALLING_OBSIDIAN_TEAR, at.x, at.y, at.z, 0, 0, 0);
		}
	}

	/** A point on the blade, from the guard (0) to the tip (1): where it stands in the holder's own view, or in the hand others see. */
	private static Vec3 along(AbstractClientPlayer player, boolean own, double share) {
		double side = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
		if (own) {
			Vec3 look = player.getLookAngle(), right = Vec3.directionFromRotation(0, player.getYRot() + 90), up = right.cross(look);
			// The hand is drawn with a view of its own, 70 degrees wide: placed to match on screen whatever the player's is.
			double wide = Math.tan(Math.toRadians(Minecraft.getInstance().options.fov().get() / 2.0)) / Math.tan(Math.toRadians(35));
			return player.getEyePosition().add(look.scale(0.9)).add(right.scale(side * wide * (0.64 + 0.2 * share))).add(up.scale(wide * (-0.42 + 0.5 * share)));
		}
		Vec3 ahead = Vec3.directionFromRotation(0, player.yBodyRot), right = Vec3.directionFromRotation(0, player.yBodyRot + 90);
		double low = player.isCrouching() ? 0.2 : 0;
		return player.position().add(right.scale(side * 0.38)).add(ahead.scale(0.45 + 0.95 * share)).add(0, 0.72 - low + 0.28 * share, 0);
	}
}
