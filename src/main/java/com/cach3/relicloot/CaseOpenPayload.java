package com.cach3.relicloot;

import java.util.List;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.item.ItemStack;

/** The reel shown to the player. The server has already decided the prize. */
public record CaseOpenPayload(List<ItemStack> reel) implements CustomPacketPayload {
    public static final int LENGTH = 48;
    public static final int WINNER = 40;

    public static final CustomPacketPayload.Type<CaseOpenPayload> TYPE =
            new CustomPacketPayload.Type<>(Weapons.id("case_open"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CaseOpenPayload> CODEC =
            ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list())
                    .map(CaseOpenPayload::new, CaseOpenPayload::reel);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
