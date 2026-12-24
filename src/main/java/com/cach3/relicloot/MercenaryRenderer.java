package com.cach3.relicloot;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.ResourceLocation;

public class MercenaryRenderer
        extends HumanoidMobRenderer<Mercenary, MercenaryRenderer.State, HumanoidModel<MercenaryRenderer.State>> {

    public static class State extends HumanoidRenderState {
        int skin;
    }

    private final HumanoidModel<State> man = build(false, false);
    private final HumanoidModel<State> woman = build(true, true);
    /** Chestplates cover the chest, so the extra shape is left out under them. */
    private final HumanoidModel<State> armouredWoman = build(true, false);

    public MercenaryRenderer(EntityRendererProvider.Context context) {
        super(context, build(false, false), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
                context.getEquipmentRenderer()));
    }

    /** A humanoid with its own left limbs (player skin layout) and, for women, slim arms. */
    private static HumanoidModel<State> build(boolean slim, boolean chest) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot();
        int width = slim ? 3 : 4;
        float shoulder = slim ? 2.5F : 2.0F;
        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create().texOffs(40, 16).addBox(slim ? -2 : -3, -2, -2, width, 12, 4),
                PartPose.offset(-5, shoulder, 0));
        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, width, 12, 4),
                PartPose.offset(5, shoulder, 0));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(16, 48).addBox(-2, 0, -2, 4, 12, 4),
                PartPose.offset(1.9F, 12, 0));
        if (chest) {
            root.getChild("body").addOrReplaceChild("chest",
                    CubeListBuilder.create().texOffs(19, 21).addBox(-4, 2, -3, 8, 3, 1), PartPose.ZERO);
        }
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, 64).bakeRoot());
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Mercenary entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        state.skin = entity.skin();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.skin < Mercenary.MALE_SKINS) model = man;
        else model = state.chestEquipment.isEmpty() ? woman : armouredWoman;
        super.submit(state, poseStack, collector, camera);
    }

    @Override
    public ResourceLocation getTextureLocation(State state) {
        return Weapons.id("textures/entity/npc/" + state.skin + ".png");
    }
}
