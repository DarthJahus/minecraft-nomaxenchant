package net.jahus.nomaxenchant;

import net.jahus.nomaxenchant.network.ServerNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(NoMaxEnchant.MOD_ID)
public class NoMaxEnchant {
    public static final String MOD_ID = "nomaxenchant";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static NoMaxEnchantConfig CONFIG;

    /** Cached server instance for registry lookups from the anvil mixin. */
    public static volatile MinecraftServer server;

    public NoMaxEnchant() {
        CONFIG = NoMaxEnchantConfig.load();
        ServerNetworking.init();
        ServerStartedEvent.BUS.addListener(event -> server = event.getServer());
        ServerStoppedEvent.BUS.addListener(event -> {
            if (server == event.getServer()) {
                server = null;
            }
        });

        LOGGER.info("Anvil enchantment level cap has been removed! (globalCap={}, {} per-enchantment override(s))",
                CONFIG.globalCap, CONFIG.perEnchantment.size());
    }
}
