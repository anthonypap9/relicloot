package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Pick a design, see it, see the price, choose how to pay. Client only. */
public class BuildScreen extends Screen {
    private final BuildPayloads.Open town;
    private Design design;
    private List<Design.Placement> plan;
    private Button materials;
    private Button emeralds;

    static BuildPayloads.Open lastTown;
    private Structures.Loaded structure;
    private String structureId = "";
    private String structureName = "";

    public BuildScreen(BuildPayloads.Open town) {
        super(Component.literal("Builder's Plan"));
        this.town = town;
        lastTown = town;
        select(BuildPlacer.lastDesign == Design.STRUCTURE ? Design.HOUSE : BuildPlacer.lastDesign);
    }

    /** Shows a premade structure picked in the browser. */
    public BuildScreen(BuildPayloads.Open town, Structures.Loaded loaded, String id) {
        super(Component.literal("Builder's Plan"));
        this.town = town;
        design = Design.STRUCTURE;
        structure = loaded;
        structureId = id;
        structureName = Structures.pretty(id);
        plan = Structures.arrange(loaded, BlockPos.ZERO, Direction.SOUTH);
    }

    private void select(Design next) {
        design = next;
        BuildPlacer.lastDesign = next;
        if (next.isPath()) {
            plan = new ArrayList<>();
            BlockState state = next == Design.DIRT_PATH
                    ? Blocks.DIRT_PATH.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
            for (int x = 0; x < 3; x++) {
                for (int z = 0; z < 16; z++) plan.add(new Design.Placement(new BlockPos(x, 0, z), state));
            }
        } else {
            plan = next.plan(null, BlockPos.ZERO, BlockPos.ZERO, Direction.SOUTH);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int left() {
        return width / 2 - 200;
    }

    private int top() {
        return Math.max(8, height / 2 - 110);
    }

    @Override
    protected void init() {
        for (Design d : Design.values()) {
            if (d == Design.STRUCTURE) continue;
            addRenderableWidget(Button.builder(Component.literal(d.label), b -> {
                select(d);
                rebuildWidgets();
            }).bounds(left(), top() + 14 + d.ordinal() * 19, 120, 18).build()).active = d != design;
        }
        addRenderableWidget(Button.builder(Component.literal("Premade structures..."),
                        b -> minecraft.setScreen(new StructureScreen()))
                .bounds(left(), top() + 14 + 9 * 19, 120, 18).build());
        materials = addRenderableWidget(Button.builder(Component.literal("Pay with materials"), b -> start(false))
                .bounds(left() + 135, top() + 190, 128, 20).build());
        emeralds = addRenderableWidget(Button.builder(Component.literal("Pay with emeralds"), b -> start(true))
                .bounds(left() + 270, top() + 190, 128, 20).build());
    }

    private void start(boolean withEmeralds) {
        if (design == Design.STRUCTURE) {
            BuildPlacer.startStructure(structure, structureId, withEmeralds, town.chunks());
        } else {
            BuildPlacer.start(design, withEmeralds, town.chunks());
        }
        onClose();
    }

    private int count(Item item) {
        int total = 0;
        var inventory = minecraft.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        Construction.Cost cost = Construction.cost(design, plan);
        boolean free = minecraft.player.hasInfiniteMaterials();
        int haveStone = count(cost.dirt() ? Items.DIRT : Items.COBBLESTONE) + (cost.dirt() ? 0 : town.stone());
        int haveLogs = count(Items.OAK_LOG) + town.logs();
        int haveEmeralds = count(Items.EMERALD) + town.emeralds();
        materials.active = free || (haveStone >= cost.stone() && haveLogs >= cost.logs());
        emeralds.active = free || haveEmeralds >= cost.emeralds();
        super.render(graphics, mouseX, mouseY, partialTick);

        int x = left() + 135;
        int y = top();
        graphics.drawString(font, title, left(), y, 0xFFFFE066);
        graphics.fill(x, y + 14, x + 263, y + 140, 0xC0101418);
        drawPreview(graphics, x, y + 14, 263, 126);

        String per = design.isPath() ? " (per 16 blocks)" : "";
        graphics.drawString(font, (design == Design.STRUCTURE ? structureName : design.label + per), x, y + 146, 0xFFFFFFFF);
        graphics.drawString(font, (cost.dirt() ? "Dirt " : "Cobblestone ") + haveStone + " / " + cost.stone()
                + (cost.logs() > 0 ? "    Oak logs " + haveLogs + " / " + cost.logs() : ""), x, y + 160,
                haveStone >= cost.stone() && haveLogs >= cost.logs() ? 0xFF7CFC7C : 0xFFFF7C7C);
        graphics.drawString(font, "Emeralds " + haveEmeralds + " / " + cost.emeralds(), x, y + 173,
                haveEmeralds >= cost.emeralds() ? 0xFF7CFC7C : 0xFFFF7C7C);
        if (town.builders() == 0) {
            graphics.drawString(font, "No builders yet: give a citizen the job.", x, y + 216, 0xFFFFB84C);
        }
    }

    /** An isometric picture made from the blocks' item icons, drawn back to front. */
    private void drawPreview(GuiGraphics graphics, int boxX, int boxY, int boxW, int boxH) {
        List<Design.Placement> visible = new ArrayList<>();
        for (Design.Placement p : plan) {
            BlockState s = p.state();
            if (s.isAir()) continue;
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) continue;
            if (s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == BedPart.HEAD) continue;
            visible.add(p);
        }
        java.util.Set<BlockPos> filled = new java.util.HashSet<>();
        for (Design.Placement p : visible) filled.add(p.pos());
        visible.removeIf(p -> filled.contains(p.pos().above()) && filled.contains(p.pos().offset(-1, 0, 0))
                && filled.contains(p.pos().offset(0, 0, -1)));
        // The plan faces south; flip it so the front is nearest the viewer.
        visible.sort(Comparator.comparingInt(p -> -p.pos().getX() - p.pos().getZ() + p.pos().getY()));
        int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE;
        for (Design.Placement p : visible) {
            int sx = sx(p.pos());
            int sy = sy(p.pos());
            minX = Math.min(minX, sx);
            maxX = Math.max(maxX, sx + 16);
            minY = Math.min(minY, sy);
            maxY = Math.max(maxY, sy + 16);
        }
        float scale = Math.min(2.0F, Math.min((boxW - 8F) / (maxX - minX), (boxH - 8F) / (maxY - minY)));
        graphics.pose().pushMatrix();
        graphics.pose().translate(boxX + boxW / 2F, boxY + boxH / 2F);
        graphics.pose().scale(scale, scale);
        graphics.pose().translate(-(minX + maxX) / 2F, -(minY + maxY) / 2F);
        for (Design.Placement p : visible) {
            ItemStack icon = new ItemStack(p.state().is(Blocks.WATER)
                    ? Items.BLUE_STAINED_GLASS : p.state().getBlock().asItem());
            if (p.state().is(Blocks.DIRT_PATH)) icon = new ItemStack(Items.DIRT_PATH);
            if (!icon.isEmpty()) graphics.renderItem(icon, sx(p.pos()), sy(p.pos()));
        }
        graphics.pose().popMatrix();
    }

    private static int sx(BlockPos pos) {
        return (pos.getZ() - pos.getX()) * 7;
    }

    private static int sy(BlockPos pos) {
        return -(pos.getX() + pos.getZ()) * 4 - pos.getY() * 8;
    }
}
