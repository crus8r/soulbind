package com.omnispell.client.costume;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.WeakHashMap;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;

/**
 * Draws a player in the owl's shape (see OwlForm): the owl made by bmc/tools/costumes/owl.py, in four pieces. The body
 * faces where the player's does and leans into its flight; the head turns with their gaze; the wings lie folded on the
 * ground, lie spread in a glide and beat as it climbs.
 */
public final class OwlRenderer {
	private OwlRenderer() {
	}

	private static final float PX = 1f / 16f;
	/** Where each piece turns about, in pixels (y down, the feet at 0): the same numbers as owl.py's PIVOTS. */
	private static final float HEAD_Y = -8f, WING_X = 3f, WING_Y = -8f;
	/** How big the owl is drawn: about nine tenths of a block tall. */
	private static final float SIZE = 0.95f;

	/** Per player: how far into the air (0..1), how far into a forward lean (0..1), how hard the wings beat (0..1), and when that was last worked out. */
	private static final WeakHashMap<AbstractClientPlayer, float[]> EASED = new WeakHashMap<>();

	public static void render(AbstractClientPlayer player, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
		CostumeModels.Model owl = CostumeModels.get("owl");
		float age = player.tickCount + partialTick;
		boolean airborne = !player.onGround() && !player.isPassenger();
		double dx = player.getX() - player.xo, dz = player.getZ() - player.zo;
		float speed = (float) Math.sqrt(dx * dx + dz * dz);
		float[] eased = EASED.computeIfAbsent(player, p -> new float[]{airborne ? 1f : 0f, 0f, age, 0f});
		float step = 1f - (float) Math.pow(0.7, Mth.clamp(age - eased[2], 0f, 5f));
		eased[2] = age;
		eased[0] += ((airborne ? 1f : 0f) - eased[0]) * step;
		eased[1] += ((airborne ? Mth.clamp(speed * 5f, 0f, 1f) : 0f) - eased[1]) * step;
		eased[3] += ((airborne && player.getY() - player.yo > 0.02 ? 1f : 0f) - eased[3]) * step;
		float air = eased[0], lean = eased[1];

		float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
		float headYaw = Mth.wrapDegrees(Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot) - bodyYaw);
		float headPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
		float beat = Mth.sin(age * 0.8f) * eased[3] + 0.08f * Mth.sin(age * 0.15f);

		VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(CostumeLayer.WHITE));
		int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
		pose.pushPose();
		pose.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
		pose.scale(-SIZE, -SIZE, SIZE); // the model's own space: y down, -z the front, like the game's models
		pose.translate(0f, -air * (0.02f + 0.02f * beat), 0f); // it rides its wingbeats
		// leaning into flight, about the middle of the body
		pose.translate(0f, -6f * PX, 0f);
		pose.mulPose(Axis.XP.rotationDegrees(lean * 50f));
		pose.translate(0f, 6f * PX, 0f);

		piece(pose, out, light, overlay, owl.bone("owl_body"));

		pose.pushPose();
		pose.translate(0f, HEAD_Y * PX, 0f);
		pose.mulPose(new Quaternionf().rotationZYX(0f, Mth.clamp(headYaw, -100f, 100f) * Mth.DEG_TO_RAD, (Mth.clamp(headPitch, -60f, 60f) - lean * 50f) * Mth.DEG_TO_RAD));
		piece(pose, out, light, overlay, owl.bone("owl_head"));
		pose.popPose();

		// folded they hang at the sides; in the air they reach straight out and beat up and down
		float spread = air * (88f + 34f * beat);
		for (int side = -1; side <= 1; side += 2) {
			pose.pushPose();
			pose.translate(side * WING_X * PX, WING_Y * PX, 0f);
			pose.mulPose(Axis.ZP.rotationDegrees(-side * spread));
			pose.mulPose(Axis.YP.rotationDegrees(side * air * 24f)); // tipped a little, so the breadth of the wing shows
			piece(pose, out, light, overlay, owl.bone(side < 0 ? "wing_right" : "wing_left"));
			pose.popPose();
		}
		pose.popPose();
	}

	private static void piece(PoseStack pose, VertexConsumer out, int light, int overlay, CostumeModels.Bone bone) {
		if (bone != null && bone.size() > 0) CostumeLayer.boxes(pose, out, light, overlay, bone);
	}
}
