package dev.rclient.solar;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.rclient.RClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

public final class ValidationPacket {
    private ValidationPacket() {}

    public static final ResourceLocation CHANNEL = ResourceLocation.fromNamespaceAndPath("rclient", "validation");

    private static boolean registered = false;

    public record RequestPayload(int id) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<RequestPayload> TYPE = new CustomPacketPayload.Type<>(CHANNEL);
        
        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        @SuppressWarnings("unchecked")
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestPayload> CODEC = (StreamCodec) StreamCodec.composite(
            ByteBufCodecs.INT, RequestPayload::id,
            RequestPayload::new
        );
    }

    public record ResponsePayload(int id, String key) implements CustomPacketPayload {
        public static final CustomPacketPayload.Type<ResponsePayload> TYPE = new CustomPacketPayload.Type<>(CHANNEL);
        
        @Override
        public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }

        @SuppressWarnings("unchecked")
        public static final StreamCodec<RegistryFriendlyByteBuf, ResponsePayload> CODEC = (StreamCodec) StreamCodec.composite(
            ByteBufCodecs.INT, ResponsePayload::id,
            ByteBufCodecs.STRING_UTF8, ResponsePayload::key,
            ResponsePayload::new
        );
    }

    public static void init() {
        if (registered) return;
        registered = true;

        PayloadTypeRegistry.playS2C().register(RequestPayload.TYPE, RequestPayload.CODEC);
        PayloadTypeRegistry.playC2S().register(ResponsePayload.TYPE, ResponsePayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(RequestPayload.TYPE, (payload, context) -> {
            int id = payload.id();
            String key = Validation.key();
            if (key == null) key = "";
            ClientPlayNetworking.send(new ResponsePayload(id, key));
            RClient.LOG.debug("Responded to validation request id={} with key present={}",
                    id, !key.isEmpty());
        });

        RClient.LOG.debug("Registered validation packet channel: {}", CHANNEL);
    }
}
