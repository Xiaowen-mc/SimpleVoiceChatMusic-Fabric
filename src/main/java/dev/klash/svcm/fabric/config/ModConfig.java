package dev.klash.svcm.fabric.config;

import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * YAML 配置（Fabric 简化版）。
 */
public final class ModConfig {

    private static final String DEFAULT_YAML = """
            music:
              max-queue-size: 1000
              max-search-results: 5
              default-volume: 100
              default-bassboost: 0
              default-source: all
              per-source-limit: 5
              default-group: 音乐
              auto-join-group: true
              auto-group:
                enabled: true
                name: 音乐
                password: ""
                persistent: true
              admins: []
              all-sources:
                youtube: true
                soundcloud: true
              command-cooldown-ms: 1000
              http:
                preflight: true
                preflight-timeout-ms: 4000
                failure-cache-seconds: 60

            language:
              default: zh_cn
              use-client-locale: true

            sources:
              kugou:
                cookie: ""
              kugouconcept:
                cookie: ""
              netease:
                cookie: ""
              bilibili:
                enabled: true

            bossbar:
              enabled: true
              update-interval-ticks: 20
              color: BLUE
              overlay: PROGRESS

            lyrics:
              enabled: true
              offset-ms: 0
              color: blue
              bold: true

            web:
              enabled: false
              port: 14514
              token: ""
              public-url: ""
            """;

    private static Map<String, Object> root = new LinkedHashMap<>();

    private ModConfig() {
    }

    public static void load() {
        try {
            File file = new File("config/simplevoicechatmusic.yml");

            if (!file.isFile()) {
                if (file.getParentFile() != null) {
                    file.getParentFile().mkdirs();
                }

                Files.writeString(file.toPath(), DEFAULT_YAML, StandardCharsets.UTF_8);
                SimpleVoiceChatMusicFabric.LOGGER.info("Created " + file.getPath());
            }

            String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            Object parsed = new Yaml().load(text);
            root = parsed instanceof Map<?, ?> map ? cast(map) : new LinkedHashMap<>();
            SimpleVoiceChatMusicFabric.LOGGER.info("Loaded config");
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not load config: " + e.getMessage());
            root = new LinkedHashMap<>();
        }
    }

    private static Map<String, Object> cast(Map<?, ?> map) {
        Map<String, Object> result = new LinkedHashMap<>();

        for (Map.Entry<?, ?> entry : map.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }

        return result;
    }

    @SuppressWarnings("unchecked")
    private static Object get(String path) {
        Object current = root;

        for (String part : path.split("\\.")) {
            if (!(current instanceof Map<?, ?> map)) {
                return null;
            }

            current = ((Map<String, Object>) map).get(part);
        }

        return current;
    }

    public static int queueSize() {
        Object value = get("music.max-queue-size");
        return value instanceof Number number ? Math.max(1, Math.min(5000, number.intValue())) : 1000;
    }

    public static int defaultVolume() {
        Object value = get("music.default-volume");
        return value instanceof Number number ? Math.max(0, Math.min(100, number.intValue())) : 100;
    }

    public static boolean lyricsEnabled() {
        Object value = get("lyrics.enabled");
        return !(value instanceof Boolean bool) || bool;
    }

    public static String defaultSource() {
        Object value = get("music.default-source");
        return value == null ? "all" : String.valueOf(value).trim().toLowerCase();
    }

    public static int perSourceLimit() {
        Object value = get("music.per-source-limit");
        return value instanceof Number number ? Math.max(1, Math.min(30, number.intValue())) : 5;
    }

    public static boolean isAdmin(java.util.UUID uuid, String name) {
        Object value = get("music.admins");

        if (!(value instanceof java.util.List<?> list)) {
            return false;
        }

        for (Object entry : list) {
            String text = String.valueOf(entry).trim();

            if (text.equalsIgnoreCase(uuid.toString()) || text.equalsIgnoreCase(name)) {
                return true;
            }
        }

        return false;
    }

    public static int commandCooldownMs() {
        Object value = get("music.command-cooldown-ms");
        return value instanceof Number number ? Math.max(0, Math.min(60000, number.intValue())) : 1000;
    }

    public static boolean preflightEnabled() {
        Object value = get("music.http.preflight");
        return !(value instanceof Boolean bool) || bool;
    }

    public static int preflightTimeoutMs() {
        Object value = get("music.http.preflight-timeout-ms");
        return value instanceof Number number ? Math.max(500, Math.min(30000, number.intValue())) : 4000;
    }

