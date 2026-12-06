package net.jahus.nomaxenchant.network;

import net.jahus.nomaxenchant.EffectiveMaxLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;

/**
 * Vanilla CustomPacketPayload channel {@code nomaxenchant:effective_max_levels}.
 * Optional. Sent as {@link ClientboundCustomPayloadPacket} so any client that
 * registered the same id (Fabric / Forge / Neo) can decode it.
 */
public class ServerNetworking {

    public static void registerPayload(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        if (ModList.get().getModContainerById("maxenchant").isPresent()
                || ModList.get().getModContainerById("maxenchantstar").isPresent()) {
            // Star owns the client handler; we only need the codec to encode on send.
            registrar.playToClient(EffectiveMaxLevelsPayload.ID, EffectiveMaxLevelsPayload.CODEC);
        } else {
            registrar.playToClient(
                    EffectiveMaxLevelsPayload.ID,
                    EffectiveMaxLevelsPayload.CODEC,
                    ClientNetworking::handleEffectiveMaxLevels);
        }
    }

    public static void onPlayerLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        // Always send: unknown clients discard; clients with MaxEnchantStar decode.
        // Do not gate on hasChannel — cross-loader clients may not advertise the same way.
        player.connection.send(new ClientboundCustomPayloadPacket(build(player.level().getServer())));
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
