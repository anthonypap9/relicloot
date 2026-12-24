package com.cach3.relicloot;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class BuildPayloads {
    private BuildPayloads() {}

    /** Server to client: open the builder screen. Counts are what the town has stored. */
    public record Open(int stone, int logs, int emeralds, int builders, List<Long> chunks)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Open> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("build_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.stone);
                    buf.writeVarInt(p.logs);
                    buf.writeVarInt(p.emeralds);
                    buf.writeVarInt(p.builders);
                    buf.writeVarInt(p.chunks.size());
                    p.chunks.forEach(buf::writeLong);
                },
                buf -> {
                    int stone = buf.readVarInt();
                    int logs = buf.readVarInt();
                    int emeralds = buf.readVarInt();
                    int builders = buf.readVarInt();
                    int size = buf.readVarInt();
                    List<Long> chunks = new ArrayList<>();
                    for (int i = 0; i < size; i++) chunks.add(buf.readLong());
                    return new Open(stone, logs, emeralds, builders, chunks);
                });

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server: build here and take payment. */
    public record Order(int design, BlockPos origin, BlockPos end, int facing, boolean emeralds, String structure)
            implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Order> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("build_order"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Order> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.design);
                    buf.writeBlockPos(p.origin);
                    buf.writeBlockPos(p.end);
                    buf.writeVarInt(p.facing);
                    buf.writeBoolean(p.emeralds);
                    buf.writeUtf(p.structure);
                },
                buf -> new Order(buf.readVarInt(), buf.readBlockPos(), buf.readBlockPos(), buf.readVarInt(),
                        buf.readBoolean(), buf.readUtf()));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
