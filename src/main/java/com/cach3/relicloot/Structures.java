package com.cach3.relicloot;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Premade buildings: the game's own village houses, plus .nbt, .schem and .litematic files
 * dropped into config/relicloot/schematics.
 */
public final class Structures {
    private static final int MAX_SIDE = 48;
    private static final int MAX_BLOCKS = 20000;
    private static final Map<String, Loaded> CACHE = new HashMap<>();

    public record Entry(BlockPos pos, BlockState state) {}

    public record Loaded(Vec3i size, List<Entry> blocks) {}

    private Structures() {}

    public static Path folder() {
        return FabricLoader.getInstance().getConfigDir().resolve("relicloot").resolve("schematics");
    }

    public static void init() {
        try {
            Files.createDirectories(folder());
        } catch (IOException ignored) {
            // The browser still lists the game's own structures.
        }
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> CACHE.clear());
        PayloadTypeRegistry.playC2S().register(StructurePayloads.ListRequest.TYPE, StructurePayloads.ListRequest.CODEC);
        PayloadTypeRegistry.playC2S().register(StructurePayloads.Request.TYPE, StructurePayloads.Request.CODEC);
        PayloadTypeRegistry.playS2C().register(StructurePayloads.Names.TYPE, StructurePayloads.Names.CODEC);
        PayloadTypeRegistry.playS2C().register(StructurePayloads.Preview.TYPE, StructurePayloads.Preview.CODEC);
        ServerPlayNetworking.registerGlobalReceiver(StructurePayloads.ListRequest.TYPE, (payload, context) -> {
            // Files may have changed since last time.
            CACHE.clear();
            ServerPlayNetworking.send(context.player(),
                    new StructurePayloads.Names(list(context.player().level().getServer())));
        });
        ServerPlayNetworking.registerGlobalReceiver(StructurePayloads.Request.TYPE, (payload, context) -> {
            Loaded loaded = load(context.player().level().getServer(), payload.id());
            ServerPlayNetworking.send(context.player(), StructurePayloads.Preview.of(payload.id(), loaded));
        });
    }

    public static List<String> list(MinecraftServer server) {
        List<String> names = new ArrayList<>();
        try (Stream<Path> files = Files.list(folder())) {
            files.map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".nbt") || n.endsWith(".schem") || n.endsWith(".litematic"))
                    .sorted().forEach(n -> names.add("file:" + n));
        } catch (IOException ignored) {
            // No folder, no files.
        }
        server.getStructureManager().listTemplates()
                .filter(id -> id.getNamespace().equals("minecraft")
                        && (id.getPath().startsWith("village/") && id.getPath().contains("/houses/")
                        || id.getPath().equals("igloo/top")
                        || id.getPath().startsWith("pillager_outpost/watchtower")))
                .map(ResourceLocation::toString).sorted().distinct().forEach(names::add);
        return names;
    }

    public static String pretty(String id) {
        String name = id.substring(id.indexOf(':') + 1);
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("\\.(nbt|schem|litematic)$", "").replace('_', ' ');
        return name.isEmpty() ? id : Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    /** Null when missing, unreadable or too big. */
    public static Loaded load(MinecraftServer server, String id) {
        Loaded cached = CACHE.get(id);
        if (cached != null) return cached;
        try {
            Loaded loaded;
            if (id.startsWith("file:")) {
                Path path = folder().resolve(id.substring(5)).normalize();
                if (!folder().normalize().equals(path.getParent()) || !Files.isRegularFile(path)) return null;
                CompoundTag tag = NbtIo.readCompressed(path, NbtAccounter.create(64L << 20));
                if (id.endsWith(".litematic")) loaded = litematic(tag);
                else if (id.endsWith(".schem")) loaded = schem(tag);
                else loaded = vanilla(tag);
            } else {
                ResourceLocation key = ResourceLocation.tryParse(id);
                var template = key == null ? null : server.getStructureManager().get(key).orElse(null);
                if (template == null) return null;
                loaded = vanilla(template.save(new CompoundTag()));
            }
            if (loaded != null) CACHE.put(id, loaded);
            return loaded;
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger("relicloot").warn("Couldn't read structure {}", id, e);
            return null;
        }
    }

    /** Turns a structure so it extends away from the player, its bottom layer replacing the ground. */
    public static List<Design.Placement> arrange(Loaded loaded, BlockPos origin, Direction forward) {
        Rotation rotation = switch (forward) {
            case WEST -> Rotation.CLOCKWISE_90;
            case NORTH -> Rotation.CLOCKWISE_180;
            case EAST -> Rotation.COUNTERCLOCKWISE_90;
            default -> Rotation.NONE;
        };
        List<Design.Placement> out = new ArrayList<>(loaded.blocks().size());
        for (Entry e : loaded.blocks()) {
            // Empty space in the bottom layer would dig a trench around the building.
            if (e.pos().getY() == 0 && e.state().isAir()) continue;
            BlockPos offset = e.pos().offset(-loaded.size().getX() / 2, 0, 0).rotate(rotation);
            out.add(new Design.Placement(origin.offset(offset), e.state().rotate(rotation)));
        }
        // Bottom up, with torches, doors and the like after the walls that hold them.
        out.sort(Comparator.comparingInt((Design.Placement p) -> !p.state().isAir() && !p.state().blocksMotion() ? 1 : 0)
                .thenComparingInt(p -> p.pos().getY()));
        return out;
    }

    private static boolean banned(BlockState s) {
        return s.is(Blocks.STRUCTURE_VOID) || s.is(Blocks.STRUCTURE_BLOCK) || s.is(Blocks.JIGSAW)
                || s.is(Blocks.COMMAND_BLOCK) || s.is(Blocks.CHAIN_COMMAND_BLOCK)
                || s.is(Blocks.REPEATING_COMMAND_BLOCK) || s.is(Blocks.SPAWNER) || s.is(Blocks.TRIAL_SPAWNER)
                || s.is(Blocks.BEDROCK) || s.is(Blocks.BARRIER) || s.is(Blocks.END_PORTAL_FRAME)
                // Too valuable to hand out for cobblestone.
                || s.is(Blocks.DIAMOND_BLOCK) || s.is(Blocks.EMERALD_BLOCK) || s.is(Blocks.GOLD_BLOCK)
                || s.is(Blocks.IRON_BLOCK) || s.is(Blocks.NETHERITE_BLOCK) || s.is(Blocks.BEACON)
                || s.is(Blocks.ANCIENT_DEBRIS);
    }

    private static Loaded finish(int x, int y, int z, List<Entry> blocks) {
        if (x > MAX_SIDE || y > MAX_SIDE || z > MAX_SIDE) return null;
        blocks.removeIf(e -> banned(e.state()));
        long solid = blocks.stream().filter(e -> !e.state().isAir()).count();
        if (solid == 0 || solid > MAX_BLOCKS) return null;
        return new Loaded(new Vec3i(x, y, z), blocks);
    }

    private static BlockState parse(String text) {
        try {
            return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, text, false).blockState();
        } catch (Exception unknown) {
            return Blocks.AIR.defaultBlockState();
        }
    }

    /** The format structure blocks save. */
    private static Loaded vanilla(CompoundTag tag) {
        ListTag size = tag.getListOrEmpty("size");
        ListTag palette = tag.getListOrEmpty("palette");
        if (palette.isEmpty()) palette = tag.getListOrEmpty("palettes").getListOrEmpty(0);
        List<BlockState> states = new ArrayList<>();
        for (int i = 0; i < palette.size(); i++) {
            states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, palette.getCompoundOrEmpty(i)));
        }
        List<Entry> blocks = new ArrayList<>();
        ListTag list = tag.getListOrEmpty("blocks");
        for (int i = 0; i < list.size(); i++) {
            CompoundTag block = list.getCompoundOrEmpty(i);
            ListTag pos = block.getListOrEmpty("pos");
            BlockState state = states.get(block.getIntOr("state", 0));
            // Village pieces join up with jigsaw blocks; use what they turn into.
            if (state.is(Blocks.JIGSAW)) {
                state = parse(block.getCompoundOrEmpty("nbt").getStringOr("final_state", "minecraft:air"));
            }
            blocks.add(new Entry(new BlockPos(pos.getIntOr(0, 0), pos.getIntOr(1, 0), pos.getIntOr(2, 0)), state));
        }
        return finish(size.getIntOr(0, 0), size.getIntOr(1, 0), size.getIntOr(2, 0), blocks);
    }

    /** Sponge schematics (WorldEdit), versions 2 and 3. */
    private static Loaded schem(CompoundTag root) {
        CompoundTag tag = root.contains("Schematic") ? root.getCompoundOrEmpty("Schematic") : root;
        int width = tag.getShortOr("Width", (short) 0) & 0xFFFF;
        int height = tag.getShortOr("Height", (short) 0) & 0xFFFF;
        int length = tag.getShortOr("Length", (short) 0) & 0xFFFF;
        if (width > MAX_SIDE || height > MAX_SIDE || length > MAX_SIDE) return null;
        CompoundTag holder = tag.contains("Blocks") ? tag.getCompoundOrEmpty("Blocks") : tag;
        CompoundTag palette = holder.getCompoundOrEmpty("Palette");
        Map<Integer, BlockState> states = new HashMap<>();
        for (String key : palette.keySet()) states.put(palette.getIntOr(key, 0), parse(key));
        byte[] data = holder.getByteArray("Data").or(() -> holder.getByteArray("BlockData")).orElse(new byte[0]);
        List<Entry> blocks = new ArrayList<>();
        int at = 0;
        for (int i = 0; i < width * height * length && at < data.length; i++) {
            int value = 0;
            int shift = 0;
            byte b;
            do {
                b = data[at++];
                value |= (b & 127) << shift;
                shift += 7;
            } while ((b & 128) != 0 && at < data.length);
            BlockState state = states.getOrDefault(value, Blocks.AIR.defaultBlockState());
            blocks.add(new Entry(new BlockPos(i % width, i / (width * length), (i / width) % length), state));
        }
        return finish(width, height, length, blocks);
    }

    private static Loaded litematic(CompoundTag root) {
        CompoundTag regions = root.getCompoundOrEmpty("Regions");
        Map<BlockPos, BlockState> all = new HashMap<>();
        for (String name : regions.keySet()) {
            CompoundTag region = regions.getCompoundOrEmpty(name);
            CompoundTag position = region.getCompoundOrEmpty("Position");
            CompoundTag size = region.getCompoundOrEmpty("Size");
            int[] min = new int[3];
            int[] side = new int[3];
            String[] axes = {"x", "y", "z"};
            for (int a = 0; a < 3; a++) {
                int length = size.getIntOr(axes[a], 0);
                side[a] = Math.abs(length);
                // A negative size means the region extends backwards from its position.
                min[a] = position.getIntOr(axes[a], 0) + (length < 0 ? length + 1 : 0);
                if (side[a] > MAX_SIDE) return null;
            }
            ListTag palette = region.getListOrEmpty("BlockStatePalette");
            List<BlockState> states = new ArrayList<>();
            for (int i = 0; i < palette.size(); i++) {
                states.add(NbtUtils.readBlockState(BuiltInRegistries.BLOCK, palette.getCompoundOrEmpty(i)));
            }
            long[] data = region.getLongArray("BlockStates").orElse(new long[0]);
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, states.size() - 1)));
            int volume = side[0] * side[1] * side[2];
            for (int i = 0; i < volume; i++) {
                long start = (long) i * bits;
                int word = (int) (start >>> 6);
                int offset = (int) (start & 63);
                if (word >= data.length) break;
                long value = data[word] >>> offset;
                if (offset + bits > 64 && word + 1 < data.length) value |= data[word + 1] << (64 - offset);
                int index = (int) (value & ((1L << bits) - 1));
                BlockState state = index < states.size() ? states.get(index) : Blocks.AIR.defaultBlockState();
                BlockPos pos = new BlockPos(min[0] + i % side[0], min[1] + i / (side[0] * side[2]),
                        min[2] + (i / side[0]) % side[2]);
                all.merge(pos, state, (old, next) -> next.isAir() ? old : next);
            }
        }
        if (all.isEmpty()) return null;
        int x1 = Integer.MAX_VALUE, y1 = Integer.MAX_VALUE, z1 = Integer.MAX_VALUE;
        int x2 = Integer.MIN_VALUE, y2 = Integer.MIN_VALUE, z2 = Integer.MIN_VALUE;
        for (BlockPos p : all.keySet()) {
            x1 = Math.min(x1, p.getX());
            y1 = Math.min(y1, p.getY());
            z1 = Math.min(z1, p.getZ());
            x2 = Math.max(x2, p.getX());
            y2 = Math.max(y2, p.getY());
            z2 = Math.max(z2, p.getZ());
        }
        List<Entry> blocks = new ArrayList<>(all.size());
        BlockPos corner = new BlockPos(x1, y1, z1);
        all.forEach((pos, state) -> blocks.add(new Entry(pos.subtract(corner), state)));
        return finish(x2 - x1 + 1, y2 - y1 + 1, z2 - z1 + 1, blocks);
    }

    static int id(BlockState state) {
        return Block.getId(state);
    }
}
