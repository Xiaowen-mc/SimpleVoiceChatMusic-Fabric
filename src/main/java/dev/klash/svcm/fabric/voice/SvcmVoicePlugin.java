package dev.klash.svcm.fabric.voice;

import de.maxhenkel.voicechat.api.VoicechatApi;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.VoicechatServerStartedEvent;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;

/**
 * SVC 插件入口：保存服务端 API，供播放器推送音频。
 */
public final class SvcmVoicePlugin implements VoicechatPlugin {

    private static volatile VoicechatServerApi serverApi;

    public static VoicechatServerApi api() {
        return serverApi;
    }

    @Override
    public String getPluginId() {
        return "simplevoicechatmusic";
    }

    @Override
    public void initialize(VoicechatApi api) {
        if (api instanceof VoicechatServerApi server) {
            serverApi = server;
            SimpleVoiceChatMusicFabric.LOGGER.info("Voicechat server API ready");
        }
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(VoicechatServerStartedEvent.class, event ->
                SimpleVoiceChatMusicFabric.LOGGER.info("Voicechat server started"));
    }
}
