package com.cach3.relicloot;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.entity.ArmorModelSet;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.ResourceLocation;

public class MercenaryRenderer
        extends HumanoidMobRenderer<Mercenary, MercenaryRenderer.State, HumanoidModel<MercenaryRenderer.State>> {

    public static class State extends HumanoidRenderState {
        int skin;
    }

    public MercenaryRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        addLayer(new HumanoidArmorLayer<>(this,
                ArmorModelSet.bake(ModelLayers.PLAYER_ARMOR, context.getModelSet(), HumanoidModel::new),
                context.getEquipmentRenderer()));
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
    public ResourceLocation getTextureLocation(State state) {
        return Weapons.id("textures/entity/mercenary_" + state.skin + ".png");
    }
}
