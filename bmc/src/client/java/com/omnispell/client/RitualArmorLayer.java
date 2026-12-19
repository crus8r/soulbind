package com.omnispell.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.Omnispell;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;

/**
 * Armor of light from a defense ritual: a see-through shell of netherite, gold, diamond, iron or a wizard's colour,
 * drawn just outside whatever its wearer already has on, glowing faintly and breathing slowly while it lasts.
 */
public final class RitualArmorLayer extends RenderLayer<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> {
	private static final ModelLayerLocation OUTER = new ModelLayerLocation(Omnispell.id("ritual_armor"), "outer");
	private static final ModelLayerLocation INNER = new ModelLayerLocation(Omnispell.id("ritual_armor"), "inner");
	private static HumanoidModel<HumanoidRenderState> shell, greaves;
	private static final int FULL_BRIGHT = 0xF000F0;

	/** What a wearer has on: its look, its colour, and the game time it fades at. */
	public record Worn(String look, int color, long until) {
	}

	public static final Map<Integer, Worn> WORN = new HashMap<>();
	public static final Map<Object, Worn> STATES = new java.util.WeakHashMap<>();

	public RitualArmorLayer(RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> parent) {
		super(parent);
	}

	public static void register() {
		ModelLayerRegistry.registerModelLayer(OUTER, () -> LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(1.25f), 0f), 64, 32));
		ModelLayerRegistry.registerModelLayer(INNER, () -> LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(0.75f), 0f), 64, 32));
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (shell == null) {
				shell = new HumanoidModel<>(context.bakeLayer(OUTER));
				greaves = new HumanoidModel<>(context.bakeLayer(INNER));
				greaves.head.visible = false;
				greaves.hat.visible = false;
				greaves.leftArm.visible = false;
				greaves.rightArm.visible = false;
			}
			if (renderer instanceof LivingEntityRenderer<?, ?, ?> living && living.getModel() instanceof HumanoidModel<?>) {
				@SuppressWarnings({"unchecked", "rawtypes"})
				RenderLayerParent<HumanoidRenderState, HumanoidModel<HumanoidRenderState>> parent = (RenderLayerParent) renderer;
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

	/** Called as an entity's render state is made: notes the armor it wears, if any. */
	public static void note(int entityId, Object state) {
		Worn w = WORN.get(entityId);
		if (w != null) {
			var level = net.minecraft.client.Minecraft.getInstance().level;
			if (level != null && level.getGameTime() > w.until) {
				WORN.remove(entityId);
				w = null;
			}
		}
		if (w != null) STATES.put(state, w);
		else STATES.remove(state);
	}

	private static String texture(String look) {
		return switch (look) {
			case "netherite", "gold", "diamond", "iron" -> look;
			default -> "leather";
		};
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot) {
		Worn w = STATES.get(state);
		if (w == null || shell == null || state.isInvisible) return;
		if (w.look().startsWith("mantle:")) { // a mantle: solid armor of a block's stuff, lit like the world around it
			String stuff = w.look().substring(7);
			ResourceLocation body = Omnispell.id("textures/entity/mantle/" + stuff + ".png");
			ResourceLocation legs = Omnispell.id("textures/entity/mantle/" + stuff + "_legs.png");
			int overlay = LivingEntityRenderer.getOverlayCoords(state, 0f);
			collector.order(4).submitModel(shell, state, pose, RenderTypes.armorCutoutNoCull(body), light, overlay, 0xFFFFFFFF, null, state.outlineColor);
			collector.order(4).submitModel(greaves, state, pose, RenderTypes.armorCutoutNoCull(legs), light, overlay, 0xFFFFFFFF, null, state.outlineColor);
			return;
		}
		String tex = texture(w.look());
		ResourceLocation outer = ResourceLocation.withDefaultNamespace("textures/entity/equipment/humanoid/" + tex + ".png");
		ResourceLocation inner = ResourceLocation.withDefaultNamespace("textures/entity/equipment/humanoid_leggings/" + tex + ".png");
		// half seen through, breathing between faint and bright
		double pulse = 0.5 + 0.5 * Math.sin(state.ageInTicks * 0.1);
		int alpha = (int) Math.round(255 * (0.35 + 0.25 * pulse));
		int rgb = tex.equals("leather") ? (w.color() & 0xFFFFFF) : 0xFFFFFF;
		int color = alpha << 24 | rgb;
		collector.order(4).submitModel(shell, state, pose, RenderTypes.entityTranslucentEmissive(outer), FULL_BRIGHT, LivingEntityRenderer.getOverlayCoords(state, 0f), color, null, state.outlineColor);
		collector.order(4).submitModel(greaves, state, pose, RenderTypes.entityTranslucentEmissive(inner), FULL_BRIGHT, LivingEntityRenderer.getOverlayCoords(state, 0f), color, null, state.outlineColor);
	}
}
