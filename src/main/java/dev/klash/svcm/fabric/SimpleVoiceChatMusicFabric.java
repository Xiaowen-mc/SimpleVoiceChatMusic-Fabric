package dev.klash.svcm.fabric;

import dev.klash.svcm.fabric.command.MusicCommand;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SimpleVoiceChatMusicFabric implements ModInitializer {
    public static final String MOD_ID = "simplevoicechatmusic";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        LOGGER.info("SimpleVoiceChatMusic (Fabric) initializing");
        dev.klash.svcm.fabric.config.ModConfig.load();

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                MusicCommand.register(dispatcher));
    }
}
