package com.cach3.relicloot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

public class RelicLootClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        BuildPlacer.init();
        StructureScreen.registerReceivers();
        ClientPlayNetworking.registerGlobalReceiver(BuildPayloads.Open.TYPE,
                (payload, context) -> context.client().setScreen(new BuildScreen(payload)));
        ClientPlayNetworking.registerGlobalReceiver(CitizenPayloads.Open.TYPE,
                (payload, context) -> context.client().setScreen(new CitizenScreen(payload)));
        EntityRendererRegistry.register(RelicLoot.MERCENARY, MercenaryRenderer::new);
        ClientPlayNetworking.registerGlobalReceiver(CaseOpenPayload.TYPE,
                (payload, context) -> context.client().setScreen(new CaseScreen(payload.reel())));
        ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
            WeaponModifier mod = WeaponModifier.byId(stack.get(RelicLoot.MODIFIER));
            if (mod == null || lines.isEmpty()) return;
            lines.set(0, Component.literal(mod.label + " ").withStyle(mod.color).append(lines.get(0)));
            lines.add(1, Component.literal(mod.summary()).withStyle(ChatFormatting.GRAY));
        });
    }
}
