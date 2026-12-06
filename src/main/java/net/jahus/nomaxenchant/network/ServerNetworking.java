package net.jahus.nomaxenchant.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.jahus.nomaxenchant.EffectiveMaxLevel;
import net.jahus.nomaxenchant.NoMaxEnchant;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;

public class ServerNetworking {

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();

            // Client is optional: nomaxenchant works standalone server-side.
            // Only send to clients that have registered this channel.
            if (!ServerPlayNetworking.canSend(player, EffectiveMaxLevelsPayload.ID)) {
                return;
            }

            Map<Identifier, Integer> maxLevels = new HashMap<>();
            var registry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);

            registry.listElements().forEach(entry -> {
                Identifier id = entry.key().identifier();
                int vanillaMax = entry.value().getMaxLevel();
                maxLevels.put(id, EffectiveMaxLevel.resolve(id, vanillaMax));
            });

            CustomPacketPayload payload = buildPayload(maxLevels);
            if (payload != null) {
                ServerPlayNetworking.send(player, payload);
            }
        });
    }

    /**
     * When MaxEnchantStar is loaded it registers the codec (see NoMaxEnchant#onInitialize),
     * and that codec is typed for ITS EffectiveMaxLevelsPayload class. Sending our own record
     * through it would throw a ClassCastException, so build the other mod's class (same id,
     * same wire format) by reflection.
     */
    private static CustomPacketPayload buildPayload(Map<Identifier, Integer> maxLevels) {
        FabricLoader loader = FabricLoader.getInstance();
        if (loader.isModLoaded("maxenchant") || loader.isModLoaded("maxenchantstar")) {
            try {
                return (CustomPacketPayload) Class.forName("net.jahus.maxenchant.network.EffectiveMaxLevelsPayload")
                        .getConstructor(int.class, Map.class)
                        .newInstance(EffectiveMaxLevelsPayload.PROTOCOL_VERSION, maxLevels);
            } catch (ReflectiveOperationException e) {
                NoMaxEnchant.LOGGER.warn("Failed to build MaxEnchantStar's effective max levels payload", e);
                return null;
            }
        }
        return new EffectiveMaxLevelsPayload(EffectiveMaxLevelsPayload.PROTOCOL_VERSION, maxLevels);
    }
}
