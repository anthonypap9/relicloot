package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A searchable list of premade structures. Client only. */
public class StructureScreen extends Screen {
    private static final int ROWS = 7;
    private static List<String> ids = List.of();
    private String query = "";
    private String message = "";
    private int page;
    private final List<Button> rows = new ArrayList<>();
    private EditBox search;

    public StructureScreen() {
        super(Component.literal("Premade structures"));
        ClientPlayNetworking.send(new StructurePayloads.ListRequest());
    }

    public static void registerReceivers() {
        ClientPlayNetworking.registerGlobalReceiver(StructurePayloads.Names.TYPE, (payload, context) -> {
            ids = payload.ids();
            if (context.client().screen instanceof StructureScreen screen) screen.fill();
        });
        ClientPlayNetworking.registerGlobalReceiver(StructurePayloads.Preview.TYPE, (payload, context) -> {
            if (!(context.client().screen instanceof StructureScreen screen)) return;
            if (payload.loaded() == null) {
                screen.message = "Can't use that one: unreadable, or over 48 blocks a side.";
            } else {
                context.client().setScreen(new BuildScreen(BuildScreen.lastTown, payload.loaded(), payload.id()));
            }
        });
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private List<String> matches() {
        String q = query.toLowerCase(Locale.ROOT);
        return ids.stream().filter(id -> (id + " " + Structures.pretty(id)).toLowerCase(Locale.ROOT).contains(q)).toList();
    }

    @Override
    protected void init() {
        int left = width / 2 - 150;
        search = new EditBox(font, left, 30, 300, 18, Component.literal("Search"));
        search.setValue(query);
        search.setResponder(text -> {
            query = text;
            page = 0;
            fill();
        });
        addRenderableWidget(search);
        rows.clear();
        for (int i = 0; i < ROWS; i++) {
            int row = i;
            rows.add(addRenderableWidget(Button.builder(Component.empty(), b -> {
                List<String> found = matches();
                int index = page * ROWS + row;
                if (index < found.size()) ClientPlayNetworking.send(new StructurePayloads.Request(found.get(index)));
            }).bounds(left, 54 + i * 21, 300, 19).build()));
        }
        addRenderableWidget(Button.builder(Component.literal("<"), b -> {
            page = Math.max(0, page - 1);
            fill();
        }).bounds(left, 204, 40, 19).build());
        addRenderableWidget(Button.builder(Component.literal(">"), b -> {
            if ((page + 1) * ROWS < matches().size()) page++;
            fill();
        }).bounds(left + 260, 204, 40, 19).build());
        addRenderableWidget(Button.builder(Component.literal("Back"),
                        b -> minecraft.setScreen(new BuildScreen(BuildScreen.lastTown)))
                .bounds(left + 100, 204, 100, 19).build());
        fill();
    }

    private void fill() {
        List<String> found = matches();
        for (int i = 0; i < rows.size(); i++) {
            int index = page * ROWS + i;
            Button button = rows.get(i);
            button.visible = index < found.size();
            if (!button.visible) continue;
            String id = found.get(index);
            String kind = id.startsWith("file:") ? "your file"
                    : id.contains("village/") ? id.split("/")[1] + " village" : "vanilla";
            button.setMessage(Component.literal(Structures.pretty(id) + "  (" + kind + ")"));
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        graphics.drawCenteredString(font, title, width / 2, 12, 0xFFFFE066);
        graphics.drawCenteredString(font, message.isEmpty()
                ? "Your own files go in config/relicloot/schematics" : message, width / 2, 228, 0xFFCCCCCC);
    }
}
