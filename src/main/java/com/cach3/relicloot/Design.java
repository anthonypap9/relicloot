package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Everything a builder knows how to make. Plans are generated from code, so only a few numbers are saved. */
public enum Design {
    DIRT_PATH("Dirt path", 2),
    PAVEMENT("Cobbled pavement", 4),
    LAMP_POST("Lamp post", 2),
    BENCH("Bench", 2),
    FLOWER_BED("Flower bed", 3),
    FOUNTAIN("Fountain", 12),
    HOUSE("House with 2 beds", 24),
    KEEP("Castle keep", 128),
    MINE("Mine with cart track", 32),
    STRUCTURE("Premade structure", 0);

    public final String label;
    /** Emerald price. Paths charge this per 16 blocks of length. */
    public final int emeralds;

    Design(String label, int emeralds) {
        this.label = label;
        this.emeralds = emeralds;
    }

    public boolean isPath() {
        return this == DIRT_PATH || this == PAVEMENT;
    }

    public static Design byIndex(int index) {
        return values()[Math.floorMod(index, values().length)];
    }

    public record Placement(BlockPos pos, BlockState state) {}

    /** Local space: x to the right, y up (0 replaces the ground), z away from the player. */
    private static class Sketch {
        final List<Placement> list = new ArrayList<>();
        final java.util.Map<BlockPos, BlockState> blocks = new java.util.LinkedHashMap<>();
        final BlockPos origin;
        final Direction forward;
        final Direction right;

        Sketch(BlockPos origin, Direction forward) {
            this.origin = origin;
            this.forward = forward;
            this.right = forward.getClockWise();
        }

        BlockPos at(int x, int y, int z) {
            return origin.relative(right, x).relative(forward, z).above(y);
        }

        void set(int x, int y, int z, BlockState state) {
            blocks.put(at(x, y, z), state);
        }

        void box(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
            for (int y = y1; y <= y2; y++) {
                for (int x = x1; x <= x2; x++) {
                    for (int z = z1; z <= z2; z++) set(x, y, z, state);
                }
            }
        }

        /** Only the sides of a rectangle. */
        void ring(int x1, int y1, int z1, int x2, int y2, int z2, BlockState state) {
            for (int y = y1; y <= y2; y++) {
                for (int x = x1; x <= x2; x++) {
                    set(x, y, z1, state);
                    set(x, y, z2, state);
                }
                for (int z = z1; z <= z2; z++) {
                    set(x1, y, z, state);
                    set(x2, y, z, state);
                }
            }
        }

        void bed(int x, int y, int z) {
            BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, forward);
            set(x, y, z, bed.setValue(BedBlock.PART, BedPart.FOOT));
            set(x, y, z + 1, bed.setValue(BedBlock.PART, BedPart.HEAD));
        }

