package com.alambic;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;

public record BrewRequestPayload(Identifier ingredient, Identifier bottle, Identifier potion) implements CustomPayload {
    public static final Id<BrewRequestPayload> ID = new Id<>(Identifier.of("alambic", "brew_request"));

    public static final PacketCodec<RegistryByteBuf, BrewRequestPayload> CODEC = PacketCodec.tuple(
            Identifier.PACKET_CODEC, BrewRequestPayload::ingredient,
            Identifier.PACKET_CODEC, BrewRequestPayload::bottle,
            Identifier.PACKET_CODEC, BrewRequestPayload::potion,
            BrewRequestPayload::new);

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}
