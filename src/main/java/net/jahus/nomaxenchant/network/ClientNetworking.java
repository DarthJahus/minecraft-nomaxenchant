package net.jahus.nomaxenchant.network;

import net.jahus.nomaxenchant.NoMaxEnchant;
import net.neoforged.neoforge.network.handling.IPayloadContext;

import java.util.Map;

/**
 * Used only when MaxEnchantStar is not installed. If MaxEnchantStar is present,
 * that mod owns the client handler; we only register the codec.
 */
public class ClientNetworking {
    public static void handleEffectiveMaxLevels(EffectiveMaxLevelsPayload payload, IPayloadContext context) {
        for (String className : new String[] {
                "net.jahus.maxenchant.client.ClientNetworking",
                "net.jahus.maxenchantstar.client.ClientNetworking"
        }) {
            try {
                Class.forName(className)
                        .getMethod("acceptServerLevels", int.class, Map.class)
                        .invoke(null, payload.protocolVersion(), payload.maxLevels());
                return;
            } catch (ClassNotFoundException | NoSuchMethodException ignored) {
                // try next
            } catch (ReflectiveOperationException e) {
                NoMaxEnchant.LOGGER.warn("Failed to forward effective max levels to MaxEnchantStar", e);
            }
        }
    }
}
