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
              empty: "队列为空"
              entry: "{index}. {track}"
              more: "… 还有 {count} 首"
            now-playing:
              nothing: "当前没有播放"
              line: "正在播放：{track}"
              info: "进度：{position} / {duration} · 音量：{volume}% · 低音：{bass} · 循环：{loop}"
            volume:
              current: "音量：{value}%"
            bass:
              current: "低音增强：{value}"
            loop:
              current: "循环模式：{mode}"
            source:
              current: "默认音源：{source}"
              set: "默认音源已切换为：{source}"
              reset: "已恢复服务器默认音源：{source}"
              unknown: "未知音源：{input}"
            menu:
              title: "音乐播放器"
              nothing: "当前没有播放"
              now: "当前：{track}"
              status: "队列 {queue} 首 · 音量 {volume}% · 低音 {bass} · 循环 {loop} · 音源 {source}"
              pause: "暂停"
              resume: "继续"
              skip: "跳过"
              stop: "停止"
              volume-up: "音量 +10"
              volume-down: "音量 -10"
              bass-up: "低音 +25"
              bass-down: "低音 -25"
              loop: "循环"
              source: "音源"
              collect: "收藏"
              queue: "队列"
              web: "网页收听"
              refresh: "刷新"
              close: "关闭"
              hint: "输入歌名或链接后点「播放」；「搜索」会把结果发到聊天栏"
              query-label: "歌名 / 链接"
              play: "播放"
              search: "搜索"
              volume-body: "当前音量：{volume}%"
              clear-queue: "清空队列"
              library-open: "打开目录"
              catalogue-play: "播放整个目录"
              catalogue-delete: "删除目录"
              settings: "设置"
              advanced: "高级"
              advanced-body: "重置播放器 / 登录音源 / 注册语音服务"
              back: "返回"
              volume: "音量"
              library: "我的音乐"
              now-playing: "正在播放详情"
              reset: "重置播放器"
              login-netease: "登录网易云"
              login-bilibili: "登录 B 站"
              logout: "退出登录"
              register: "检查语音服务"
            login:
              status-header: "—— 账号状态 ——"
              status-hint: "/music login <平台> 扫码；<平台> status / logout / cookie <值>"
              logged-in: "已登录"
              logged-in-as: "已登录（{nickname}）"
              not-logged-in: "未登录"
              platform-line: "  {platform}：{state}"
              unknown-platform: "未知平台，可用：netease / bilibili / kugou / kugouconcept"
              no-permission: "你没有权限管理登录"
              player-only: "该命令只能由玩家执行"
              logout: "已退出 {platform} 登录"
              logout-all: "已退出全部账号登录"
              cookie-checking: "正在验证 {platform} Cookie…"
              cookie-required: "Cookie 里需要包含 {cookie}"
              cookie-ok: "{platform} 登录成功：{nickname}"
              cookie-invalid: "{platform} Cookie 无效"
              failed: "登录失败：{reason}"
            catalogue:
              collected: "已收藏到「{list}」：{track}"
              already: "已在「{list}」中"
              empty: "「{list}」还是空的，用 /music collect 收藏当前歌曲"
              header: "—— {name} ({count}) ——"
              play-queued: "已开始播放「{name}」（{count} 首）"
            web:
              disabled: "网页收听未启用（web.enabled: false）"
              listen: "网页收听："
              localhost-hint: "把 localhost 换成服务器地址即可；也可在配置里设置 web.public-url"
              hover: "点击打开网页播放器"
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
              empty: "Queue is empty"
              entry: "{index}. {track}"
              more: "… {count} more"
            now-playing:
              nothing: "Nothing is playing"
              line: "Now playing: {track}"
              info: "Position: {position} / {duration} · Volume: {volume}% · Bass: {bass} · Loop: {loop}"
            volume:
              current: "Volume: {value}%"
            bass:
              current: "Bass: {value}"
            loop:
              current: "Loop mode: {mode}"
            source:
              current: "Default source: {source}"
              set: "Default source changed to: {source}"
              reset: "Default source restored: {source}"
              unknown: "Unknown source: {input}"
            menu:
              title: "Music Player"
              nothing: "Nothing is playing"
              now: "Now: {track}"
              status: "Queue {queue} · Volume {volume}% · Bass {bass} · Loop {loop} · Source {source}"
              pause: "Pause"
              resume: "Resume"
              skip: "Skip"
              stop: "Stop"
              volume-up: "Volume +10"
              volume-down: "Volume -10"
              bass-up: "Bass +25"
              bass-down: "Bass -25"
              loop: "Loop"
              source: "Source"
              collect: "Collect"
              queue: "Queue"
              web: "Web player"
              refresh: "Refresh"
              close: "Close"
              hint: "Type a song name or URL, then Play; Search prints results to chat"
              query-label: "Song name / URL"
              play: "Play"
              search: "Search"
              volume-body: "Current volume: {volume}%"
              clear-queue: "Clear queue"
              library-open: "Open"
              catalogue-play: "Play all"
              catalogue-delete: "Delete"
              settings: "Settings"
              advanced: "Advanced"
              advanced-body: "Reset player / login sources / register voice service"
              back: "Back"
              volume: "Volume"
              library: "My music"
              now-playing: "Now playing"
              reset: "Reset player"
              login-netease: "Login NetEase"
              login-bilibili: "Login Bilibili"
              logout: "Logout"
              register: "Check voice service"
            login:
              status-header: "-- Account status --"
              status-hint: "/music login <platform> to scan; <platform> status / logout / cookie <value>"
              logged-in: "Logged in"
              logged-in-as: "Logged in ({nickname})"
              not-logged-in: "Not logged in"
              platform-line: "  {platform}: {state}"
              unknown-platform: "Unknown platform, use: netease / bilibili / kugou / kugouconcept"
              no-permission: "You are not allowed to manage logins"
              player-only: "Player only command"
              logout: "Logged out of {platform}"
              logout-all: "Logged out of all accounts"
              cookie-checking: "Validating {platform} cookie…"
              cookie-required: "The cookie must contain {cookie}"
              cookie-ok: "{platform} login succeeded: {nickname}"
              cookie-invalid: "Invalid {platform} cookie"
              failed: "Login failed: {reason}"
            catalogue:
              collected: "Collected into \"{list}\": {track}"
              already: "Already in \"{list}\""
              empty: "\"{list}\" is empty, use /music collect to save the current song"
              header: "-- {name} ({count}) --"
              play-queued: "Playing \"{name}\" ({count} tracks)"
            web:
              disabled: "Web player is disabled (web.enabled: false)"
              listen: "Web player:"
              localhost-hint: "Replace localhost with your server address, or set web.public-url"
              hover: "Open the web player"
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

        return apply(text, key, placeholders);
    }

    /**
     * 玩家当前使用的语言代码。
     */
    public static String code(net.minecraft.server.level.ServerPlayer player) {
        String explicit = normalize(PlayerPreferences.language(player.getUUID()));

        if (explicit != null) {
            return explicit;
        }

        if (ModConfig.useClientLocale()) {
            String client = normalize(player.clientInformation().language());

            if (client != null) {
                return client;
            }
        }

        return ModConfig.defaultLanguage();
    }

    public static String tr(net.minecraft.server.level.ServerPlayer player, String key,
                            String... placeholders) {
        java.util.Map<String, Object> map = code(player).equals("en_us") ? english : chinese;
        String text = raw(map, key);

        if (text == null) {
            text = raw(chinese, key);
        }

        return apply(text, key, placeholders);
    }

    private static String apply(String text, String key, String... placeholders) {
        if (text == null) {
            return key;
        }

        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            text = text.replace("{" + placeholders[i] + "}", placeholders[i + 1]);
        }

        return text;
    }

    private static String normalize(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String value = raw.trim().toLowerCase(java.util.Locale.ROOT);

        if (value.startsWith("zh")) {
            return "zh_cn";
        }

        if (value.startsWith("en")) {
            return "en_us";
        }

        return null;
    }
}
