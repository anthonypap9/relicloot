package com.cach3.relicloot;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Shows a citizen's stats and lets you pick a job. Client only. */
public class CitizenScreen extends Screen {
    private static final String[] STATS = {"Strength", "Dexterity", "Intellect", "Endurance"};

    private final CitizenPayloads.Open info;

    public CitizenScreen(CitizenPayloads.Open info) {
        super(Component.literal(info.name()));
        this.info = info;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        int left = width / 2 - 10;
        int top = height / 2 - 80;
        for (Job job : Job.values()) {
            String stat = job.stat < 0 ? "" : " (" + STATS[job.stat].substring(0, 3) + ")";
            Button button = Button.builder(Component.literal(job.label + stat), b -> send(job.ordinal()))
                    .bounds(left, top + job.ordinal() * 22, 120, 20).build();
            button.active = job.ordinal() != info.job();
            addRenderableWidget(button);
        }
        if (Job.byIndex(info.job()).fights()) {
            addRenderableWidget(Button.builder(
                            Component.literal(info.royal() ? "Leave royal guard" : "Join royal guard"),
                            b -> send(CitizenPayloads.Action.ROYAL))
                    .bounds(width / 2 - 140, top + 100, 120, 20).build());
        }
    }

    private void send(int action) {
        ClientPlayNetworking.send(new CitizenPayloads.Action(info.entityId(), action));
        onClose();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        int top = height / 2 - 80;
        int left = width / 2 - 140;
        graphics.drawString(font, title, left, top, 0xFFFFE066);
        graphics.drawString(font, "Job: " + Job.byIndex(info.job()).label, left, top + 14, 0xFFFFFFFF);
        for (int i = 0; i < 4; i++) {
            graphics.drawString(font, STATS[i] + ": " + info.stats()[i], left, top + 34 + i * 12, 0xFFCCCCCC);
        }
        int line = top + 126;
        for (var part : font.split(Component.literal(info.status()), 120)) {
            graphics.drawString(font, part, left, line, 0xFFFFB84C);
            line += 10;
        }
    }
}
