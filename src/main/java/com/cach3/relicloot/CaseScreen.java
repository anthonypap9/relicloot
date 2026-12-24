package com.cach3.relicloot;

import java.util.List;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;

/** CS:GO style reel that slows down onto the prize. Client only. */
public class CaseScreen extends Screen {
    private static final int SLOT = 44;
    private static final long SPIN_MILLIS = 5500;

    private final List<ItemStack> reel;
    private final long start = Util.getMillis();
    private final int jitter = (int) (Math.random() * (SLOT - 12)) - (SLOT - 12) / 2;
    private int lastSlot = 0;
    private boolean revealed = false;

    public CaseScreen(List<ItemStack> reel) {
        super(Component.literal("Relic Chest"));
        this.reel = reel;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    /** Nearly solid, so the hotbar can't spoil the result. */
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, 0xF80B0812);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        double progress = Math.min(1.0, (Util.getMillis() - start) / (double) SPIN_MILLIS);
        double eased = 1 - Math.pow(1 - progress, 4);
        double offset = eased * (CaseOpenPayload.WINNER * SLOT + jitter);

        int centerX = width / 2;
        int top = height / 2 - SLOT / 2;
        int halfWidth = Math.min(width / 2 - 8, SLOT * 4);

        graphics.drawCenteredString(font, title, centerX, top - 28, 0xFFFFFFFF);
        graphics.enableScissor(centerX - halfWidth, top, centerX + halfWidth, top + SLOT);
        for (int i = 0; i < reel.size(); i++) {
            int x = (int) Math.round(centerX - SLOT / 2.0 + i * SLOT - offset);
            if (x > centerX + halfWidth || x + SLOT < centerX - halfWidth) continue;
            ItemStack stack = reel.get(i);
            int color = WeaponTier.of(stack).color;
            graphics.fill(x + 1, top, x + SLOT - 1, top + SLOT, 0xFF1D1828);
            graphics.fill(x + 1, top + SLOT - 5, x + SLOT - 1, top + SLOT, color);
            graphics.pose().pushMatrix();
            graphics.pose().translate(x + 6, top + 4);
            graphics.pose().scale(2.0F, 2.0F);
            graphics.renderItem(stack, 0, 0);
            graphics.pose().popMatrix();
        }
        graphics.disableScissor();
        graphics.fill(centerX - 1, top - 6, centerX + 1, top + SLOT + 6, 0xFFFFE066);

        int slot = (int) ((offset + SLOT / 2.0) / SLOT);
        if (slot != lastSlot) {
            lastSlot = slot;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.6F));
        }

        if (progress >= 1.0) {
            ItemStack prize = reel.get(CaseOpenPayload.WINNER);
            WeaponTier tier = WeaponTier.of(prize);
            WeaponModifier mod = WeaponModifier.byId(prize.get(RelicLoot.MODIFIER));
            String name = (mod == null ? "" : mod.label + " ") + prize.getHoverName().getString();
            graphics.drawCenteredString(font, Component.literal(tier.label), centerX, top + SLOT + 16, tier.color);
            graphics.drawCenteredString(font, Component.literal(name), centerX, top + SLOT + 30, 0xFFFFFFFF);
            graphics.drawCenteredString(font, Component.literal("Press Esc to close"),
                    centerX, top + SLOT + 50, 0xFF888888);
            if (!revealed) {
                revealed = true;
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.PLAYER_LEVELUP, 1.0F));
            }
        }
    }
}
