package net.jahus.nomaxenchant.network;

import net.jahus.nomaxenchant.EffectiveMaxLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.HashMap;
import java.util.Map;

/**
 * Same vanilla channel as the Fabric build: {@code nomaxenchant:effective_max_levels}.
 * Optional, and only sent when the client advertised the channel (like Max Enchant Star).
 */

 /*
 * If MaxEnchantStar is present, register the codec only (so the server can still send).
 * The client handler is left to MaxEnchantStar.
 */
public class ServerNetworking {

    public static void registerPayload(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1").optional();
        if (ModList.get().getModContainerById("maxenchant").isPresent() || ModList.get().getModContainerById("maxenchantstar").isPresent()) {
            registrar.playToClient(EffectiveMaxLevelsPayload.ID, EffectiveMaxLevelsPayload.CODEC);
        } else {
            registrar.playToClient(EffectiveMaxLevelsPayload.ID, EffectiveMaxLevelsPayload.CODEC, ClientNetworking::handleEffectiveMaxLevels);
        }
    }

    public static void onPlayerLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!player.connection.hasChannel(EffectiveMaxLevelsPayload.ID)) {
            return;
        }
        PacketDistributor.sendToPlayer(player, build(player.level().getServer()));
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
