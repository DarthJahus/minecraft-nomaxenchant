package net.jahus.nomaxenchant.network;

import net.jahus.nomaxenchant.EffectiveMaxLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.network.ChannelRegistrationChangeEvent;
import net.minecraftforge.network.Channel;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraft.network.Connection;

import java.util.HashMap;
import java.util.Map;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Same vanilla channel as the Fabric build: {@code nomaxenchant:effective_max_levels}.
 * Optional, and only sent when the client advertised the channel (like Max Enchant Star).
 */
public class ServerNetworking {

    private static Channel<CustomPacketPayload> channel;

    private static final Set<Connection> SENT =
            Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    public static void init() {
        channel = ChannelBuilder
                .named(Identifier.fromNamespaceAndPath("nomaxenchant", "effective_max_levels"))
                .networkProtocolVersion(1)
                .optional()
                .payloadChannel()
                .play()
                .clientbound()
                .addMain(EffectiveMaxLevelsPayload.ID, EffectiveMaxLevelsPayload.CODEC, (payload, context) -> {})
                .build();

        PlayerEvent.PlayerLoggedInEvent.BUS.addListener(ServerNetworking::onPlayerLogin);
        ChannelRegistrationChangeEvent.BUS.addListener(ServerNetworking::onChannelRegistration);
    }

    private static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!channel.isRemotePresent(player.connection.getConnection())) {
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
        MinecraftServer server = player.level().getServer();
        server.execute(() -> channel.send(build(server), connection));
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
