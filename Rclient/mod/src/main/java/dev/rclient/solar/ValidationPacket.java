package dev.rclient.solar;

import dev.rclient.RClient;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.Identifier;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;

/**
 * Custom packet channel {@code rclient:validation} used by a Minecraft server to ask Solar Client for its
 * validation key, and by Solar Client to answer with the key it obtained from the Deno server.
 *
 * <p>Packet flow (binary-encoded {@link CustomPayload}):
 * <ul>
 *   <li>Server → Client: {@link RequestPayload} — varint {@code id}</li>
 *   <li>Client → Server: {@link ResponsePayload} — varint {@code id}, then UTF-8 string {@code key}</li>
 * </ul>
 *
 * <p>The client responds with whatever key it currently has (possibly empty if attestation is disabled or the
 * key hasn't been fetched yet). The server may re-send the request after a short delay if it receives an empty key.
 */
public final class ValidationPacket {
    private ValidationPacket() {}

    /** Channel name shared between the Solar Client mod and the server plugin. */
    public static final Identifier CHANNEL = new Identifier("rclient", "validation");

    private static boolean registered = false;

    /** Server → Client: asks the client for its validation key. */
    public record RequestPayload(int id) implements CustomPayload {
        public static final CustomPayload.Id<RequestPayload> ID = new CustomPayload.Id<>(CHANNEL);
        public static final PacketCodec<RegistryByteBuf, RequestPayload> CODEC = PacketCodec.tuple(
                PacketCodec.integer(), RequestPayload::id,
                RequestPayload::new
        );
    }

    /** Client → Server: answers with the validation key (or empty string if none). */
    public record ResponsePayload(int id, String key) implements CustomPayload {
        public static final CustomPayload.Id<ResponsePayload> ID = new CustomPayload.Id<>(CHANNEL);
        public static final PacketCodec<RegistryByteBuf, ResponsePayload> CODEC = PacketCodec.tuple(
                PacketCodec.integer(), ResponsePayload::id,
                PacketCodec.string(), ResponsePayload::key,
                ResponsePayload::new
        );
    }

    /** Registers the channel codec and the request handler. Call once at mod init. */
    public static void init() {
        if (registered) return;
        registered = true;

        PayloadTypeRegistry.playS2C(RequestPayload.ID, RequestPayload.CODEC);
        PayloadTypeRegistry.playC2S(ResponsePayload.ID, ResponsePayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(RequestPayload.ID, (payload, context) -> {
            context.taskQueue().execute(() -> {
                String key = Validation.key();
                if (key == null) key = "";
                ClientPlayNetworking.send(new ResponsePayload(payload.id(), key));
                RClient.LOG.debug("Responded to validation request id={} with key present={}",
                        payload.id(), !key.isEmpty());
            });
        });

        RClient.LOG.debug("Registered validation packet channel: {}", CHANNEL);
    }
}
