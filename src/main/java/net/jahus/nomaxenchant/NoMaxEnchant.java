package net.jahus.nomaxenchant;

import net.jahus.nomaxenchant.network.ServerNetworking;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(NoMaxEnchant.MOD_ID)
public class NoMaxEnchant {
    public static final String MOD_ID = "nomaxenchant";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static NoMaxEnchantConfig CONFIG;

    /** Cached server instance for registry lookups from the anvil mixin. */
    public static volatile MinecraftServer server;

    public NoMaxEnchant(IEventBus modBus) {
        CONFIG = NoMaxEnchantConfig.load();
        modBus.addListener(ServerNetworking::registerPayload);
        NeoForge.EVENT_BUS.addListener(ServerNetworking::onPlayerLogin);
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent event) -> server = event.getServer());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> {
            if (server == event.getServer()) {
                server = null;
            }
        });

        LOGGER.info("Anvil enchantment level cap has been removed! (globalCap={}, {} per-enchantment override(s))",
                CONFIG.globalCap, CONFIG.perEnchantment.size());
    }
}
