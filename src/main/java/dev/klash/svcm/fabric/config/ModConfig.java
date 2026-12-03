package dev.klash.svcm.fabric.config;

import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.source.KugouApi;
import dev.klash.svcm.fabric.source.NetEaseApi;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Properties;

/**
 * 简易配置：登录凭证。
 *
 * <p>文件：{@code config/simplevoicechatmusic.properties}</p>
 */
public final class ModConfig {

    private ModConfig() {
    }

    public static void load() {
        try {
            File file = new File("config/simplevoicechatmusic.properties");

            if (!file.isFile()) {
                if (file.getParentFile() != null) {
                    file.getParentFile().mkdirs();
                }

                String defaults = """
                        # 酷狗音乐 Cookie，例如 token=xxxx; userid=123456
                        kugou.cookie=
                        # 酷狗概念版 Cookie
                        kugouconcept.cookie=
                        # 网易云 Cookie，例如 MUSIC_U=xxxx
                        netease.cookie=
                        """;
                Files.writeString(file.toPath(), defaults, StandardCharsets.UTF_8);
                SimpleVoiceChatMusicFabric.LOGGER.info("Created " + file.getPath());
                return;
            }

            Properties properties = new Properties();
            properties.load(Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8));

            String kugou = properties.getProperty("kugou.cookie", "").trim();

            if (!kugou.isEmpty()) {
                KugouApi.setCookie(KugouApi.Platform.STANDARD, kugou);
                SimpleVoiceChatMusicFabric.LOGGER.info("Loaded kugou cookie");
            }

            String concept = properties.getProperty("kugouconcept.cookie", "").trim();

            if (!concept.isEmpty()) {
                KugouApi.setCookie(KugouApi.Platform.CONCEPT, concept);
                SimpleVoiceChatMusicFabric.LOGGER.info("Loaded kugou concept cookie");
            }

            String netease = properties.getProperty("netease.cookie", "").trim();

            if (!netease.isEmpty()) {
                NetEaseApi.setCookie(netease);
                SimpleVoiceChatMusicFabric.LOGGER.info("Loaded netease cookie");
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not load config: " + e.getMessage());
        }
    }
}
