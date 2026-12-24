package com.cach3.relicloot;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Ordering, paying for and gradually placing building work. */
public final class Construction {
    private static final Map<UUID, Integer> SELECTED = new HashMap<>();
    private static final Map<UUID, BlockPos> PATH_START = new HashMap<>();
    private static final int MAX_QUEUE = 5;
    private static final int MAX_PATH = 64;

    private Construction() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 == 0) work(server);
        });
    }

    public static Design selected(Player player) {
        return Design.byIndex(SELECTED.getOrDefault(player.getUUID(), 0));
    }

    public static void cycle(Player player) {
        SELECTED.put(player.getUUID(), SELECTED.getOrDefault(player.getUUID(), 0) + 1);
        PATH_START.remove(player.getUUID());
        Design d = selected(player);
        Towns.say(player, d.label + " - " + d.emeralds + " emeralds" + (d.isPath() ? " per 16 blocks" : "")
                + " or materials");
    }

    /** Used on a block: orders the selected design there. */
    public static void order(ServerLevel level, Player player, BlockPos clicked) {
        TownData.Town town = Towns.townOf(level.getServer(), player.getUUID());
        if (town == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            Towns.say(player, "Found a town first.");
            return;
        }
        if (town.builds.size() >= MAX_QUEUE) {
            Towns.say(player, "Your builders already have 5 jobs queued.");
            return;
        }
        Design design = selected(player);
        BlockPos ground = level.getBlockState(clicked).canBeReplaced() ? clicked.below() : clicked;
        BlockPos origin = ground;
        BlockPos end = ground;
        if (design.isPath()) {
            BlockPos start = PATH_START.remove(player.getUUID());
            if (start == null) {
                PATH_START.put(player.getUUID(), ground);
                Towns.say(player, "Path start set. Now click where it ends.");
                return;
            }
            if (start.distManhattan(ground) > MAX_PATH) {
                Towns.say(player, "Too long. Keep paths within 64 blocks.");
                return;
            }
            origin = start;
            end = ground;
        }
        Direction facing = player.getDirection();
        List<Design.Placement> plan = design.plan(level, origin, end, facing);
        for (Design.Placement p : plan) {
            if (!town.chunks.contains(new ChunkPos(p.pos()).toLong())) {
                Towns.say(player, "That doesn't fit inside your claim. Claim more chunks.");
                return;
            }
            if (!design.isPath() && !clearable(level, p.pos())) {
                Towns.say(player, "Something is in the way at " + p.pos().toShortString() + ".");
                return;
            }
        }
        if (!pay(player, town, design, plan)) return;
        town.builds.add(new TownData.Build(design.ordinal(), origin.asLong(), end.asLong(),
                facing.get2DDataValue(), 0));
        Towns.data(level.getServer()).setDirty();
        if (town.members.values().stream().noneMatch(m -> m.job == Job.BUILDER.ordinal())) {
            Towns.say(player, "Ordered. Give a citizen the builder job to start.");
        }
    }

    /** Only natural terrain may be cleared, so builders never wreck your own builds. */
    private static boolean clearable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) != null) return false;
        return state.isAir() || state.canBeReplaced() || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.LOGS) || state.is(BlockTags.SNOW) || state.is(BlockTags.SMALL_FLOWERS)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.DIRT_PATH) || state.is(Blocks.COBBLESTONE);
    }

    /** Materials from town storage and your inventory if you have enough, otherwise emeralds. */
    private static boolean pay(Player player, TownData.Town town, Design design, List<Design.Placement> plan) {
        if (player.hasInfiniteMaterials()) {
            Towns.say(player, design.label + " ordered.");
            return true;
        }
        int stone = 0;
        int wood = 0;
        for (Design.Placement p : plan) {
            BlockState state = p.state();
            if (state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.GRASS_BLOCK)) continue;
            if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || state.is(BlockTags.WOODEN_FENCES)
                    || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_DOORS)) wood++;
            else stone++;
        }
        int logs = (wood + 3) / 4;
        boolean dirt = design == Design.DIRT_PATH;
        Item base = dirt ? Items.DIRT : Items.COBBLESTONE;
        int haveStone = count(player, base) + (dirt ? 0 : town.storage.get(Job.MINER.ordinal()));
        int haveLogs = count(player, Items.OAK_LOG) + town.storage.get(Job.LUMBERJACK.ordinal());
        if (haveStone >= stone && haveLogs >= logs) {
            take(player, town, base, dirt ? null : Job.MINER, stone);
            take(player, town, Items.OAK_LOG, Job.LUMBERJACK, logs);
            Towns.say(player, design.label + " ordered for " + stone + (dirt ? " dirt" : " cobblestone")
                    + (logs > 0 ? " and " + logs + " oak logs." : "."));
            return true;
        }
        int price = design.isPath() ? design.emeralds * (plan.size() / 48 + 1) : design.emeralds;
        if (count(player, Items.EMERALD) + town.storage.get(Job.MERCHANT.ordinal()) >= price) {
            take(player, town, Items.EMERALD, Job.MERCHANT, price);
            Towns.say(player, design.label + " ordered for " + price + " emeralds.");
            return true;
        }
        Towns.say(player, "Needs " + price + " emeralds, or " + stone + (dirt ? " dirt" : " cobblestone")
                + (logs > 0 ? " and " + logs + " oak logs." : "."));
        return false;
    }

    private static int count(Player player, Item item) {
        int total = 0;
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static void take(Player player, TownData.Town town, Item item, Job stored, int amount) {
        if (stored != null) {
            int used = Math.min(amount, town.storage.get(stored.ordinal()));
            town.storage.set(stored.ordinal(), town.storage.get(stored.ordinal()) - used);
            amount -= used;
        }
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && amount > 0; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(item)) continue;
            int used = Math.min(amount, stack.getCount());
            stack.shrink(used);
            amount -= used;
        }
    }

    public static boolean cancel(ServerLevel level, Player player) {
        TownData.Town town = Towns.townOf(level.getServer(), player.getUUID());
        if (town == null || town.builds.isEmpty()) return false;
        town.builds.remove(0);
        Towns.data(level.getServer()).setDirty();
        Towns.say(player, "Current building job cancelled.");
        return true;
    }

    private static void work(MinecraftServer server) {
        ServerLevel level = server.overworld();
        TownData data = Towns.data(server);
        for (TownData.Town town : data.towns.values()) {
            if (town.builds.isEmpty()) continue;
            int speed = 0;
            for (TownData.Member m : town.members.values()) {
                if (m.job == Job.BUILDER.ordinal()) speed += 1 + m.stats.get(Job.BUILDER.stat) / 4;
            }
            TownData.Build build = town.builds.get(0);
            BlockPos origin = BlockPos.of(build.origin);
            BlockPos end = BlockPos.of(build.end);
            if (speed == 0 || !level.isLoaded(origin) || !level.isLoaded(end)) continue;

            List<Design.Placement> plan = Design.byIndex(build.design)
                    .plan(level, origin, end, Direction.from2DDataValue(build.facing));
            boolean path = Design.byIndex(build.design).isPath();
            BlockState last = null;
            BlockPos lastPos = null;
            while (speed > 0 && build.progress < plan.size()) {
                Design.Placement p = plan.get(build.progress++);
                BlockState current = level.getBlockState(p.pos());
                if (current == p.state() || (!path && !clearable(level, p.pos()))) continue;
                if (level.getBlockEntity(p.pos()) != null) continue;
                place(level, p);
                if (!path) support(level, p.pos(), origin.getY());
                last = p.state();
                lastPos = p.pos();
                speed--;
            }
            if (last != null && !last.isAir()) {
                level.playSound(null, lastPos, last.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.6F, 1.0F);
            }
            if (build.progress >= plan.size()) town.builds.remove(0);
            data.setDirty();
        }
    }

    private static void place(ServerLevel level, Design.Placement p) {
        BlockState state = p.state();
        if (state.is(BlockTags.BEDS) || state.is(BlockTags.DOORS)) {
            // Two-part blocks: don't let the first half pop off before the second arrives.
            level.setBlock(p.pos(), state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            return;
        }
        level.setBlock(p.pos(), Block.updateFromNeighbourShapes(state, level, p.pos()).isAir()
                ? state : Block.updateFromNeighbourShapes(state, level, p.pos()), Block.UPDATE_ALL);
    }

    /** Fill small gaps under a floor so buildings don't float on slopes. */
    private static void support(ServerLevel level, BlockPos pos, int floor) {
        if (pos.getY() != floor) return;
        BlockPos below = pos.below();
        for (int i = 0; i < 4 && level.getBlockState(below).canBeReplaced(); i++, below = below.below()) {
            level.setBlock(below, Blocks.COBBLESTONE.defaultBlockState(), Block.UPDATE_ALL);
        }
    }
}
