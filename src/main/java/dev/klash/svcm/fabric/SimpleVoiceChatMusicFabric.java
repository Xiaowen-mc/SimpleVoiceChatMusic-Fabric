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
        dev.klash.svcm.fabric.config.Lang.load();
        dev.klash.svcm.fabric.config.PlayerPreferences.load();

        String kugouCookie = dev.klash.svcm.fabric.config.ModConfig.cookie("kugou");
        if (!kugouCookie.isEmpty()) {
            dev.klash.svcm.fabric.source.KugouApi.setCookie(
                    dev.klash.svcm.fabric.source.KugouApi.Platform.STANDARD, kugouCookie);
        }
        String conceptCookie = dev.klash.svcm.fabric.config.ModConfig.cookie("kugouconcept");
        if (!conceptCookie.isEmpty()) {
            dev.klash.svcm.fabric.source.KugouApi.setCookie(
                    dev.klash.svcm.fabric.source.KugouApi.Platform.CONCEPT, conceptCookie);
        }
        String neteaseCookie = dev.klash.svcm.fabric.config.ModConfig.cookie("netease");
        if (!neteaseCookie.isEmpty()) {
            dev.klash.svcm.fabric.source.NetEaseApi.setCookie(neteaseCookie);
        }

        dev.klash.svcm.fabric.login.LoginStore.loadAndApply();
        dev.klash.svcm.fabric.network.MenuNetwork.init();

        net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents.JOIN.register(
                (handler, sender, server) ->
                        dev.klash.svcm.fabric.voice.SvcmGroups.autoJoin(handler.getPlayer()));

        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STARTED.register(
                dev.klash.svcm.fabric.web.WebPlayerServer::start);
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPING.register(
                server -> dev.klash.svcm.fabric.web.WebPlayerServer.stop());

        CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) ->
                MusicCommand.register(dispatcher));
    }
}
