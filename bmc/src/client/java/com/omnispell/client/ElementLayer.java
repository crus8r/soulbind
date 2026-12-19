package com.omnispell.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.Omnispell;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.resources.ResourceLocation;

/**
 * What a conjured creature wears: a coat of its element's own stuff over its shape (magma, packed
 * ice, water, moss, amethyst...), and over that veins of its element (flame, frost cracks, rippling
 * water, vines, storm forks, runes...). The bright elements glow in
 * the dark and pulse slowly. Every other creature draws nothing.
 */
public final class ElementLayer extends RenderLayer<LivingEntity, EntityModel<LivingEntity>> {
	private static final Set<String> ELEMENTS = Set.of("fire", "water", "ice", "wind", "storm", "stone", "nature", "light", "shadow", "void", "blood", "arcane");
	private static final Set<String> GLOWING = Set.of("fire", "light", "storm", "void", "arcane", "ice");
	private static final Map<String, ResourceLocation> TEXTURES = new HashMap<>();
	private static final Map<String, ResourceLocation> COATS = new HashMap<>();
	/** How much of the creature's own hide shows through its coat: the clear elements let more through. */
	private static final Map<String, Float> SHOWS = Map.of("water", 0.35f, "ice", 0.3f, "wind", 0.4f, "light", 0.25f);
	private static final int FULL_BRIGHT = 0xF000F0;

	static {
		for (String element : ELEMENTS) {
			TEXTURES.put(element, Omnispell.id("textures/entity/overlay/" + element + ".png"));
			COATS.put(element, Omnispell.id("textures/entity/elemental/" + element + ".png"));
		}
	}

	public ElementLayer(RenderLayerParent<LivingEntity, EntityModel<LivingEntity>> parent) {
		super(parent);
	}

	public static boolean knows(String element) {
		return element != null && ELEMENTS.contains(element);
	}

	public static void register() {
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			@SuppressWarnings({"unchecked", "rawtypes"})
			RenderLayerParent<LivingEntity, EntityModel<LivingEntity>> parent = (RenderLayerParent) renderer;
			helper.register(new ElementLayer(parent));
		});
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
		String element = ClientState.conjureElements.get(entity.getId());
		if (element == null || entity.isInvisible()) return;
		ResourceLocation texture = TEXTURES.get(element);
		if (texture == null) return;
		int color = -1;
		boolean glows = GLOWING.contains(element);
		int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
		// its coat: the element's own stuff over the creature's shape, so a fire fox looks made of magma, not a fox in a red light
		int alpha = Math.round(255 * (1f - SHOWS.getOrDefault(element, 0.15f)));
		boolean burning = element.equals("fire") || element.equals("light");
		RenderType coat = burning ? RenderType.entityTranslucentEmissive(COATS.get(element)) : RenderType.entityTranslucent(COATS.get(element));
		getParentModel().renderToBuffer(pose, buffers.getBuffer(coat), burning ? FULL_BRIGHT : light, overlay, alpha << 24 | 0xFFFFFF);
		if (glows) {
			// a slow pulse, as if the magic in it breathes
			double pulse = 0.78 + 0.22 * Math.sin(ageInTicks * 0.12);
			int v = (int) Math.round(255 * pulse);
			color = 0xFF000000 | v << 16 | v << 8 | v;
		}
		renderColoredCutoutModel(getParentModel(), texture, pose, buffers, glows ? FULL_BRIGHT : light, entity, color);
	}
}
