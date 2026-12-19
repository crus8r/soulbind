package com.omnispell.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.Omnispell;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityRenderLayerRegistrationCallback;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.ResourceLocation;

/**
 * What a conjured creature wears: a coat of its element's own stuff over its shape (magma, packed
 * ice, water, moss, amethyst...), and over that veins of its element (flame, frost cracks, rippling
 * water, vines, storm forks, runes...). The bright elements glow in
 * the dark and pulse slowly. Every other creature draws nothing.
 */
public final class ElementLayer extends RenderLayer<LivingEntityRenderState, EntityModel<LivingEntityRenderState>> {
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

	public ElementLayer(RenderLayerParent<LivingEntityRenderState, EntityModel<LivingEntityRenderState>> parent) {
		super(parent);
	}

	public static boolean knows(String element) {
		return element != null && ELEMENTS.contains(element);
	}

	public static void register() {
		LivingEntityRenderLayerRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			@SuppressWarnings({"unchecked", "rawtypes"})
			RenderLayerParent<LivingEntityRenderState, EntityModel<LivingEntityRenderState>> parent = (RenderLayerParent) renderer;
			helper.register(new ElementLayer(parent));
		});
	}

	@Override
	public void submit(PoseStack pose, SubmitNodeCollector collector, int light, LivingEntityRenderState state, float yRot, float xRot) {
		String element = ClientState.elementStates.get(state);
		if (element == null || state.isInvisible) return;
		ResourceLocation texture = TEXTURES.get(element);
		if (texture == null) return;
		int color = -1;
		boolean glows = GLOWING.contains(element);
		// its coat: the element's own stuff over the creature's shape, so a fire fox looks made of magma, not a fox in a red light
		int alpha = Math.round(255 * (1f - SHOWS.getOrDefault(element, 0.15f)));
		boolean burning = element.equals("fire") || element.equals("light");
		collector.order(2).submitModel(getParentModel(), state, pose, burning ? RenderTypes.entityTranslucentEmissive(COATS.get(element)) : RenderTypes.entityTranslucent(COATS.get(element)),
				burning ? FULL_BRIGHT : light, LivingEntityRenderer.getOverlayCoords(state, 0f), alpha << 24 | 0xFFFFFF, null, state.outlineColor);
		if (glows) {
			// a slow pulse, as if the magic in it breathes
			double pulse = 0.78 + 0.22 * Math.sin(state.ageInTicks * 0.12);
			int v = (int) Math.round(255 * pulse);
			color = 0xFF000000 | v << 16 | v << 8 | v;
		}
		renderColoredCutoutModel(getParentModel(), texture, pose, collector, glows ? FULL_BRIGHT : light, state, color, 3);
	}
}
