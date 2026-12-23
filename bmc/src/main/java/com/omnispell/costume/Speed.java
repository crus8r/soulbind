package com.omnispell.costume;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * A fast character (Snapshot, Exodus) sprints several times as fast as anyone else, tires from it far more slowly, and
 * jumps a little higher (Exodus, mid-sprint, three blocks). Their sprint leaves a thin trail of dust in their colours.
 */
public final class Speed {
	private Speed() {
	}

	private static final ResourceLocation SPRINT = ResourceLocation.fromNamespaceAndPath("omnispell", "character_sprint");
	private static final ResourceLocation JUMP = ResourceLocation.fromNamespaceAndPath("omnispell", "character_jump");
	private static final ResourceLocation FALL = ResourceLocation.fromNamespaceAndPath("omnispell", "character_fall");
	/** How much of a sprint's hunger a fast character pays: the sprint lasts twice as long and goes eight times as far. */
	private static final float TIRING = 0.125f;

	public static void tick(ServerPlayer player) {
		Costumes.Character c = Costumes.characterOf(player);
		boolean fast = c != null && c.sprint() > 1 && !OwlForm.is(player);
		boolean sprinting = fast && player.isSprinting() && !player.isPassenger();
		set(player.getAttribute(Attributes.MOVEMENT_SPEED), SPRINT, sprinting ? c.sprint() - 1 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		set(player.getAttribute(Attributes.JUMP_STRENGTH), JUMP, c == null || OwlForm.is(player) ? 0 : sprinting ? Math.max(c.jump(), c.runJump()) : c.jump(), AttributeModifier.Operation.ADD_VALUE);
		// so that landing from their own jump never hurts
		set(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), FALL, c != null && c.runJump() > 0 ? 2 : 0, AttributeModifier.Operation.ADD_VALUE);
		if (sprinting && c.colours() != null && player.onGround() && player.getDeltaMovement().horizontalDistanceSqr() > 1.0e-4) {
			int colour = c.colours()[player.tickCount % c.colours().length];
			player.serverLevel().sendParticles(new DustParticleOptions(Vec3.fromRGB24(colour).toVector3f(), 1.1f),
					player.getX(), player.getY() + 0.25, player.getZ(), 2, 0.15, 0.1, 0.15, 0);
		}
	}

	private static void set(AttributeInstance attribute, ResourceLocation id, double amount, AttributeModifier.Operation operation) {
		if (attribute == null) return;
		AttributeModifier now = attribute.getModifier(id);
		if (amount <= 0) {
			if (now != null) attribute.removeModifier(id);
			return;
		}
		if (now != null && now.amount() == amount) return;
		if (now != null) attribute.removeModifier(id);
		attribute.addTransientModifier(new AttributeModifier(id, amount, operation));
	}

	/** The hunger a movement costs: a fast character's sprint costs a fraction of it. */
	public static float tiring(Player player, float exhaustion) {
		if (!player.isSprinting()) return exhaustion;
		Costumes.Character c = Costumes.characterOf(player);
		return c != null && c.sprint() > 1 ? exhaustion * TIRING : exhaustion;
	}

	/** How far a sprint may widen the view: a fast character's is held to a strong sprint's, not four times it. */
	public static float view(Player player, float modifier) {
		Costumes.Character c = Costumes.characterOf(player);
		return c != null && c.sprint() > 1 ? Math.min(modifier, 1.35f) : modifier;
	}
}
