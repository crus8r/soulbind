package com.omnispell.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.Omnispell;
import com.omnispell.item.OmniItems;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * The Wizard's Robe as worn: the robe of "Spells and whatnot" by Qsenja (MIT
 * licence; see ROBE_TEXTURE_CREDITS.txt), its body and sleeves over the body and
 * arms and its long skirt down the legs to the boots. The textures are split so
 * the dye colours the cloth while the gem, belt and fringe keep their colours.
 * The skirt is drawn whenever the leg slot is empty.
 */
public final class WizardRobeLayer extends RenderLayer<LivingEntity, HumanoidModel<LivingEntity>> {
	private static final ResourceLocation UPPER = Omnispell.id("textures/entity/wizard_robe_upper.png");
	private static final ResourceLocation UPPER_TRIM = Omnispell.id("textures/entity/wizard_robe_upper_trim.png");
	private static final ResourceLocation LOWER = Omnispell.id("textures/entity/wizard_robe_lower.png");
	private static final ResourceLocation LOWER_TRIM = Omnispell.id("textures/entity/wizard_robe_lower_trim.png");
	private static final int UNDYED = 0xFF9FC997;
	private static final ModelLayerLocation OUTER = new ModelLayerLocation(Omnispell.id("wizard_robe"), "outer");
	private static final ModelLayerLocation INNER = new ModelLayerLocation(Omnispell.id("wizard_robe"), "inner");
	private static HumanoidModel<LivingEntity> robe, skirt;

	public WizardRobeLayer(RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>> parent) {
		super(parent);
	}

	/** The upper robe: an armour body and sleeves. */
	static LayerDefinition outer() {
		return LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(1.0f), 0f), 64, 64);
	}

	/** The lower robe: a long skirt piece over each leg. */
	static LayerDefinition inner() {
		return LayerDefinition.create(HumanoidModel.createMesh(new CubeDeformation(0.55f), 0f), 64, 64);
	}

	private static HumanoidModel<LivingEntity> only(HumanoidModel<LivingEntity> model, boolean body, boolean arms, boolean legs) {
		model.head.visible = false;
		model.hat.visible = false;
		model.body.visible = body;
		model.rightArm.visible = arms;
		model.leftArm.visible = arms;
		model.rightLeg.visible = legs;
		model.leftLeg.visible = legs;
		return model;
	}

	public static void register() {
		EntityModelLayerRegistry.registerModelLayer(OUTER, WizardRobeLayer::outer);
		EntityModelLayerRegistry.registerModelLayer(INNER, WizardRobeLayer::inner);
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (robe == null) {
				robe = only(new HumanoidModel<>(context.bakeLayer(OUTER)), true, true, false);
				skirt = only(new HumanoidModel<>(context.bakeLayer(INNER)), false, false, true);
			}
			if (renderer.getModel() instanceof HumanoidModel<?>) {
				@SuppressWarnings({"unchecked", "rawtypes"})
				RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>> parent = (RenderLayerParent) renderer;
				helper.register(new WizardRobeLayer(parent));
			}
		});
	}

	private static int color(ItemStack stack) {
		DyedItemColor dyed = stack.get(DataComponents.DYED_COLOR);
		return dyed == null ? UNDYED : 0xFF000000 | dyed.rgb();
	}

	private void draw(HumanoidModel<LivingEntity> model, ResourceLocation base, ResourceLocation trim, PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, int color) {
		getParentModel().copyPropertiesTo(model);
		model.head.visible = false;
		model.hat.visible = false;
		renderColoredCutoutModel(model, base, pose, buffers, light, entity, color);
		renderColoredCutoutModel(model, trim, pose, buffers, light, entity, -1);
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
		if (robe == null || entity.isInvisible() || ClientState.isShrouded(entity.getId())) return;
		ItemStack chest = entity.getItemBySlot(EquipmentSlot.CHEST);
		if (chest.is(OmniItems.WIZARD_ROBE) && !(entity instanceof net.minecraft.world.entity.player.Player p && !com.omnispell.client.costume.CostumeState.armorShows(p, EquipmentSlot.CHEST))) {
			int color = color(chest);
			draw(robe, UPPER, UPPER_TRIM, pose, buffers, light, entity, color);
			if (entity.getItemBySlot(EquipmentSlot.LEGS).isEmpty()) draw(skirt, LOWER, LOWER_TRIM, pose, buffers, light, entity, color);
		}
	}
}
