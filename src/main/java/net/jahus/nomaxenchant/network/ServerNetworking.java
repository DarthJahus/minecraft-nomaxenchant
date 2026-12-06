package net.jahus.nomaxenchant.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.jahus.nomaxenchant.EffectiveMaxLevel;
import net.jahus.nomaxenchant.NoMaxEnchant;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;

/**
 * Broadcasts effective max levels as a vanilla {@link CustomPacketPayload}
 * ({@code nomaxenchant:effective_max_levels}). No Fabric-only send gate:
 * unknown clients discard the payload harmlessly; Forge/Neo/Fabric clients
 * that registered the same id decode it with the shared StreamCodec.
 */
public class ServerNetworking {

    public static void init() {
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayer player = handler.getPlayer();

            Map<Identifier, Integer> maxLevels = new HashMap<>();
            var registry = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);

            registry.listElements().forEach(entry -> {
                Identifier id = entry.key().identifier();
                int vanillaMax = entry.value().getMaxLevel();
                maxLevels.put(id, EffectiveMaxLevel.resolve(id, vanillaMax));
            });

            CustomPacketPayload payload = buildPayload(maxLevels);
            if (payload != null) {
                // Vanilla packet path — works cross-loader (Fabric → Forge/Neo client).
                // Do not gate on ServerPlayNetworking.canSend: Forge clients often
                // never appear in Fabric's channel list even when they can decode.
                player.connection.send(new ClientboundCustomPayloadPacket(payload));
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
}
