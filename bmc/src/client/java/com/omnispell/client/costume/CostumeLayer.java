package com.omnispell.client.costume;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.omnispell.Omnispell;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import com.omnispell.costume.Costumes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;

/**
 * Draws a costume's 3D pieces on a player: hair, crown, plates, scarf and the rest follow each body part as it moves,
 * and the cape swings like a vanilla cape (the vanilla one is hidden while a costume is worn).
 */
public final class CostumeLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
	static final ResourceLocation WHITE = Omnispell.id("textures/entity/costume_white.png");

	public CostumeLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
		super(parent);
	}

	public static void register() {
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (renderer instanceof PlayerRenderer player) helper.register(new CostumeLayer(player));
		});
		CostumeState.registerRendering();
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
			float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
		if (player.isInvisible()) return;
		String name = CostumeState.worn(player);
		if (name == null) return;
		CostumeModels.Model costume = CostumeModels.get(name);
		PlayerModel<AbstractClientPlayer> model = getParentModel();
		VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
		int overlay = LivingEntityRenderer.getOverlayCoords(player, 0f);
		int off = CostumeState.off(player);
		boolean head = (off & Costumes.HEAD) == 0, chest = (off & Costumes.CHEST) == 0, legs = (off & Costumes.LEGS) == 0;
		if (!head || !chest || !legs) {
			// The parts left off, hidden while the costume's skin was drawn: the same outfit pressed flat, for armor to sit on.
			VertexConsumer skin = buffers.getBuffer(RenderType.entityTranslucent(CostumeState.flat(name, (off & Costumes.HAIR) == 0)));
			if (!head) flat(pose, skin, light, overlay, model.head, model.hat);
			if (!chest) {
				flat(pose, skin, light, overlay, model.body, model.jacket);
				flat(pose, skin, light, overlay, model.rightArm, model.rightSleeve);
				flat(pose, skin, light, overlay, model.leftArm, model.leftSleeve);
			}
			if (!legs) {
				flat(pose, skin, light, overlay, model.rightLeg, model.rightPants);
				flat(pose, skin, light, overlay, model.leftLeg, model.leftPants);
			}
			out = buffers.getBuffer(RenderType.entityCutoutNoCull(WHITE));
		}
		if ((off & Costumes.HAIR) == 0) bone(pose, out, light, overlay, model.head, costume.bone("hair"));
		if (head) bone(pose, out, light, overlay, model.head, costume.bone("head"));
		if (chest) {
			bone(pose, out, light, overlay, model.body, costume.bone("body"));
			bone(pose, out, light, overlay, model.rightArm, costume.bone("right_arm"));
			bone(pose, out, light, overlay, model.leftArm, costume.bone("left_arm"));
		}
		if (legs) {
			bone(pose, out, light, overlay, model.rightLeg, costume.bone("right_leg"));
			bone(pose, out, light, overlay, model.leftLeg, costume.bone("left_leg"));
		}
		CostumeModels.Bone cape = costume.bone("cape");
		if (cape != null && cape.size() > 0 && !(player.getItemBySlot(EquipmentSlot.CHEST).getItem() instanceof net.minecraft.world.item.ElytraItem)) {
			pose.pushPose();
			capePose(pose, player, partialTick);
			boxes(pose, out, light, overlay, cape);
			pose.popPose();
		}
	}

	/** Draws a part the costume's skin left out, and its outer layer, from the flat outfit. */
	private static void flat(PoseStack pose, VertexConsumer skin, int light, int overlay, ModelPart part, ModelPart outer) {
		part.visible = true;
		part.render(pose, skin, light, overlay);
		outer.copyFrom(part);
		outer.visible = true;
		outer.render(pose, skin, light, overlay);
	}

	private static void bone(PoseStack pose, VertexConsumer out, int light, int overlay, ModelPart part, CostumeModels.Bone bone) {
		if (bone == null || bone.size() == 0 || !part.visible) return;
		pose.pushPose();
		part.translateAndRotate(pose);
		boxes(pose, out, light, overlay, bone);
		pose.popPose();
	}

	/** The vanilla cape's swing (CapeLayer): it trails behind as you move, lifts as you fall, and sways as you walk. */
	private static void capePose(PoseStack pose, AbstractClientPlayer player, float partialTick) {
		pose.translate(0f, 0f, 0.125f);
		double dx = Mth.lerp(partialTick, player.xCloakO, player.xCloak) - Mth.lerp(partialTick, player.xo, player.getX());
		double dy = Mth.lerp(partialTick, player.yCloakO, player.yCloak) - Mth.lerp(partialTick, player.yo, player.getY());
		double dz = Mth.lerp(partialTick, player.zCloakO, player.zCloak) - Mth.lerp(partialTick, player.zo, player.getZ());
		float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
		double sin = Mth.sin(bodyYaw * Mth.DEG_TO_RAD);
		double cos = -Mth.cos(bodyYaw * Mth.DEG_TO_RAD);
		float lift = Mth.clamp((float) dy * 10f, -6f, 32f);
		float trail = Mth.clamp((float) (dx * sin + dz * cos) * 100f, 0f, 150f);
		float sway = Mth.clamp((float) (dx * cos - dz * sin) * 100f, -20f, 20f);
		float bob = Mth.lerp(partialTick, player.oBob, player.bob);
		lift += Mth.sin(Mth.lerp(partialTick, player.walkDistO, player.walkDist) * 6f) * 32f * bob;
		if (player.isCrouching()) lift += 25f;
		pose.mulPose(Axis.XP.rotationDegrees(6f + trail / 2f + lift));
		pose.mulPose(Axis.ZP.rotationDegrees(sway / 2f));
		pose.mulPose(Axis.YP.rotationDegrees(180f - sway / 2f));
		if (player.isCrouching()) pose.translate(0f, 1.85f / 16f, 1.4f / 16f);
	}

	static void boxes(PoseStack pose, VertexConsumer out, int light, int overlay, CostumeModels.Bone bone) {
		PoseStack.Pose p = pose.last();
		byte[] dirs = bone.dirs();
		float[] b = bone.boxes();
		int[] colors = bone.colors();
		for (int i = 0; i < colors.length; i++) {
			float x0 = b[i * 6], y0 = b[i * 6 + 1], z0 = b[i * 6 + 2];
			float x1 = b[i * 6 + 3], y1 = b[i * 6 + 4], z1 = b[i * 6 + 5];
			int c = colors[i];
			switch (dirs[i]) {
				case 0 -> quad(out, p, c, light, overlay, 0, 0, -1, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0);
				case 1 -> quad(out, p, c, light, overlay, 0, 0, 1, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1);
				case 2 -> quad(out, p, c, light, overlay, -1, 0, 0, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1);
				case 3 -> quad(out, p, c, light, overlay, 1, 0, 0, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0);
				case 4 -> quad(out, p, c, light, overlay, 0, -1, 0, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0);
				default -> quad(out, p, c, light, overlay, 0, 1, 0, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1);
			}
		}
	}

	private static void quad(VertexConsumer out, PoseStack.Pose p, int color, int light, int overlay, float nx, float ny, float nz,
			float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
		vertex(out, p, color, light, overlay, nx, ny, nz, ax, ay, az, 0f, 0f);
		vertex(out, p, color, light, overlay, nx, ny, nz, bx, by, bz, 1f, 0f);
		vertex(out, p, color, light, overlay, nx, ny, nz, cx, cy, cz, 1f, 1f);
		vertex(out, p, color, light, overlay, nx, ny, nz, dx, dy, dz, 0f, 1f);
	}

	private static void vertex(VertexConsumer out, PoseStack.Pose p, int color, int light, int overlay, float nx, float ny, float nz, float x, float y, float z, float u, float v) {
		out.addVertex(p, x, y, z).setColor(color).setUv(u, v).setOverlay(overlay).setLight(light).setNormal(p, nx, ny, nz);
	}
}
