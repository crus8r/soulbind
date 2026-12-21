package com.omnispell.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.omnispell.Omnispell;
import com.omnispell.item.OmniItems;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.EntityModelLayerRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.component.DyedItemColor;

/**
 * The Wizard's Hat as it is worn: a wide brim and a tall cone that leans back a
 * little, sitting on top of the head. The cone takes the hat's dye; the band and
 * stars stay gold. The texture layout here must match tools/gen_assets.py.
 */
public final class WizardHatLayer extends RenderLayer<LivingEntity, HumanoidModel<LivingEntity>> {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Omnispell.id("wizard_hat"), "main");
	private static final ResourceLocation BASE = Omnispell.id("textures/entity/wizard_hat.png");
	private static final ResourceLocation TRIM = Omnispell.id("textures/entity/wizard_hat_trim.png");
	public static final int UNDYED = 0xFF5E8F74; // a green to sit with the robe's, so an undyed set matches
	private static PartModel model;

	public WizardHatLayer(RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>> parent) {
		super(parent);
	}

	static LayerDefinition layer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		CubeDeformation snug = new CubeDeformation(0.05f);
		root.addOrReplaceChild("brim", CubeListBuilder.create().texOffs(0, 0).addBox(-7f, -8.8f, -7f, 14, 1, 14, snug), PartPose.ZERO);
		PartDefinition cone = root.addOrReplaceChild("cone", CubeListBuilder.create().texOffs(0, 15).addBox(-4.5f, -4f, -4.5f, 9, 4, 9, snug), PartPose.offsetAndRotation(0f, -8.8f, 0f, -0.06f, 0f, 0f));
		PartDefinition mid = cone.addOrReplaceChild("mid", CubeListBuilder.create().texOffs(0, 29).addBox(-3.5f, -4f, -3.5f, 7, 4, 7), PartPose.offsetAndRotation(0f, -4f, 0.3f, -0.14f, 0f, 0f));
		PartDefinition upper = mid.addOrReplaceChild("upper", CubeListBuilder.create().texOffs(28, 29).addBox(-2.5f, -4f, -2.5f, 5, 4, 5), PartPose.offsetAndRotation(0f, -4f, 0.4f, -0.22f, 0f, 0f));
		PartDefinition top = upper.addOrReplaceChild("top", CubeListBuilder.create().texOffs(0, 41).addBox(-1.5f, -4f, -1.5f, 3, 4, 3), PartPose.offsetAndRotation(0f, -4f, 0.4f, -0.32f, 0f, 0f));
		top.addOrReplaceChild("tip", CubeListBuilder.create().texOffs(14, 41).addBox(-0.5f, -3f, -0.5f, 1, 3, 1), PartPose.offsetAndRotation(0f, -4f, 0.3f, -0.5f, 0f, 0f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static void register() {
		EntityModelLayerRegistry.registerModelLayer(LAYER, WizardHatLayer::layer);
		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((type, renderer, helper, context) -> {
			if (model == null) model = new PartModel(context.bakeLayer(LAYER));
			if (renderer.getModel() instanceof HumanoidModel<?>) {
				@SuppressWarnings({"unchecked", "rawtypes"})
				RenderLayerParent<LivingEntity, HumanoidModel<LivingEntity>> parent = (RenderLayerParent) renderer;
				helper.register(new WizardHatLayer(parent));
			}
		});
	}

	/** A model that is just one baked tree of parts. */
	static final class PartModel extends Model {
		final ModelPart root;

		PartModel(ModelPart root) {
			super(RenderType::entityCutoutNoCull);
			this.root = root;
		}

		@Override
		public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int color) {
			root.render(pose, buffer, light, overlay, color);
		}
	}

	@Override
	public void render(PoseStack pose, MultiBufferSource buffers, int light, LivingEntity entity, float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
		var head = entity.getItemBySlot(EquipmentSlot.HEAD);
		if (!head.is(OmniItems.WIZARD_HAT) || model == null || entity.isInvisible() || entity instanceof net.minecraft.world.entity.player.Player p && !com.omnispell.client.costume.CostumeState.armorShows(p, EquipmentSlot.HEAD) || ClientState.isShrouded(entity.getId())) return;
		DyedItemColor dyed = head.get(DataComponents.DYED_COLOR);
		int color = dyed == null ? UNDYED : 0xFF000000 | dyed.rgb();
		int overlay = LivingEntityRenderer.getOverlayCoords(entity, 0f);
		pose.pushPose();
		getParentModel().getHead().translateAndRotate(pose);
		model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(BASE)), light, overlay, color);
		model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(TRIM)), light, overlay, -1);
		pose.popPose();
	}
}
