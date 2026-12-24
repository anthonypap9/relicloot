package com.cach3.relicloot;

import java.util.HashMap;
import java.util.Map;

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
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.state.CameraRenderState;
import net.minecraft.resources.ResourceLocation;

public class MercenaryRenderer
        // Not HumanoidMobRenderer: its parent resets the model on every draw, undoing the choice in submit().
        extends MobRenderer<Mercenary, MercenaryRenderer.State, HumanoidModel<MercenaryRenderer.State>> {

    public static class State extends HumanoidRenderState {
        int skin;
    }

    /** Hair per woman's skin: 0 none, 1 bun, 2 braid, 3 ponytail, 4 long. */
    private static final String HAIR = "001003040442032041002300010022000014012022000443003021310140100003242300300002100000300300100401000334";
    /** The first women's outfits have skirts; the travellers wear trousers. */
    private static final int SKIRTED = 85;

    private final HumanoidModel<State> man = build(false);
    private final Map<Integer, HumanoidModel<State>> women = new HashMap<>();

    public MercenaryRenderer(EntityRendererProvider.Context context) {
        super(context, build(false), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
                context.getEquipmentRenderer()));
        addLayer(new ItemInHandLayer<>(this));
    }

    private static HumanoidModel<State> build(boolean female) {
        return build(female, 0, false, false, false);
    }

    /** A humanoid with its own left limbs. Women get their own shape, hair and skirts. */
    private static HumanoidModel<State> build(boolean female, int hair, boolean skirt,
                                              boolean chestArmour, boolean legArmour) {
        MeshDefinition mesh = HumanoidModel.createMesh(CubeDeformation.NONE, 0.0F);
        PartDefinition root = mesh.getRoot();
        int width = female ? 3 : 4;
        float shoulder = female ? 2.5F : 2.0F;
        root.addOrReplaceChild("right_arm",
                CubeListBuilder.create().texOffs(40, 16).addBox(female ? -2 : -3, -2, -2, width, 12, 4),
                PartPose.offset(-5, shoulder, 0));
        root.addOrReplaceChild("left_arm",
                CubeListBuilder.create().texOffs(32, 48).addBox(-1, -2, -2, width, 12, 4),
                PartPose.offset(5, shoulder, 0));
        root.addOrReplaceChild("left_leg",
                CubeListBuilder.create().texOffs(16, 48).addBox(-2, 0, -2, 4, 12, 4),
                PartPose.offset(1.9F, 12, 0));
        if (female) {
            // Shoulders, a narrow waist, then wider hips.
            CubeListBuilder torso = CubeListBuilder.create()
                    .texOffs(16, 16).addBox(-4, 0, -2, 8, 5, 4)
                    .texOffs(16, 21).addBox(-4, 5, -2, 8, 3, 4, new CubeDeformation(-0.4F, 0.0F, -0.2F));
            torso.texOffs(16, 24).addBox(-4, 8, -2, 8, 4, 4, new CubeDeformation(legArmour ? 0.0F : 0.4F));
            PartDefinition body = root.addOrReplaceChild("body", torso, PartPose.ZERO);
            if (!chestArmour) {
                body.addOrReplaceChild("chest",
                        CubeListBuilder.create().texOffs(19, 21).addBox(-4, 2, -3, 8, 3, 1), PartPose.ZERO);
                if (hair == 4) {
                    body.addOrReplaceChild("long_hair",
                            CubeListBuilder.create().texOffs(0, 64).addBox(-4, -1, 2, 8, 8, 1), PartPose.ZERO);
                }
            }
            PartDefinition head = root.getChild("head");
            if (hair == 1) {
                head.addOrReplaceChild("bun",
                        CubeListBuilder.create().texOffs(0, 64).addBox(-2, -6, 4, 4, 4, 3), PartPose.ZERO);
            } else if (hair == 2) {
                head.addOrReplaceChild("braid",
                        CubeListBuilder.create().texOffs(0, 64).addBox(-1, -3, 4, 2, 10, 1), PartPose.ZERO);
            } else if (hair == 3) {
                head.addOrReplaceChild("ponytail",
                        CubeListBuilder.create().texOffs(0, 64).addBox(-1.5F, -6, 4, 3, 8, 2), PartPose.ZERO);
            }
            if (skirt && !legArmour) {
                // Each half follows its leg, so it moves when walking. Two tiers make the flare.
                for (String leg : new String[]{"right_leg", "left_leg"}) {
                    PartDefinition part = root.getChild(leg);
                    part.addOrReplaceChild("skirt_top", CubeListBuilder.create().texOffs(0, 80)
                            .addBox(-2, 0, -2, 4, 5, 4, new CubeDeformation(0.5F)), PartPose.ZERO);
                    part.addOrReplaceChild("skirt_hem", CubeListBuilder.create().texOffs(16, 80)
                            .addBox(-2, 5, -2, 4, 5, 4, new CubeDeformation(1.0F)), PartPose.ZERO);
                }
            }
        }
        return new HumanoidModel<>(LayerDefinition.create(mesh, 64, female ? 96 : 64).bakeRoot());
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Mercenary entity, State state, float partialTick) {
        super.extractRenderState(entity, state, partialTick);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTick, itemModelResolver);
        state.skin = entity.skin();
    }

    @Override
    public void submit(State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        int woman = state.skin - Mercenary.MALE_SKINS;
        if (woman < 0) {
            model = man;
        } else {
            int hair = HAIR.charAt(woman) - '0';
            boolean skirt = woman < SKIRTED;
            boolean chest = !state.chestEquipment.isEmpty();
            boolean legs = !state.legsEquipment.isEmpty();
            int key = hair * 8 + (skirt ? 4 : 0) + (chest ? 2 : 0) + (legs ? 1 : 0);
            model = women.computeIfAbsent(key, k -> build(true, hair, skirt, chest, legs));
        }
        super.submit(state, poseStack, collector, camera);
    }

    @Override
    public ResourceLocation getTextureLocation(State state) {
        return Weapons.id("textures/entity/npc/" + state.skin + ".png");
    }
}
