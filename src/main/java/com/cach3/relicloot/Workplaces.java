package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.MinecartChest;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Farm fields, and mines with their chest carts. */
public final class Workplaces {
    public static final int GALLERY_END = 34;
    private static final int MAX_SIDE = 24;
    private static final double TOP = 2.0;
    private static final double BOTTOM = 16.0;

    /** Where each cart is on its track. Not saved: a cart just restarts from the bottom. */
    private static class Trip {
        double t = BOTTOM;
        int direction;
        int idle;
    }

    private static final Map<Long, Trip> TRIPS = new HashMap<>();

    private Workplaces() {}

    public static BlockPos local(BlockPos origin, Direction forward, int x, int y, int z) {
        return origin.relative(forward.getClockWise(), x).relative(forward, z).above(y);
    }

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(Workplaces::tick);
    }

    // ---- fields

    public static void addField(ServerLevel level, Player player, BlockPos a, BlockPos b) {
        TownData.Town town = Towns.townOf(level.getServer(), player.getUUID());
        if (town == null) {
            Towns.say(player, "Found a town first.");
            return;
        }
        BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), a.getY(), Math.min(a.getZ(), b.getZ()));
        BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), a.getY(), Math.max(a.getZ(), b.getZ()));
        if (max.getX() - min.getX() >= MAX_SIDE || max.getZ() - min.getZ() >= MAX_SIDE) {
            Towns.say(player, "Fields can be up to 24 blocks wide.");
            return;
        }
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                if (!town.chunks.contains(new ChunkPos(new BlockPos(x, 0, z)).toLong())) {
                    Towns.say(player, "The whole field has to be inside your claim.");
                    return;
                }
            }
        }
        town.fields.add(new TownData.Field(min.asLong(), max.asLong()));
        Towns.data(level.getServer()).setDirty();
        // A barrel beside the first corner takes the harvest.
        BlockPos barrel = barrelFor(min);
        if (level.getBlockState(barrel).canBeReplaced()) level.setBlock(barrel, Blocks.BARREL.defaultBlockState(), 3);
        Towns.say(player, "Field marked. Farmers will work it.");
    }

    private static BlockPos barrelFor(BlockPos min) {
        return min.offset(-1, 1, -1);
    }

    public static void removeField(ServerLevel level, Player player, BlockPos pos) {
        TownData.Town town = Towns.townOf(level.getServer(), player.getUUID());
        if (town == null) return;
        boolean removed = town.fields.removeIf(f -> {
            BlockPos min = BlockPos.of(f.min);
            BlockPos max = BlockPos.of(f.max);
            return pos.getX() >= min.getX() && pos.getX() <= max.getX()
                    && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
        });
        Towns.data(level.getServer()).setDirty();
        Towns.say(player, removed ? "Field removed." : "No field there.");
    }

    /** The next spot in a farmer's field that needs attention, or null. */
    public static BlockPos farmTarget(ServerLevel level, TownData.Town town, int worker, BlockPos from) {
        if (town.fields.isEmpty()) return null;
        TownData.Field field = town.fields.get(worker % town.fields.size());
        BlockPos min = BlockPos.of(field.min);
        BlockPos max = BlockPos.of(field.max);
        if (!level.isLoaded(min) || !level.isLoaded(max)) return null;
        BlockPos best = null;
        List<BlockPos> young = new java.util.ArrayList<>();
        for (int x = min.getX(); x <= max.getX(); x++) {
            for (int z = min.getZ(); z <= max.getZ(); z++) {
                BlockPos p = soil(level, x, min.getY(), z);
                if (p == null) continue;
                if (needsWork(level, p)) {
                    if (best == null || p.distSqr(from) < best.distSqr(from)) best = p;
                } else if (level.getBlockState(p.above()).getBlock() instanceof CropBlock) {
                    young.add(p);
                }
            }
        }
        // Nothing to till, plant or harvest: look after what is growing.
        if (best == null && !young.isEmpty()) best = young.get(level.getRandom().nextInt(young.size()));
        return best;
    }

    /** The farmable block in a column, a few blocks above or below the marked height. */
    private static BlockPos soil(ServerLevel level, int x, int y, int z) {
        for (int dy = 4; dy >= -4; dy--) {
            BlockPos p = new BlockPos(x, y + dy, z);
            BlockState state = level.getBlockState(p);
            BlockState above = level.getBlockState(p.above());
            if ((state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK))
                    && (above.getBlock() instanceof CropBlock || above.canBeReplaced())) {
                return p;
            }
        }
        return null;
    }

    private static boolean needsWork(ServerLevel level, BlockPos ground) {
        BlockState soil = level.getBlockState(ground);
        BlockState above = level.getBlockState(ground.above());
        if (above.getBlock() instanceof CropBlock crop) return crop.isMaxAge(above);
        boolean open = above.isAir() || (above.canBeReplaced() && above.getFluidState().isEmpty());
        return open && (soil.is(Blocks.FARMLAND) || soil.is(Blocks.DIRT) || soil.is(Blocks.GRASS_BLOCK));
    }

    /** Till, plant or harvest one spot. */
    public static void farm(ServerLevel level, TownData.Town town, int worker, BlockPos ground) {
        BlockState above = level.getBlockState(ground.above());
        if (above.getBlock() instanceof CropBlock young && !young.isMaxAge(above)) {
            level.setBlock(ground.above(), young.getStateForAge(young.getAge(above) + 1), 3);
            level.playSound(null, ground, net.minecraft.sounds.SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 0.4F, 1.0F);
            return;
        }
        if (!needsWork(level, ground)) return;
        BlockState wet = Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7);
        if (above.getBlock() instanceof CropBlock crop) {
            BlockPos barrel = barrelFor(BlockPos.of(town.fields.get(worker % town.fields.size()).min));
            for (ItemStack drop : Block.getDrops(above, level, ground.above(), null)) {
                deposit(level, barrel, drop);
            }
            level.setBlock(ground.above(), crop.getStateForAge(0), 3);
        } else if (level.getBlockState(ground).is(Blocks.FARMLAND)) {
            level.setBlock(ground, wet, 2);
            level.setBlock(ground.above(), Blocks.WHEAT.defaultBlockState(), 3);
        } else {
            level.setBlock(ground.above(), Blocks.AIR.defaultBlockState(), 3);
            level.setBlock(ground, wet, 3);
        }
        level.playSound(null, ground, net.minecraft.sounds.SoundEvents.HOE_TILL, SoundSource.BLOCKS, 0.5F, 1.0F);
    }

    /** Into the container at pos; drops on the ground if it is gone or full. */
    private static void deposit(ServerLevel level, BlockPos pos, ItemStack stack) {
        if (level.getBlockEntity(pos) instanceof Container container) {
            stack = HopperBlockEntity.addItem(null, container, stack, null);
        }
        if (!stack.isEmpty()) Block.popResource(level, pos.above(), stack);
    }

    // ---- mines

    /** Where a miner should stand: at the working face. */
    public static BlockPos mineFace(TownData.Town town, int worker) {
        if (town.mines.isEmpty()) return null;
        TownData.Mine mine = town.mines.get(worker % town.mines.size());
        int z = Math.min(GALLERY_END, 18 + mine.progress / 27);
        return local(BlockPos.of(mine.origin), Direction.from2DDataValue(mine.facing),
                worker % 3 - 1, -9, Math.max(16, z - 1));
    }

    private static void tick(MinecraftServer server) {
        ServerLevel level = server.overworld();
        TownData data = Towns.data(server);
        for (TownData.Town town : data.towns.values()) {
            if (town.mines.isEmpty()) continue;
            int miners = (int) town.members.values().stream().filter(m -> m.job == Job.MINER.ordinal()).count();
            for (int i = 0; i < town.mines.size(); i++) {
                int here = miners / town.mines.size() + (i < miners % town.mines.size() ? 1 : 0);
                run(level, data, town.mines.get(i), here);
            }
        }
    }

    private static void run(ServerLevel level, TownData data, TownData.Mine mine, int miners) {
        BlockPos origin = BlockPos.of(mine.origin);
        Direction forward = Direction.from2DDataValue(mine.facing);
        BlockPos top = local(origin, forward, 1, 1, 2);
        BlockPos bottom = local(origin, forward, 1, -9, 16);
        if (!level.isPositionEntityTicking(top) || !level.isPositionEntityTicking(bottom)) return;

        Trip trip = TRIPS.computeIfAbsent(mine.origin, k -> new Trip());
        MinecartChest cart = null;
        if (!mine.cart.isEmpty()) {
            Entity found = level.getEntity(UUID.fromString(mine.cart));
            if (found instanceof MinecartChest chest) cart = chest;
        }
        if (cart == null) {
            // Wait a moment after loading so an existing cart has time to appear.
            if (++trip.idle < 100) return;
            cart = EntityType.CHEST_MINECART.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (cart == null) return;
            trip.t = BOTTOM;
            trip.direction = 0;
            trip.idle = 0;
            moveCart(cart, origin, forward, trip.t);
            level.addFreshEntity(cart);
            mine.cart = cart.getUUID().toString();
            data.setDirty();
        }

        if (trip.direction == 0) {
            if (miners > 0 && level.getGameTime() % Math.max(10, 60 / miners) == 0) dig(level, data, mine, cart);
            int load = 0;
            for (int i = 0; i < cart.getContainerSize(); i++) load += cart.getItem(i).getCount();
            trip.idle = load > 0 ? trip.idle + 1 : 0;
            if (load >= 32 || trip.idle > 1200) trip.direction = -1;
        } else {
            trip.t += trip.direction * 0.15;
            if (trip.direction < 0 && trip.t <= TOP) {
                trip.t = TOP;
                unload(level, origin, forward, cart);
                trip.direction = 1;
            } else if (trip.direction > 0 && trip.t >= BOTTOM) {
                trip.t = BOTTOM;
                trip.direction = 0;
                trip.idle = 0;
            }
        }
        moveCart(cart, origin, forward, trip.t);
    }

    private static void moveCart(MinecartChest cart, BlockPos origin, Direction forward, double t) {
        double height = t <= 4.5 ? 1 : t >= 14.5 ? -9 : 1 - (t - 4.5);
        Vec3 base = Vec3.atBottomCenterOf(local(origin, forward, 1, 0, 0));
        cart.setPos(base.x + forward.getStepX() * t, base.y + height + 0.0625, base.z + forward.getStepZ() * t);
        cart.setDeltaMovement(Vec3.ZERO);
    }

    private static void unload(ServerLevel level, BlockPos origin, Direction forward, MinecartChest cart) {
        for (int i = 0; i < cart.getContainerSize(); i++) {
            ItemStack stack = cart.getItem(i);
            for (int x = -3; x <= -2 && !stack.isEmpty(); x++) {
                for (int z = 1; z <= 3 && !stack.isEmpty(); z++) {
                    if (level.getBlockEntity(local(origin, forward, x, 1, z)) instanceof Container chest) {
                        stack = HopperBlockEntity.addItem(null, chest, stack, null);
                    }
                }
            }
            // Anything that doesn't fit stays in the cart.
            cart.setItem(i, stack);
        }
    }

    /** Takes one block from the gallery. Once it is dug out, miners keep turning up finds in the walls. */
    private static void dig(ServerLevel level, TownData data, TownData.Mine mine, Container cart) {
        BlockPos origin = BlockPos.of(mine.origin);
        Direction forward = Direction.from2DDataValue(mine.facing);
        int slices = GALLERY_END - 17;
        for (int tries = 0; tries < 30 && mine.progress < slices * 27; tries++) {
            int n = mine.progress++;
            data.setDirty();
            BlockPos pos = local(origin, forward, n % 9 - 4, -9 + (n / 9) % 3, 18 + n / 27);
            for (Direction side : Direction.values()) {
                // Never open a hole into water or lava.
                if (!level.getFluidState(pos.relative(side)).isEmpty()) {
                    level.setBlock(pos.relative(side), Blocks.COBBLESTONE.defaultBlockState(), 3);
                }
            }
            if (n % 162 == 85) level.setBlock(pos.below(), Blocks.LANTERN.defaultBlockState(), 3);
            BlockState state = level.getBlockState(pos);
            if (state.isAir() || state.is(Blocks.LANTERN) || !Construction.clearable(level, pos)) continue;
            for (ItemStack drop : Block.getDrops(state, level, pos, null, null, new ItemStack(Items.IRON_PICKAXE))) {
                HopperBlockEntity.addItem(null, cart, drop, null);
            }
            level.destroyBlock(pos, false);
            return;
        }
        if (mine.progress >= slices * 27) {
            float roll = level.getRandom().nextFloat();
            ItemStack find = new ItemStack(roll < 0.70F ? Items.COBBLESTONE : roll < 0.85F ? Items.COAL
                    : roll < 0.95F ? Items.RAW_IRON : roll < 0.985F ? Items.RAW_GOLD : Items.DIAMOND);
            HopperBlockEntity.addItem(null, cart, find, null);
        }
    }

    /** Holding the Field Marker outlines your fields. */
    public static void showFields(ServerPlayer player, TownData.Town town) {
        ServerLevel level = player.level();
        for (TownData.Field field : town.fields) {
            BlockPos min = BlockPos.of(field.min);
            BlockPos max = BlockPos.of(field.max);
            for (int x = min.getX(); x <= max.getX() + 1; x++) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, min.getY() + 1.2, min.getZ(), 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, x, min.getY() + 1.2, max.getZ() + 1, 1, 0, 0, 0, 0);
            }
            for (int z = min.getZ(); z <= max.getZ() + 1; z++) {
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, min.getX(), min.getY() + 1.2, z, 1, 0, 0, 0, 0);
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, max.getX() + 1, min.getY() + 1.2, z, 1, 0, 0, 0, 0);
            }
        }
    }
}
