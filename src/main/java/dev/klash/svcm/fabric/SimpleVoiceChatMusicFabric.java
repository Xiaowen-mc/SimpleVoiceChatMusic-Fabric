package dev.klash.svcm.fabric;

import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SimpleVoiceChatMusicFabric implements ModInitializer {
    public static final String MOD_ID = "simplevoicechatmusic";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("SimpleVoiceChatMusic (Fabric) initializing");
    }
}
