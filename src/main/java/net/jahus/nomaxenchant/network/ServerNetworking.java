package net.jahus.nomaxenchant.network;

import net.jahus.nomaxenchant.EffectiveMaxLevel;
import net.jahus.nomaxenchant.NoMaxEnchant;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.ChannelRegistrationChangeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Same vanilla channel as the Fabric build: {@code nomaxenchant:effective_max_levels}.
 * Optional, and only sent when the client advertised the channel (like Max Enchant Star).

 /*
 * Sent once on login when the other side already has the channel, and again from
 * {@link ChannelRegistrationChangeEvent} when a Fabric client registers it after join.
 * If MaxEnchantStar is in this process it owns the client handler; we only send.
 */
public class ServerNetworking {

    public static Channel<CustomPacketPayload> channel;

    private static final Set<Connection> SENT =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    public static void init() {
        if (ModList.getModContainerById("maxenchantstar").isEmpty() && ModList.getModContainerById("maxenchant").isEmpty()) {
            channel = ChannelBuilder
                    .named(Identifier.fromNamespaceAndPath("nomaxenchant", "effective_max_levels"))
                    .networkProtocolVersion(1)
                    .optional()
                    .payloadChannel()
                    .play()
                    .clientbound()
                    .addMain(EffectiveMaxLevelsPayload.ID, EffectiveMaxLevelsPayload.CODEC, (payload, context) -> forward(payload))
                    .build();
        }

        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(ServerNetworking::onPlayerLogin);
        ChannelRegistrationChangeEvent.BUS.addListener(ServerNetworking::onChannelRegistration);
    }

    private static void forward(EffectiveMaxLevelsPayload payload) {
        try {
            Class.forName("net.jahus.maxenchant.client.ClientNetworking")
                    .getMethod("acceptServerLevels", int.class, Map.class)
                    .invoke(null, payload.protocolVersion(), payload.maxLevels());
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
        } catch (ReflectiveOperationException e) {
            NoMaxEnchant.LOGGER.warn("Failed to forward effective max levels to MaxEnchantStar", e);
        }
    }

    private static Channel<CustomPacketPayload> channel() {
        if (channel != null) {
            return channel;
        }
        try {
            Object value = Class.forName("net.jahus.maxenchant.client.MaxEnchantStarClient")
                    .getField("channel")
                    .get(null);
            if (value instanceof Channel<?> found) {
                @SuppressWarnings("unchecked")
                Channel<CustomPacketPayload> typed = (Channel<CustomPacketPayload>) found;
                channel = typed;
                return typed;
            }
        } catch (ReflectiveOperationException ignored) {
        }
        return null;
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        Channel<CustomPacketPayload> ch = channel();
        if (ch == null || !ch.isRemotePresent(player.connection.getConnection())) {
            return;
        }
        sendOnce(player);
    }

    /*
     * Handle fabric clients
     */
    private static void onChannelRegistration(ChannelRegistrationChangeEvent event) {
        if (event.getType() != ChannelRegistrationChangeEvent.Type.REGISTER
                || !event.getChannels().contains(EffectiveMaxLevelsPayload.ID.id())) {
            return;
        }
        if (event.getSource().getPacketListener() instanceof ServerGamePacketListenerImpl listener) {
            sendOnce(listener.getPlayer());
        }
    }

    private static void sendOnce(ServerPlayer player) {
        Connection connection = player.connection.getConnection();
        if (!SENT.add(connection)) {
            return;
        }
        Channel<CustomPacketPayload> ch = channel();
        if (ch == null) {
            SENT.remove(connection);
            return;
        }
        MinecraftServer server = player.level().getServer();
        server.execute(() -> ch.send(build(server), connection));
    }

    private static EffectiveMaxLevelsPayload build(MinecraftServer server) {
        Map<Identifier, Integer> maxLevels = new HashMap<>();
        var registry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        registry.listElements().forEach(entry -> {
            Identifier id = entry.key().identifier();
            int vanillaMax = entry.value().getMaxLevel();
            maxLevels.put(id, EffectiveMaxLevel.resolve(id, vanillaMax));
        });
        return new EffectiveMaxLevelsPayload(EffectiveMaxLevelsPayload.PROTOCOL_VERSION, maxLevels);
    }
}
