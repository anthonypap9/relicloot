package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;

public final class Towns {
    private static final int PAYDAY_TICKS = 6000;
    private static final int MAX_STORED = 640;

    private Towns() {}

    public static TownData data(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TownData.TYPE);
    }

    public static TownData.Town townOf(MinecraftServer server, UUID owner) {
        return owner == null ? null : data(server).towns.get(owner.toString());
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (server.getTickCount() % PAYDAY_TICKS == 0) payday(server);
            if (server.getTickCount() % 20 == 0) showBorders(server);
        });
        PlayerBlockBreakEvents.BEFORE.register((world, player, pos, state, blockEntity) -> {
            if (!(world instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return true;
            if (!mayBuild(level, player, pos)) return false;
            return !state.is(RelicLoot.TOWN_HALL) || removeHall(level, player, pos);
        });
        UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (!(world instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) {
                return InteractionResult.PASS;
            }
            return mayBuild(level, player, hit.getBlockPos()) ? InteractionResult.PASS : InteractionResult.FAIL;
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
                Commands.literal("relicloot").requires(source -> source.hasPermission(2))
                        .then(Commands.literal("payday").executes(context -> {
                            payday(context.getSource().getServer());
                            return 1;
                        }))));
    }

    /** Other players can't build in your claim. */
    private static boolean mayBuild(ServerLevel level, Player player, BlockPos pos) {
        String owner = data(level.getServer()).ownerOfChunk(new ChunkPos(pos).toLong());
        return owner == null || owner.equals(player.getUUID().toString()) || player.hasInfiniteMaterials();
    }

    private static boolean removeHall(ServerLevel level, Player player, BlockPos pos) {
        TownData data = data(level.getServer());
        String key = player.getUUID().toString();
        TownData.Town town = data.towns.get(key);
        if (town == null || town.hall != pos.asLong()) return true;
        if (!town.members.isEmpty()) {
            say(player, "Dismiss your citizens before removing the town hall.");
            return false;
        }
        data.towns.remove(key);
        data.setDirty();
        say(player, "Your town has been disbanded.");
        return true;
    }

    public static boolean found(ServerLevel level, Player player, BlockPos pos) {
        TownData data = data(level.getServer());
        String key = player.getUUID().toString();
        long chunk = new ChunkPos(pos).toLong();
        if (level.dimension() != Level.OVERWORLD) {
            say(player, "Towns can only be founded in the Overworld.");
        } else if (data.towns.containsKey(key)) {
            say(player, "You already have a town.");
        } else if (data.ownerOfChunk(chunk) != null) {
            say(player, "This chunk is already claimed.");
        } else {
            TownData.Town town = new TownData.Town(pos.asLong(), List.of(chunk), java.util.Map.of(), List.of(), List.of(), List.of(), List.of());
            data.towns.put(key, town);
            claimAround(data, town);
            data.setDirty();
            say(player, "Town founded. Place beds, then hire settlers.");
            return true;
        }
        return false;
    }

    /** The 3x3 chunks around the town hall come free, unless someone else owns them. */
    private static void claimAround(TownData data, TownData.Town town) {
        ChunkPos centre = new ChunkPos(BlockPos.of(town.hall));
        for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
                long chunk = new ChunkPos(centre.x + x, centre.z + z).toLong();
                if (data.ownerOfChunk(chunk) == null) town.chunks.add(chunk);
            }
        }
    }

    public static boolean claim(ServerLevel level, Player player, BlockPos pos) {
        TownData data = data(level.getServer());
        TownData.Town town = townOf(level.getServer(), player.getUUID());
        ChunkPos chunk = new ChunkPos(pos);
        if (town == null || level.dimension() != Level.OVERWORLD) {
            say(player, "Found a town first.");
        } else if (data.ownerOfChunk(chunk.toLong()) != null) {
            say(player, "This chunk is already claimed.");
        } else if (town.chunks.stream().map(ChunkPos::new)
                .noneMatch(c -> Math.abs(c.x - chunk.x) + Math.abs(c.z - chunk.z) == 1)) {
            say(player, "You can only claim chunks next to your town.");
        } else {
            town.chunks.add(chunk.toLong());
            data.setDirty();
            say(player, "Chunk claimed. Your town now has " + town.chunks.size() + ".");
            return true;
        }
        return false;
    }

    /** One citizen per bed. Counted around the town hall's height. */
    public static int beds(ServerLevel level, TownData.Town town) {
        int hallY = BlockPos.of(town.hall).getY();
        int beds = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (long key : town.chunks) {
            ChunkPos chunk = new ChunkPos(key);
            for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
                for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                    for (int y = hallY - 12; y <= hallY + 24; y++) {
                        BlockState state = level.getBlockState(pos.set(x, y, z));
                        if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD) beds++;
                    }
                }
            }
        }
        return beds;
    }

    private static void payday(MinecraftServer server) {
        TownData data = data(server);
        for (TownData.Town town : data.towns.values()) {
            for (TownData.Member member : town.members.values()) {
                Job job = Job.byIndex(member.job);
                if (job == Job.NONE) continue;
                // Everyone with a job pays 1 emerald of tax.
                store(town, Job.MERCHANT, 1);
                // Farmers with fields and miners with mines deliver real items instead.
                boolean worksOnSite = (job == Job.FARMER && !town.fields.isEmpty())
                        || (job == Job.MINER && !town.mines.isEmpty());
                if (job.produces != net.minecraft.world.item.Items.AIR && !worksOnSite) {
                    store(town, job, 1 + member.stats.get(job.stat) / (job == Job.MERCHANT ? 4 : 2));
                }
                if (++member.work % 6 == 0) {
                    member.stats.set(job.stat, Math.min(10, member.stats.get(job.stat) + 1));
                }
            }
        }
        data.setDirty();
    }

    private static void store(TownData.Town town, Job job, int amount) {
        town.storage.set(job.ordinal(), Math.min(MAX_STORED, town.storage.get(job.ordinal()) + amount));
    }

    public static void collect(ServerLevel level, Player player) {
        TownData.Town town = townOf(level.getServer(), player.getUUID());
        if (town == null) return;
        claimAround(data(level.getServer()), town);
        List<String> got = new ArrayList<>();
        for (Job job : Job.values()) {
            int amount = town.storage.get(job.ordinal());
            if (amount <= 0 || job.produces == net.minecraft.world.item.Items.AIR) continue;
            got.add(amount + " " + new ItemStack(job.produces).getHoverName().getString());
            while (amount > 0) {
                ItemStack stack = new ItemStack(job.produces, Math.min(64, amount));
                amount -= stack.getCount();
                if (!player.getInventory().add(stack)) player.drop(stack, false);
            }
            town.storage.set(job.ordinal(), 0);
        }
        data(level.getServer()).setDirty();
        player.displayClientMessage(Component.literal("Town: " + town.chunks.size() + " chunks, "
                + town.members.size() + " citizens, " + beds(level, town) + " beds. "
                + (got.isEmpty() ? "Nothing to collect yet." : "Collected " + String.join(", ", got) + ".")), false);
    }

    /** Holding a Claim Deed outlines your land. */
    private static void showBorders(MinecraftServer server) {
        for (ServerPlayer player : server.overworld().players()) {
            if (player.getMainHandItem().is(RelicLoot.FIELD_MARKER)) {
                TownData.Town own = townOf(server, player.getUUID());
                if (own != null) Workplaces.showFields(player, own);
                continue;
            }
            if (!player.getMainHandItem().is(RelicLoot.CLAIM_DEED)) continue;
            TownData.Town town = townOf(server, player.getUUID());
            if (town == null) continue;
            ServerLevel level = server.overworld();
            double y = player.getY() + 0.5;
            for (long key : town.chunks) {
                ChunkPos c = new ChunkPos(key);
                int x = c.getMinBlockX();
                int z = c.getMinBlockZ();
                for (int i = 0; i <= 16; i += 2) {
                    if (!town.chunks.contains(new ChunkPos(c.x, c.z - 1).toLong())) dot(level, x + i, y, z);
                    if (!town.chunks.contains(new ChunkPos(c.x, c.z + 1).toLong())) dot(level, x + i, y, z + 16);
                    if (!town.chunks.contains(new ChunkPos(c.x - 1, c.z).toLong())) dot(level, x, y, z + i);
                    if (!town.chunks.contains(new ChunkPos(c.x + 1, c.z).toLong())) dot(level, x + 16, y, z + i);
                }
            }
        }
    }

    private static void dot(ServerLevel level, double x, double y, double z) {
        level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, y, z, 1, 0, 0, 0, 0);
    }

    static void say(Player player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }
}