    public static int failureCacheSeconds() {
        Object value = get("music.http.failure-cache-seconds");
        return value instanceof Number number ? Math.max(0, Math.min(3600, number.intValue())) : 60;
    }

    public static String defaultLanguage() {        Object value = get("language.default");
        String code = value == null ? "zh_cn" : String.valueOf(value).trim().toLowerCase();

        return code.equals("en_us") ? "en_us" : "zh_cn";
    }

    public static boolean useClientLocale() {
        Object value = get("language.use-client-locale");
        return !(value instanceof Boolean bool) || bool;
    }

    public static String defaultGroup() {
        Object value = get("music.default-group");
        return value == null ? "音乐" : String.valueOf(value).trim();
    }

    /**
     * 自动创建的语音组名：优先 auto-group.name，回退旧键 default-group。
     */
    public static String autoGroupName() {
        Object value = get("music.auto-group.name");

        if (value != null && !String.valueOf(value).isBlank()) {
            return String.valueOf(value).trim();
        }

        return defaultGroup();
    }

    public static String autoGroupPassword() {
        Object value = get("music.auto-group.password");
        return value == null ? "" : String.valueOf(value).trim();
    }

    public static boolean autoGroupPersistent() {
        Object value = get("music.auto-group.persistent");
        return !(value instanceof Boolean bool) || bool;
    }

    public static boolean autoJoinGroup() {
        Object value = get("music.auto-group.enabled");

        if (value instanceof Boolean bool) {
            return bool;
        }

        Object legacy = get("music.auto-join-group");
        return !(legacy instanceof Boolean old) || old;
    }

    public static float defaultBassboost() {
        Object value = get("music.default-bassboost");
        double raw = value instanceof Number number ? number.doubleValue() : 0.0D;
        return (float) Math.max(0.0D, Math.min(200.0D, raw));
    }

    public static int maxSearchResults() {
        Object value = get("music.max-search-results");

        if (value instanceof Number number) {
            return Math.max(1, Math.min(50, number.intValue()));
        }

        return perSourceLimit();
    }

    public static boolean allSourcesYoutube() {
        Object value = get("music.all-sources.youtube");
        return !(value instanceof Boolean bool) || bool;
    }

    public static boolean allSourcesSoundcloud() {
        Object value = get("music.all-sources.soundcloud");
        return !(value instanceof Boolean bool) || bool;
    }

    public static boolean bossBarEnabled() {
        Object value = get("bossbar.enabled");
        return !(value instanceof Boolean bool) || bool;
    }

    public static int bossBarIntervalTicks() {
        Object value = get("bossbar.update-interval-ticks");
        return value instanceof Number number ? Math.max(5, Math.min(200, number.intValue())) : 20;
    }

    public static String bossBarColor() {
        Object value = get("bossbar.color");
        return value == null ? "BLUE" : String.valueOf(value).trim().toUpperCase();
    }

    public static String bossBarOverlay() {
        Object value = get("bossbar.overlay");
        return value == null ? "PROGRESS" : String.valueOf(value).trim().toUpperCase();
    }

    public static int lyricsOffsetMs() {
        Object value = get("lyrics.offset-ms");
        return value instanceof Number number ? Math.max(-10000, Math.min(10000, number.intValue())) : 0;
    }

    public static String lyricsColor() {
        Object value = get("lyrics.color");
        return value == null ? "blue" : String.valueOf(value).trim();
    }

    public static boolean lyricsBold() {
        Object value = get("lyrics.bold");
        return !(value instanceof Boolean bool) || bool;
    }

    public static boolean webEnabled() {
        Object value = get("web.enabled");
        return value instanceof Boolean bool && bool;
    }

    public static int webPort() {
        Object value = get("web.port");
        return value instanceof Number number ? number.intValue() : 14514;
    }

    public static String webToken() {
        Object value = get("web.token");
        return value == null ? "" : String.valueOf(value).trim();
    }

    /**
     * 对外可访问的网页地址（如 https://music.example.com）。
     * 留空时 /music listen 使用 localhost + 端口。
     */
    public static String webPublicUrl() {
        Object value = get("web.public-url");
        return value == null ? "" : String.valueOf(value).trim();
    }

    public static String cookie(String source) {
        Object value = get("sources." + source + ".cookie");
        return value == null ? "" : String.valueOf(value).trim();
    }
}
