package com.cach3.relicloot;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class CitizenPayloads {
    private CitizenPayloads() {}

    /** Server to client: open the citizen screen. */
    public record Open(int entityId, String name, int job, int[] stats, boolean royal, String status) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<Open> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("citizen_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeUtf(p.name);
                    buf.writeVarInt(p.job);
                    for (int i = 0; i < 4; i++) buf.writeVarInt(p.stats[i]);
                    buf.writeBoolean(p.royal);
                    buf.writeUtf(p.status);
                },
                buf -> new Open(buf.readVarInt(), buf.readUtf(), buf.readVarInt(),
                        new int[]{buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt()},
                        buf.readBoolean(), buf.readUtf()));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Client to server. Action is a Job index, or ROYAL to toggle royal guard. */
    public record Action(int entityId, int action) implements CustomPacketPayload {
        public static final int ROYAL = -1;
        public static final CustomPacketPayload.Type<Action> TYPE =
                new CustomPacketPayload.Type<>(Weapons.id("citizen_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Action> CODEC = StreamCodec.of(
                (buf, p) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeInt(p.action);
                },
                buf -> new Action(buf.readVarInt(), buf.readInt()));

        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
