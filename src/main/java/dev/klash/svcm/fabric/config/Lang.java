package dev.klash.svcm.fabric.config;

import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 语言文件（纯文本 + {占位符}）。
 */
public final class Lang {

    private static final String ZH = """
            general:
              usage: "用法：/music play <链接|歌名> | search | queue | skip | pause | resume | stop | volume | loop"
              player-only: "该命令只能由玩家执行"
              unknown-command: "未知子命令"
            play:
              resolving: "正在解析：{query}"
              queued: "已加入队列：{track}"
              failed: "播放失败：{reason}"
              not-found: "没有找到：{query}"
              vip-only: "当前结果都不可播放（多为 VIP 歌曲），请换关键词或使用直链"
            search:
              searching: "搜索中：{query}"
              header: "—— {source} ——"
              failed: "搜索失败：{reason}"
            queue:
              current: "当前：{track} | 队列：{count} 首"
            control:
              skipped: "已切歌"
              paused: "已暂停"
              resumed: "已继续"
              stopped: "已停止并清空队列"
              volume: "音量：{value}"
              loop: "循环模式：{mode}"
            """;

    private static final String EN = """
            general:
              usage: "Usage: /music play <url|query> | search | queue | skip | pause | resume | stop | volume | loop"
              player-only: "Player only command"
              unknown-command: "Unknown subcommand"
            play:
              resolving: "Resolving: {query}"
              queued: "Queued: {track}"
              failed: "Playback failed: {reason}"
              not-found: "Not found: {query}"
              vip-only: "No playable result (VIP tracks), try another keyword or a direct URL"
            search:
              searching: "Searching: {query}"
              header: "-- {source} --"
              failed: "Search failed: {reason}"
            queue:
              current: "Now: {track} | Queue: {count}"
            control:
              skipped: "Skipped"
              paused: "Paused"
              resumed: "Resumed"
              stopped: "Stopped and cleared queue"
              volume: "Volume: {value}"
              loop: "Loop mode: {mode}"
            """;

    private static Map<String, Object> chinese = new LinkedHashMap<>();
    private static Map<String, Object> english = new LinkedHashMap<>();

    private Lang() {
    }

    public static void load() {
        chinese = loadFile("zh_cn", ZH);
        english = loadFile("en_us", EN);
        SimpleVoiceChatMusicFabric.LOGGER.info("Loaded languages");
    }

    private static Map<String, Object> loadFile(String code, String defaults) {
        try {
            File file = new File("config/simplevoicechatmusic/lang/" + code + ".yml");

            if (!file.isFile()) {
                if (file.getParentFile() != null) {
                    file.getParentFile().mkdirs();
                }

                Files.writeString(file.toPath(), defaults, StandardCharsets.UTF_8);
            }

            Object parsed = new Yaml().load(Files.readString(file.toPath(), StandardCharsets.UTF_8));

            if (parsed instanceof Map<?, ?> map) {
                Map<String, Object> result = new LinkedHashMap<>();

                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    result.put(String.valueOf(entry.getKey()), entry.getValue());
                }

                return result;
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not load lang " + code + ": " + e.getMessage());
        }

        return new LinkedHashMap<>();
    }

    @SuppressWarnings("unchecked")
    private static String raw(Map<String, Object> map, String key) {
        Object current = map;

        for (String part : key.split("\\.")) {
            if (!(current instanceof Map<?, ?> nested)) {
                return null;
            }

            current = ((Map<String, Object>) nested).get(part);
        }

        return current == null ? null : String.valueOf(current);
    }

    public static String tr(String key, String... placeholders) {
        String text = raw(chinese, key);

        if (text == null) {
            text = raw(english, key);
        }

        if (text == null) {
            return key;
        }

        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }

        return text;
    }
}
