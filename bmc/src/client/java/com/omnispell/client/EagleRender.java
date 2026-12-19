package com.omnispell.client;

import com.omnispell.Omnispell;
import com.omnispell.spell.ConjuredEagle;
import com.omnispell.spell.Conjuring;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * A conjured eagle: a level body, a white head with a hooked yellow beak, broad two-jointed wings that beat and glide
 * in flight and fold along its sides when it lands, a white fan of a tail and taloned feet.
 */
public final class EagleRender {
	public static final ModelLayerLocation LAYER = new ModelLayerLocation(Omnispell.id("conjured_eagle"), "main");
	private static final ResourceLocation TEXTURE = Omnispell.id("textures/entity/conjured_eagle.png");

	private EagleRender() {
	}

	public static void register() {
		ModelLayerRegistry.registerModelLayer(LAYER, EagleRender::layer);
		EntityRendererRegistry.register(Conjuring.EAGLE, Renderer::new);
	}

	static LayerDefinition layer() {
		MeshDefinition mesh = new MeshDefinition();
		PartDefinition root = mesh.getRoot();
		PartDefinition body = root.addOrReplaceChild("body", CubeListBuilder.create().texOffs(0, 10).addBox(-2.5f, -2.5f, -4.5f, 5f, 5f, 9f), PartPose.offset(0f, 17f, 0f));
		PartDefinition head = body.addOrReplaceChild("head", CubeListBuilder.create().texOffs(0, 0).addBox(-2f, -3f, -4.5f, 4f, 4f, 5f), PartPose.offset(0f, -2f, -4.5f));
		head.addOrReplaceChild("beak", CubeListBuilder.create().texOffs(20, 0).addBox(-1f, -1.5f, -3f, 2f, 2f, 3f).texOffs(32, 0).addBox(-1f, 0.5f, -3f, 2f, 1f, 1f), PartPose.offset(0f, 0f, -4.5f));
		PartDefinition rightWing = body.addOrReplaceChild("right_wing", CubeListBuilder.create().texOffs(0, 26).addBox(-7f, 0f, 0f, 7f, 1f, 8f), PartPose.offset(-2.5f, -2.5f, -3.5f));
		rightWing.addOrReplaceChild("right_tip", CubeListBuilder.create().texOffs(32, 26).addBox(-7f, 0f, 0f, 7f, 1f, 7f), PartPose.offset(-7f, 0f, 0.5f));
		PartDefinition leftWing = body.addOrReplaceChild("left_wing", CubeListBuilder.create().texOffs(0, 26).mirror().addBox(0f, 0f, 0f, 7f, 1f, 8f), PartPose.offset(2.5f, -2.5f, -3.5f));
		leftWing.addOrReplaceChild("left_tip", CubeListBuilder.create().texOffs(32, 26).mirror().addBox(0f, 0f, 0f, 7f, 1f, 7f), PartPose.offset(7f, 0f, 0.5f));
		body.addOrReplaceChild("tail", CubeListBuilder.create().texOffs(0, 36).addBox(-3f, 0f, 0f, 6f, 1f, 5f), PartPose.offsetAndRotation(0f, -1.5f, 4.5f, -0.15f, 0f, 0f));
		PartDefinition rightLeg = body.addOrReplaceChild("right_leg", CubeListBuilder.create().texOffs(24, 36).addBox(-0.5f, 0f, -0.5f, 1f, 3f, 1f), PartPose.offset(-1.5f, 2.5f, 1f));
		rightLeg.addOrReplaceChild("right_talon", CubeListBuilder.create().texOffs(30, 36).addBox(-1f, 0f, -1.5f, 2f, 1f, 2f), PartPose.offset(0f, 3f, 0f));
		PartDefinition leftLeg = body.addOrReplaceChild("left_leg", CubeListBuilder.create().texOffs(24, 36).addBox(-0.5f, 0f, -0.5f, 1f, 3f, 1f), PartPose.offset(1.5f, 2.5f, 1f));
		leftLeg.addOrReplaceChild("left_talon", CubeListBuilder.create().texOffs(30, 36).addBox(-1f, 0f, -1.5f, 2f, 1f, 2f), PartPose.offset(0f, 3f, 0f));
		return LayerDefinition.create(mesh, 64, 64);
	}

	public static final class State extends LivingEntityRenderState {
		public boolean flying;
	}

	public static final class Model extends EntityModel<State> {
		private final ModelPart body, head, rightWing, leftWing, rightTip, leftTip, rightLeg, leftLeg, tail;

		public Model(ModelPart root) {
			super(root);
			body = root.getChild("body");
			head = body.getChild("head");
			rightWing = body.getChild("right_wing");
			leftWing = body.getChild("left_wing");
			rightTip = rightWing.getChild("right_tip");
			leftTip = leftWing.getChild("left_tip");
			rightLeg = body.getChild("right_leg");
			leftLeg = body.getChild("left_leg");
			tail = body.getChild("tail");
		}

		@Override
		public void setupAnim(State state) {
			super.setupAnim(state);
			head.yRot = state.yRot * Mth.DEG_TO_RAD;
			head.xRot = state.xRot * Mth.DEG_TO_RAD;
			float t = state.ageInTicks;
			if (state.flying) {
				// long glides between bursts of heavy beats
				boolean glide = Mth.sin(t * 0.05f) > 0.35f;
				float beat = glide ? 0.06f * Mth.sin(t * 0.2f) : Mth.sin(t * 0.55f) * 0.75f;
				float lag = glide ? 0f : Mth.sin(t * 0.55f - 0.8f) * 0.45f;
				rightWing.zRot = beat;
				leftWing.zRot = -beat;
				rightTip.zRot = lag;
				leftTip.zRot = -lag;
				rightWing.yRot = 0f;
				leftWing.yRot = 0f;
				rightLeg.xRot = 1.25f; // talons tucked back
				leftLeg.xRot = 1.25f;
				tail.xRot = -0.05f;
				body.y += Mth.sin(t * 0.55f) * (glide ? 0.2f : 0.6f);
			} else {
				// wings folded down along its sides, tips swept back
				rightWing.zRot = -1.45f;
				leftWing.zRot = 1.45f;
				rightWing.yRot = 0.25f;
				leftWing.yRot = -0.25f;
				rightTip.zRot = -0.15f;
				leftTip.zRot = 0.15f;
				rightLeg.xRot = Mth.cos(state.walkAnimationPos * 1.6f) * 0.9f * state.walkAnimationSpeed;
				leftLeg.xRot = Mth.cos(state.walkAnimationPos * 1.6f + Mth.PI) * 0.9f * state.walkAnimationSpeed;
				tail.xRot = 0.35f;
				body.xRot = -0.15f; // perched a little upright
			}
		}
	}

	public static final class Renderer extends MobRenderer<ConjuredEagle, State, Model> {
		public Renderer(EntityRendererProvider.Context context) {
			super(context, new Model(context.bakeLayer(LAYER)), 0.35f);
		}

		@Override
		public State createRenderState() {
			return new State();
		}

		@Override
		public void extractRenderState(ConjuredEagle eagle, State state, float partialTick) {
			super.extractRenderState(eagle, state, partialTick);
			state.flying = !eagle.onGround();
		}

		@Override
		public ResourceLocation getTextureLocation(State state) {
			return TEXTURE;
		}
	}
}
