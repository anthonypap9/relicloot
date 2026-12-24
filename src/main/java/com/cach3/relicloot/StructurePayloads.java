package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.level.block.Block;

public final class StructurePayloads {
    private StructurePayloads() {}

    public record ListRequest() implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ListRequest> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("structure_list_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ListRequest> CODEC =
                StreamCodec.of((buf, p) -> {}, buf -> new ListRequest());

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Names(List<String> ids) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Names> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("structure_names"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Names> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.ids.size());
                    p.ids.forEach(buf::writeUtf);
                },
                buf -> {
                    int size = buf.readVarInt();
                    List<String> ids = new ArrayList<>();
                    for (int i = 0; i < size; i++) ids.add(buf.readUtf());
                    return new Names(ids);
                });

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record Request(String id) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Request> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("structure_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC =
                StreamCodec.of((buf, p) -> buf.writeUtf(p.id), buf -> new Request(buf.readUtf()));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** The blocks of one structure, or nothing if it couldn't be loaded. */
    public record Preview(String id, Structures.Loaded loaded) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Preview> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("structure_preview"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Preview> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeUtf(p.id);
                    buf.writeBoolean(p.loaded != null);
                    if (p.loaded == null) return;
                    buf.writeVarInt(p.loaded.size().getX());
                    buf.writeVarInt(p.loaded.size().getY());
                    buf.writeVarInt(p.loaded.size().getZ());
                    buf.writeVarInt(p.loaded.blocks().size());
                    for (Structures.Entry e : p.loaded.blocks()) {
                        buf.writeBlockPos(e.pos());
                        buf.writeVarInt(Structures.id(e.state()));
                    }
                },
                buf -> {
                    String id = buf.readUtf();
                    if (!buf.readBoolean()) return new Preview(id, null);
                    Vec3i size = new Vec3i(buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
                    int count = buf.readVarInt();
                    List<Structures.Entry> blocks = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        BlockPos pos = buf.readBlockPos();
                        blocks.add(new Structures.Entry(pos, Block.stateById(buf.readVarInt())));
                    }
                    return new Preview(id, new Structures.Loaded(size, blocks));
                });

        public static Preview of(String id, Structures.Loaded loaded) {
            return new Preview(id, loaded);
        }

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
