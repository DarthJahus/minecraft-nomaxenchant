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
 * Same payload id as the Fabric/Neo builds: {@code nomaxenchant:effective_max_levels}.
 * <p>
 * On Forge, {@link ChannelBuilder} is required so the client codec is looked up via
 * NetworkRegistry (otherwise the packet becomes a DiscardedPayload). The wire format
 * is still the vanilla CustomPacketPayload StreamCodec shared with Fabric.
 * <p>
 * Always send on login; unknown clients discard. Also re-send from
 * {@link ChannelRegistrationChangeEvent} when a client registers the channel late.
 * If MaxEnchantStar is in this process it owns the client handler; we only send.
 */
public class ServerNetworking {

    public static Channel<CustomPacketPayload> channel;

    /**
     * True when {@link #channel} belongs to MaxEnchantStar. That channel's codec is typed
     * for MaxEnchantStar's own EffectiveMaxLevelsPayload class, so we must send an instance
     * of THAT class (same id, same wire format), never our own record.
     */
    private static boolean channelOwnedByStar = false;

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
                channelOwnedByStar = true;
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
        // Always attempt send. Cross-loader clients may not show isRemotePresent.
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
        server.execute(() -> {
            CustomPacketPayload payload = buildPayload(server);
            if (payload != null) {
                ch.send(payload, connection);
            }
        });
    }

    private static CustomPacketPayload buildPayload(MinecraftServer server) {
        Map<Identifier, Integer> maxLevels = collectMaxLevels(server);
        if (channelOwnedByStar) {
            for (String className : new String[] {
                    "net.jahus.maxenchantstar.network.EffectiveMaxLevelsPayload",
                    "net.jahus.maxenchant.network.EffectiveMaxLevelsPayload"
            }) {
                try {
                    return (CustomPacketPayload) Class.forName(className)
                            .getConstructor(int.class, Map.class)
                            .newInstance(EffectiveMaxLevelsPayload.PROTOCOL_VERSION, maxLevels);
                } catch (ClassNotFoundException ignored) {
                    // try next
                } catch (ReflectiveOperationException e) {
                    NoMaxEnchant.LOGGER.warn("Failed to build MaxEnchantStar payload via {}", className, e);
                    return null;
                }
            }
        }
        return new EffectiveMaxLevelsPayload(EffectiveMaxLevelsPayload.PROTOCOL_VERSION, maxLevels);
    }

    private static Map<Identifier, Integer> collectMaxLevels(MinecraftServer server) {
        Map<Identifier, Integer> maxLevels = new HashMap<>();
        var registry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        registry.listElements().forEach(entry -> {
            Identifier id = entry.key().identifier();
            int vanillaMax = entry.value().getMaxLevel();
            maxLevels.put(id, EffectiveMaxLevel.resolve(id, vanillaMax));
        });
        return maxLevels;
    }
}
