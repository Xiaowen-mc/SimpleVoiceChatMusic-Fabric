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
              default-volume: 100
              default-source: all
              per-source-limit: 5
              default-group: 音乐
              auto-join-group: true
              admins: []

            sources:
              kugou:
                cookie: ""
              kugouconcept:
                cookie: ""
              netease:
                cookie: ""
              bilibili:
                enabled: true

            lyrics:
              enabled: true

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

    public static String defaultGroup() {
        Object value = get("music.default-group");
        return value == null ? "音乐" : String.valueOf(value).trim();
    }

    public static boolean autoJoinGroup() {
        Object value = get("music.auto-join-group");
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