        void door(int x, int y, int z) {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, forward);
            set(x, y, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER));
            set(x, y + 1, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        }
    }

    public List<Placement> plan(Level level, BlockPos origin, BlockPos end, Direction forward) {
        Sketch s = new Sketch(origin, forward);
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockState cobble = Blocks.COBBLESTONE.defaultBlockState();
        BlockState brick = Blocks.STONE_BRICKS.defaultBlockState();
        BlockState wall = Blocks.STONE_BRICK_WALL.defaultBlockState();
        BlockState lantern = Blocks.LANTERN.defaultBlockState();
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        BlockState fence = Blocks.OAK_FENCE.defaultBlockState();

        switch (this) {
            case DIRT_PATH, PAVEMENT -> path(level, s, origin, end);
            case LAMP_POST -> {
                s.set(0, 0, 0, cobble);
                s.box(0, 1, 0, 0, 3, 0, fence);
                s.set(0, 4, 0, lantern);
            }
            case BENCH -> {
                // Seats face back toward the player.
                BlockState seat = Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, forward);
                s.box(-2, 0, 0, 2, 0, 0, cobble);
                s.box(-1, 1, 0, 1, 1, 0, seat);
                s.set(-2, 1, 0, fence);
                s.set(2, 1, 0, fence);
            }
            case FLOWER_BED -> {
                s.box(-2, 0, 0, 2, 0, 2, Blocks.GRASS_BLOCK.defaultBlockState());
                s.ring(-3, 0, -1, 3, 0, 3, brick);
                for (int x = -2; x <= 2; x++) {
                    for (int z = 0; z <= 2; z++) {
                        BlockState flower = switch (Math.floorMod(x + z * 2, 3)) {
                            case 0 -> Blocks.POPPY.defaultBlockState();
                            case 1 -> Blocks.DANDELION.defaultBlockState();
                            default -> Blocks.CORNFLOWER.defaultBlockState();
                        };
                        s.set(x, 1, z, flower);
                    }
                }
            }
            case FOUNTAIN -> {
                s.box(-3, 0, 0, 3, 0, 6, brick);
                s.ring(-3, 1, 0, 3, 1, 6, brick);
                s.box(-2, 1, 1, 2, 1, 5, Blocks.WATER.defaultBlockState());
                s.box(0, 1, 3, 0, 3, 3, brick);
                s.set(0, 4, 3, wall);
                s.set(0, 5, 3, lantern);
            }
            case HOUSE -> {
                s.box(-3, 1, 0, 3, 6, 6, air);
                s.box(-3, 0, 0, 3, 0, 6, cobble);
                s.box(-2, 0, 1, 2, 0, 5, planks);
                s.ring(-3, 1, 0, 3, 3, 6, planks);
                for (int x : new int[]{-3, 3}) {
                    for (int z : new int[]{0, 6}) s.box(x, 1, z, x, 3, z, log);
                }
                for (int x : new int[]{-3, 3}) s.set(x, 2, 3, Blocks.GLASS_PANE.defaultBlockState());
                for (int x : new int[]{-1, 1}) s.set(x, 2, 6, Blocks.GLASS_PANE.defaultBlockState());
                s.box(-3, 4, 0, 3, 4, 6, Blocks.SPRUCE_PLANKS.defaultBlockState());
                s.box(-2, 5, 1, 2, 5, 5, Blocks.SPRUCE_PLANKS.defaultBlockState());
                s.door(0, 1, 0);
                s.bed(-2, 1, 4);
                s.bed(2, 1, 4);
                s.set(0, 1, 5, lantern);
            }
            case MINE -> {
                BlockState step = Blocks.COBBLESTONE_STAIRS.defaultBlockState()
                        .setValue(StairBlock.FACING, forward.getOpposite());
                BlockState flat = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE,
                        forward.getAxis() == Direction.Axis.Z ? RailShape.NORTH_SOUTH : RailShape.EAST_WEST);
                BlockState slope = Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE,
                        switch (forward.getOpposite()) {
                            case NORTH -> RailShape.ASCENDING_NORTH;
                            case SOUTH -> RailShape.ASCENDING_SOUTH;
                            case EAST -> RailShape.ASCENDING_EAST;
                            default -> RailShape.ASCENDING_WEST;
                        });
                // Surface platform with the storage chests.
                s.box(-3, 1, 0, 3, 3, 4, air);
                s.box(-3, 0, 0, 3, 0, 4, cobble);
                for (int x = -3; x <= -2; x++) {
                    for (int z = 1; z <= 3; z++) s.set(x, 1, z, Blocks.CHEST.defaultBlockState());
                }
                s.box(3, 1, 0, 3, 2, 0, fence);
                s.set(3, 3, 0, lantern);
                s.box(1, 1, 2, 1, 1, 4, flat);
                // Ten steps down, with the track beside them.
                for (int i = 0; i < 10; i++) {
                    int z = 5 + i;
                    s.box(-1, 1 - i, z, 1, 3 - i, z, air);
                    s.box(-1, -i - 1, z, 1, -i - 1, z, cobble);
                    s.box(-1, -i, z, 0, -i, z, step);
                    s.set(1, -i, z, slope);
                }
                s.box(-2, -9, 15, 2, -6, 17, air);
                s.box(-2, -10, 15, 2, -10, 17, cobble);
                s.box(1, -9, 15, 1, -9, 17, flat);
                s.set(-2, -9, 15, lantern);
                s.set(-2, -9, 17, lantern);
            }
            case KEEP -> {
                s.box(-7, 1, 0, 7, 10, 14, air);
                s.box(-7, 0, 0, 7, 0, 14, brick);
                s.ring(-7, 1, 0, 7, 6, 14, brick);
                for (int i = -6; i <= 6; i += 2) {
                    s.set(i, 7, 0, wall);
                    s.set(i, 7, 14, wall);
                    s.set(-7, 7, i + 7, wall);
                    s.set(7, 7, i + 7, wall);
                }
                for (int x : new int[]{-7, 5}) {
                    for (int z : new int[]{0, 12}) {
                        s.ring(x, 1, z, x + 2, 9, z + 2, brick);
                        for (int dx = 0; dx <= 2; dx += 2) {
                            for (int dz = 0; dz <= 2; dz += 2) s.set(x + dx, 10, z + dz, wall);
                        }
                        s.set(x + 1, 9, z + 1, brick);
                        s.set(x + 1, 10, z + 1, lantern);
                    }
                }
                s.box(-1, 1, 0, 1, 4, 0, air);
                s.box(-1, 0, 0, 1, 0, 10, Blocks.POLISHED_ANDESITE.defaultBlockState());
                s.box(0, 1, 1, 0, 1, 10, Blocks.RED_CARPET.defaultBlockState());
                s.box(-2, 1, 11, 2, 1, 12, Blocks.POLISHED_ANDESITE.defaultBlockState());
                s.set(0, 2, 12, Blocks.QUARTZ_STAIRS.defaultBlockState().setValue(StairBlock.FACING, forward));
                s.set(-1, 2, 12, lantern);
                s.set(1, 2, 12, lantern);
                for (int z : new int[]{4, 8}) {
                    for (int x : new int[]{-3, 3}) {
                        s.box(x, 1, z, x, 3, z, wall);
                        s.set(x, 4, z, lantern);
                    }
                }
            }
        }
        s.blocks.forEach((pos, state) -> s.list.add(new Placement(pos, state)));
        // Bottom up, with anything that needs support or would spill placed last.
        s.list.sort(Comparator.comparingInt((Placement p) -> late(p.state()) ? 1 : 0)
                .thenComparingInt(p -> p.pos().getY()));
        return s.list;
    }

    private static boolean late(BlockState state) {
        return state.is(Blocks.WATER) || state.is(Blocks.LANTERN) || state.is(Blocks.RED_CARPET)
                || state.is(BlockTags.BEDS) || state.is(BlockTags.DOORS) || state.is(BlockTags.SMALL_FLOWERS) || state.is(Blocks.RAIL);
    }

    private void path(Level level, Sketch s, BlockPos from, BlockPos to) {
        int dx = to.getX() - from.getX();
        int dz = to.getZ() - from.getZ();
        int steps = Math.max(1, Math.max(Math.abs(dx), Math.abs(dz)));
        boolean alongX = Math.abs(dx) >= Math.abs(dz);
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int i = 0; i <= steps; i++) {
            int x = from.getX() + Math.round(dx * (float) i / steps);
            int z = from.getZ() + Math.round(dz * (float) i / steps);
            for (int side = -1; side <= 1; side++) {
                int px = alongX ? x : x + side;
                int pz = alongX ? z + side : z;
                BlockPos ground = ground(level, px, Math.max(from.getY(), to.getY()) + 6, pz);
                if (ground == null || !seen.add(ground.asLong())) continue;
                BlockState state = this == DIRT_PATH
                        ? Blocks.DIRT_PATH.defaultBlockState()
                        : ((px * 7 + pz * 13) & 3) == 0 ? Blocks.STONE_BRICKS.defaultBlockState()
                        : Blocks.COBBLESTONE.defaultBlockState();
                s.list.add(new Placement(ground, state));
            }
        }
    }

    private static BlockPos ground(Level level, int x, int top, int z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = top; y > top - 16; y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            if (state.blocksMotion() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) return pos.immutable();
        }
        return null;
    }
}
