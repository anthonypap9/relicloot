package com.cach3.relicloot;

import java.util.List;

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
    private static final int MAX_QUEUE = 5;
    private static final int MAX_PATH = 64;
    private static final java.util.Map<TownData.Build, List<Design.Placement>> PLANS = new java.util.WeakHashMap<>();

    private Construction() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % 10 == 0) work(server);
        });
    }

    /** What a plan costs: stone-type blocks and logs, or a flat emerald price. */
    public record Cost(int stone, int logs, int emeralds, boolean dirt) {}

    public static Cost cost(Design design, List<Design.Placement> plan) {
        int stone = 0;
        int wood = 0;
        for (Design.Placement p : plan) {
            BlockState state = p.state();
            if (state.isAir() || state.is(Blocks.WATER) || state.is(Blocks.GRASS_BLOCK)) continue;
            if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || state.is(BlockTags.WOODEN_FENCES)
                    || state.is(BlockTags.WOODEN_STAIRS) || state.is(BlockTags.WOODEN_DOORS)
                    || state.is(Blocks.CHEST)) wood++;
            else stone++;
        }
        int emeralds = design.isPath() ? design.emeralds * (plan.size() / 48 + 1) : design.emeralds;
        if (design == Design.STRUCTURE) emeralds = Math.max(8, (stone + wood) / 12);
        return new Cost(stone, (wood + 3) / 4, emeralds, design == Design.DIRT_PATH);
    }

    public static void openScreen(net.minecraft.server.level.ServerPlayer player) {
        TownData.Town town = Towns.townOf(player.level().getServer(), player.getUUID());
        if (town == null) {
            Towns.say(player, "Found a town first.");
            return;
        }
        int builders = (int) town.members.values().stream().filter(m -> m.job == Job.BUILDER.ordinal()).count();
        net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking.send(player, new BuildPayloads.Open(
                town.storage.get(Job.MINER.ordinal()), town.storage.get(Job.LUMBERJACK.ordinal()),
                town.storage.get(Job.MERCHANT.ordinal()), builders, town.chunks));
    }

    public static void order(Player player, ServerLevel level, BuildPayloads.Order order) {
        if (!player.getMainHandItem().is(RelicLoot.BUILDER_PLAN)) return;
        TownData.Town town = Towns.townOf(level.getServer(), player.getUUID());
        if (town == null || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) {
            Towns.say(player, "Found a town first.");
            return;
        }
        if (town.builds.size() >= MAX_QUEUE) {
            Towns.say(player, "Your builders already have 5 jobs queued.");
            return;
        }
        Design design = Design.byIndex(order.design());
        BlockPos origin = order.origin();
        BlockPos end = order.end();
        if (player.blockPosition().distManhattan(end) > 96 || origin.distManhattan(end) > MAX_PATH) {
            Towns.say(player, "Too far away.");
            return;
        }
        Direction facing = Direction.from2DDataValue(order.facing());
        boolean premade = design == Design.STRUCTURE;
        Structures.Loaded loaded = premade ? Structures.load(level.getServer(), order.structure()) : null;
        if (premade && loaded == null) {
            Towns.say(player, "Couldn't load that structure.");
            return;
        }
        List<Design.Placement> plan = premade
                ? Structures.arrange(loaded, origin, facing) : design.plan(level, origin, end, facing);
        for (Design.Placement p : plan) {
            if (!town.chunks.contains(new ChunkPos(p.pos()).toLong())) {
                Towns.say(player, "That doesn't fit inside your claim.");
                return;
            }
            if (!design.isPath() && !(premade && p.state().isAir()) && !clearable(level, p.pos())) {
                Towns.say(player, "Something is in the way at " + p.pos().toShortString() + ".");
                return;
            }
        }
        if (design == Design.MINE) {
            if (origin.getY() - 14 < level.getMinY()) {
                Towns.say(player, "Too deep already for a mine here.");
                return;
            }
            for (int z = 18; z <= Workplaces.GALLERY_END; z++) {
                for (int x = -4; x <= 4; x += 8) {
                    BlockPos p = Workplaces.local(origin, facing, x, -9, z);
                    if (!town.chunks.contains(new ChunkPos(p).toLong())) {
                        Towns.say(player, "The mine tunnels would leave your claim. Turn it or move it.");
                        return;
                    }
                }
            }
        }
        if (!pay(player, town, design, plan, order.emeralds())) return;
        town.builds.add(new TownData.Build(design.ordinal(), origin.asLong(), end.asLong(), order.facing(), 0, premade ? order.structure() : ""));
        Towns.data(level.getServer()).setDirty();
    }

    /** Only natural terrain may be cleared, so builders never wreck your own builds. */
    static boolean clearable(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (level.getBlockEntity(pos) != null) return false;
        return state.isAir() || state.canBeReplaced() || state.is(BlockTags.DIRT) || state.is(BlockTags.SAND)
                || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.LEAVES)
                || state.is(BlockTags.LOGS) || state.is(BlockTags.SNOW) || state.is(BlockTags.SMALL_FLOWERS)
                || state.is(Blocks.GRAVEL) || state.is(Blocks.SANDSTONE) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.DIRT_PATH) || state.is(Blocks.COBBLESTONE)
                || state.is(BlockTags.COAL_ORES) || state.is(BlockTags.IRON_ORES) || state.is(BlockTags.COPPER_ORES)
                || state.is(BlockTags.GOLD_ORES) || state.is(BlockTags.REDSTONE_ORES)
                || state.is(BlockTags.LAPIS_ORES) || state.is(BlockTags.DIAMOND_ORES)
                || state.is(BlockTags.EMERALD_ORES) || state.is(Blocks.CLAY);
    }

    private static boolean pay(Player player, TownData.Town town, Design design, List<Design.Placement> plan,
                               boolean useEmeralds) {
        if (player.hasInfiniteMaterials()) {
            Towns.say(player, design.label + " ordered.");
            return true;
        }
        Cost cost = cost(design, plan);
        if (useEmeralds) {
            if (count(player, Items.EMERALD) + town.storage.get(Job.MERCHANT.ordinal()) < cost.emeralds()) {
                Towns.say(player, "Needs " + cost.emeralds() + " emeralds.");
                return false;
            }
            take(player, town, Items.EMERALD, Job.MERCHANT, cost.emeralds());
        } else {
            Item base = cost.dirt() ? Items.DIRT : Items.COBBLESTONE;
            int haveStone = count(player, base) + (cost.dirt() ? 0 : town.storage.get(Job.MINER.ordinal()));
            int haveLogs = count(player, Items.OAK_LOG) + town.storage.get(Job.LUMBERJACK.ordinal());
            if (haveStone < cost.stone() || haveLogs < cost.logs()) {
                Towns.say(player, "Not enough materials.");
                return false;
            }
            take(player, town, base, cost.dirt() ? null : Job.MINER, cost.stone());
            take(player, town, Items.OAK_LOG, Job.LUMBERJACK, cost.logs());
        }
        Towns.say(player, design.label + " ordered.");
        return true;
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

            boolean premade = Design.byIndex(build.design) == Design.STRUCTURE;
            List<Design.Placement> plan = PLANS.get(build);
            if (plan == null) {
                Direction facing = Direction.from2DDataValue(build.facing);
                if (premade) {
                    Structures.Loaded loaded = Structures.load(server, build.structure);
                    plan = loaded == null ? List.of() : Structures.arrange(loaded, origin, facing);
                } else {
                    plan = Design.byIndex(build.design).plan(level, origin, end, facing);
                }
                // Paths follow the ground as it is, so they are worked out afresh.
                if (!Design.byIndex(build.design).isPath()) PLANS.put(build, plan);
            }
            // Big buildings would take forever at the normal pace.
            if (premade) speed *= 4;
            boolean path = Design.byIndex(build.design).isPath();
            BlockState last = null;
            BlockPos lastPos = null;
            while (speed > 0 && build.progress < plan.size()) {
                Design.Placement p = plan.get(build.progress++);
                BlockState current = level.getBlockState(p.pos());
                if (current == p.state() || (!path && !clearable(level, p.pos()))) continue;
                if (level.getBlockEntity(p.pos()) != null) continue;
                if (premade) level.setBlock(p.pos(), p.state(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                else place(level, p);
                if (!path && !p.state().isAir()) support(level, p.pos(), origin.getY());
                last = p.state();
                lastPos = p.pos();
                speed--;
            }
            if (last != null && !last.isAir()) {
                level.playSound(null, lastPos, last.getSoundType().getPlaceSound(), SoundSource.BLOCKS, 0.6F, 1.0F);
            }
            if (build.progress >= plan.size()) {
                if (Design.byIndex(build.design) == Design.MINE) {
                    town.mines.add(new TownData.Mine(build.origin, build.facing, 0, ""));
                }
                town.builds.remove(0);
            }
            data.setDirty();
        }
    }

    private static void place(ServerLevel level, Design.Placement p) {
        BlockState state = p.state();
        if (state.is(BlockTags.BEDS) || state.is(BlockTags.DOORS) || state.is(Blocks.RAIL)) {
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
