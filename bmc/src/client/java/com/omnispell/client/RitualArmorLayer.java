package com.omnispell.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.Omnispell;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Armor of light from a defense ritual: a see-through shell of netherite, gold, diamond, iron or a wizard's colour,
 * drawn just outside whatever its wearer already has on, glowing faintly and breathing slowly while it lasts.
 */
public final class RitualArmorLayer extends RenderLayer<LivingEntity, HumanoidModel<LivingEntity>> {
	private static final ModelLayerLocation OUTER = new ModelLayerLocation(Omnispell.id("ritual_armor"), "outer");
	private static final ModelLayerLocation INNER = new ModelLayerLocation(Omnispell.id("ritual_armor"), "inner");
	private static HumanoidModel<LivingEntity> shell, greaves;
	private static final int FULL_BRIGHT = 0xF000F0;

	/** What a wearer has on: its look, its colour, and the game time it fades at. */
	public record Worn(String look, int color, long until) {
	}

	public static final Map<Integer, Worn> WORN = new HashMap<>();

	public RitualArmorLayer(RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>> parent) {
		super(parent);
	}

	public static void register() {
		EntityModelLayerRegistry.registerModelLayer(OUTER, () -> LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(1.25f), 0f), 64, 32));
		EntityModelLayerRegistry.registerModelLayer(INNER, () -> LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(0.75f), 0f), 64, 32));
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (shell == null) {
				shell = new HumanoidModel<>(context.bakeLayer(OUTER));
				greaves = new HumanoidModel<>(context.bakeLayer(INNER));
				greaves.head.visible = false;
				greaves.hat.visible = false;
				greaves.leftArm.visible = false;
				greaves.rightArm.visible = false;
			}
			if (renderer.getModel() instanceof HumanoidModel<?>) {
				@SuppressWarnings({"unchecked", "rawtypes"})
				RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>> parent = (RenderLayerParent) renderer;
				helper.register(new RitualArmorLayer(parent));
			}
		});
	}

	public static void put(int entityId, String look, int color, int ticks) {
		if (ticks <= 0 || "none".equals(look)) {
			WORN.remove(entityId);
			return;
		}
		var level = net.minecraft.client.Minecraft.getInstance().level;
		long now = level == null ? 0 : level.getGameTime();
		WORN.put(entityId, new Worn(look, color, now + ticks));
	}

	/** The armor an entity wears now, if any; forgets it once it has faded. */
	public static Worn worn(int entityId) {
		Worn w = WORN.get(entityId);
		if (w != null) {
			var level = net.minecraft.client.Minecraft.getInstance().level;
			if (level != null && level.getGameTime() > w.until) {
				WORN.remove(entityId);
				return null;
			}
		}
		return w;
	}

	private static String texture(String look) {
		return switch (look) {
			case "netherite", "gold", "diamond", "iron" -> look;
			default -> "leather";
		};
	}

	private void draw(HumanoidModel<LivingEntity> model, RenderType type, PoseStack pose, MultiBufferSource buffers, int light, int overlay, int color) {
		getParentModel().copyPropertiesTo(model);
		model.renderToBuffer(pose, buffers.getBuffer(type), light, overlay, color);
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
		Worn w = worn(entity.getId());
		if (w == null || shell == null || entity.isInvisible()) return;
		int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
		if (w.look().startsWith("mantle:")) { // a mantle: solid armor of a block's stuff, lit like the world around it
			String stuff = w.look().substring(7);
			ResourceLocation body = Omnispell.id("textures/entity/mantle/" + stuff + ".png");
			ResourceLocation legs = Omnispell.id("textures/entity/mantle/" + stuff + "_legs.png");
			draw(shell, RenderType.armorCutoutNoCull(body), pose, buffers, light, overlay, 0xFFFFFFFF);
			draw(greaves, RenderType.armorCutoutNoCull(legs), pose, buffers, light, overlay, 0xFFFFFFFF);
			return;
		}
		String tex = texture(w.look());
		ResourceLocation outer = ResourceLocation.withDefaultNamespace("textures/models/armor/" + tex + "_layer_1.png");
		ResourceLocation inner = ResourceLocation.withDefaultNamespace("textures/models/armor/" + tex + "_layer_2.png");
		// half seen through, breathing between faint and bright
		double pulse = 0.5 + 0.5 * Math.sin(ageInTicks * 0.1);
		int alpha = (int) Math.round(255 * (0.35 + 0.25 * pulse));
		int rgb = tex.equals("leather") ? (w.color() & 0xFFFFFF) : 0xFFFFFF;
		int color = alpha << 24 | rgb;
		draw(shell, RenderType.entityTranslucentEmissive(outer), pose, buffers, FULL_BRIGHT, overlay, color);
		draw(greaves, RenderType.entityTranslucentEmissive(inner), pose, buffers, FULL_BRIGHT, overlay, color);
	}
}
