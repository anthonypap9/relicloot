package com.cach3.relicloot;

import java.util.List;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** After paying is chosen: an outline follows your aim until you click. Client only. */
public final class BuildPlacer {
    static Design lastDesign = Design.HOUSE;
    private static Design placing;
    private static boolean withEmeralds;
    private static List<Long> chunks = List.of();
    private static int turns;
    private static BlockPos pathStart;
    private static long lastClick;
    private static Structures.Loaded structure;
    private static String structureId = "";

    private BuildPlacer() {}

    public static void start(Design design, boolean emeralds, List<Long> claim) {
        placing = design;
        withEmeralds = emeralds;
        chunks = claim;
        turns = 0;
        pathStart = null;
        say(design.isPath() ? "Click where the path starts. Sneak-click to cancel."
                : "Aim and click to build. Sneak-click rotates; sneak-click the sky cancels.");
    }

    public static void startStructure(Structures.Loaded loaded, String id, boolean emeralds, List<Long> claim) {
        structure = loaded;
        structureId = id;
        start(Design.STRUCTURE, emeralds, claim);
    }

    public static void init() {
        UseItemCallback.EVENT.register((player, world, hand) -> click(player, hand, world.isClientSide()));
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> click(player, hand, world.isClientSide()));
        ClientTickEvents.END_CLIENT_TICK.register(BuildPlacer::tick);
    }

    private static boolean holding(Player player) {
        return player.getMainHandItem().is(RelicLoot.BUILDER_PLAN);
    }

    private static BlockPos aim(Minecraft client) {
        HitResult hit = client.player.pick(48, 1.0F, false);
        if (!(hit instanceof BlockHitResult block) || hit.getType() != HitResult.Type.BLOCK) return null;
        BlockPos pos = block.getBlockPos();
        return client.level.getBlockState(pos).canBeReplaced() ? pos.below() : pos;
    }

    private static Direction facing(Player player) {
        Direction d = player.getDirection();
        for (int i = 0; i < turns; i++) d = d.getClockWise();
        return d;
    }

    private static InteractionResult click(Player player, InteractionHand hand, boolean clientSide) {
        if (!clientSide || placing == null || hand != InteractionHand.MAIN_HAND || !holding(player)) {
            return InteractionResult.PASS;
        }
        // One physical click can arrive twice (block, then item).
        long now = System.currentTimeMillis();
        if (now - lastClick < 300) return InteractionResult.FAIL;
        lastClick = now;

        Minecraft client = Minecraft.getInstance();
        BlockPos pos = aim(client);
        if (player.isShiftKeyDown()) {
            if (pos == null || placing.isPath()) {
                placing = null;
                say("Cancelled.");
            } else {
                turns = (turns + 1) % 4;
            }
            return InteractionResult.FAIL;
        }
        if (pos == null) return InteractionResult.FAIL;
        if (placing.isPath() && pathStart == null) {
            pathStart = pos;
            say("Now click where it ends.");
            return InteractionResult.FAIL;
        }
        BlockPos origin = placing.isPath() ? pathStart : pos;
        ClientPlayNetworking.send(new BuildPayloads.Order(placing.ordinal(), origin, pos,
                facing(player).get2DDataValue(), withEmeralds, placing == Design.STRUCTURE ? structureId : ""));
        placing = null;
        return InteractionResult.FAIL;
    }

    private static void tick(Minecraft client) {
        if (placing == null || client.player == null || client.level == null) return;
        if (!holding(client.player)) {
            placing = null;
            return;
        }
        if (client.level.getGameTime() % 5 != 0) return;
        BlockPos pos = aim(client);
        if (pos == null) return;
        List<Design.Placement> plan = placing == Design.STRUCTURE
                ? Structures.arrange(structure, pos, facing(client.player))
                : placing.plan(client.level,
                        placing.isPath() && pathStart != null ? pathStart : pos, pos, facing(client.player));
        if (plan.isEmpty()) return;
        boolean inside = plan.stream().allMatch(p -> chunks.contains(new ChunkPos(p.pos()).toLong()));
        var particle = inside ? ParticleTypes.HAPPY_VILLAGER : ParticleTypes.FLAME;
        if (placing.isPath()) {
            for (Design.Placement p : plan) {
                dot(client, particle, p.pos().getX() + 0.5, p.pos().getY() + 1.1, p.pos().getZ() + 0.5);
            }
            return;
        }
        int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, z1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE, z2 = Integer.MIN_VALUE;
        for (Design.Placement p : plan) {
            if (p.state().isAir()) continue;
            x1 = Math.min(x1, p.pos().getX());
            y1 = Math.min(y1, p.pos().getY());
            z1 = Math.min(z1, p.pos().getZ());
            x2 = Math.max(x2, p.pos().getX() + 1);
            y2 = Math.max(y2, p.pos().getY() + 1);
            z2 = Math.max(z2, p.pos().getZ() + 1);
        }
        double ground = pos.getY() + 1.05;
        for (double x = x1; x <= x2; x += 1) {
            for (double y : new double[]{ground, y2}) {
                dot(client, particle, x, y, z1);
                dot(client, particle, x, y, z2);
            }
        }
        for (double z = z1; z <= z2; z += 1) {
            for (double y : new double[]{ground, y2}) {
                dot(client, particle, x1, y, z);
                dot(client, particle, x2, y, z);
            }
        }
        for (double y = ground; y <= y2; y += 1) {
            dot(client, particle, x1, y, z1);
            dot(client, particle, x1, y, z2);
            dot(client, particle, x2, y, z1);
            dot(client, particle, x2, y, z2);
        }
        // The front edge, so you can tell which way it faces.
        Direction front = facing(client.player);
        for (int i = 0; i < 3; i++) {
            BlockPos p = pos.relative(front, -1);
            dot(client, ParticleTypes.END_ROD, p.getX() + 0.5, ground + i * 0.4, p.getZ() + 0.5);
        }
    }

    private static void dot(Minecraft client, net.minecraft.core.particles.SimpleParticleType type,
                            double x, double y, double z) {
        client.level.addParticle(type, x, y, z, 0, 0, 0);
    }

    private static void say(String text) {
        Minecraft client = Minecraft.getInstance();
        if (client.player != null) client.player.displayClientMessage(Component.literal(text), true);
    }
}
