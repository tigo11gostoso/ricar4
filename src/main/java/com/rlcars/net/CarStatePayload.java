package com.rlcars.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Estado do carro enviado pelo condutor (o cliente simula a física, o servidor retransmite). Velocidade em blocos/s. */
public record CarStatePayload(int entityId, double x, double y, double z, float vx, float vy, float vz,
                              float qx, float qy, float qz, float qw, float boost, byte flags)
    implements CustomPacketPayload {

    public static final Type<CarStatePayload> TYPE =
        new Type<>(ResourceLocation.fromNamespaceAndPath("rlcars", "car_state"));
    public static final StreamCodec<RegistryFriendlyByteBuf, CarStatePayload> CODEC =
        StreamCodec.ofMember(CarStatePayload::write, CarStatePayload::read);

    public void write(RegistryFriendlyByteBuf b) {
        b.writeVarInt(entityId);
        b.writeDouble(x); b.writeDouble(y); b.writeDouble(z);
        b.writeFloat(vx); b.writeFloat(vy); b.writeFloat(vz);
        b.writeFloat(qx); b.writeFloat(qy); b.writeFloat(qz); b.writeFloat(qw);
        b.writeFloat(boost); b.writeByte(flags);
    }

    public static CarStatePayload read(RegistryFriendlyByteBuf b) {
        return new CarStatePayload(b.readVarInt(), b.readDouble(), b.readDouble(), b.readDouble(),
            b.readFloat(), b.readFloat(), b.readFloat(),
            b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readFloat(), b.readByte());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() { return TYPE; }
}
