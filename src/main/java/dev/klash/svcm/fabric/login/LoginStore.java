package dev.klash.svcm.fabric.login;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.source.BilibiliApi;
import dev.klash.svcm.fabric.source.KugouApi;
import dev.klash.svcm.fabric.source.NetEaseApi;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 登录凭证持久化：{@code config/simplevoicechatmusic/logins.json}。
 *
 * <p>文件等同于账号密码，不要分享。启动时自动读取并应用到各音源 API。</p>
 */
public final class LoginStore {

    public record Entry(String cookie, String nickname) {
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File FILE = new File("config/simplevoicechatmusic/logins.json");
    private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();

    private LoginStore() {
    }

    public static synchronized void loadAndApply() {
        ENTRIES.clear();

        if (!FILE.isFile()) {
            return;
        }

        try {
            JsonObject root = JsonParser.parseString(Files.readString(FILE.toPath(), StandardCharsets.UTF_8))
                    .getAsJsonObject();

            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonObject()) {
                    continue;
                }

                JsonObject object = entry.getValue().getAsJsonObject();
                String cookie = stringOf(object, "cookie");
                String nickname = stringOf(object, "nickname");

                if (cookie.isBlank()) {
                    continue;
                }

                ENTRIES.put(entry.getKey(), new Entry(cookie, nickname));
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not load login store: " + e.getMessage());
        }

        applyAll();

        if (!ENTRIES.isEmpty()) {
            SimpleVoiceChatMusicFabric.LOGGER.info("Loaded " + ENTRIES.size() + " saved music account(s)");
        }
    }

    private static void applyAll() {
        for (Map.Entry<String, Entry> entry : ENTRIES.entrySet()) {
            applyToApi(entry.getKey(), entry.getValue().cookie());
        }
    }

    private static void applyToApi(String id, String cookie) {
        if (cookie == null || cookie.isBlank()) {
            return;
        }

        if (id.equals(LoginPlatform.NETEASE.id())) {
            NetEaseApi.setCookie(cookie);
        } else if (id.equals(LoginPlatform.BILIBILI.id())) {
            BilibiliApi.setCookie(cookie);
        } else if (id.equals(LoginPlatform.KUGOU.id())) {
            KugouApi.setCookie(KugouApi.Platform.STANDARD, cookie);
        } else if (id.equals(LoginPlatform.KUGOU_CONCEPT.id())) {
            KugouApi.setCookie(KugouApi.Platform.CONCEPT, cookie);
        }
    }

    public static synchronized String cookie(LoginPlatform platform) {
        Entry entry = ENTRIES.get(platform.id());
        return entry == null ? "" : entry.cookie();
    }

    public static synchronized String nickname(LoginPlatform platform) {
        Entry entry = ENTRIES.get(platform.id());
        return entry == null ? "" : entry.nickname();
    }

    public static synchronized boolean isLoggedIn(LoginPlatform platform) {
        Entry entry = ENTRIES.get(platform.id());

        if (entry != null && entry.cookie().contains(platform.requiredCookie())) {
            return true;
        }

        return switch (platform) {
            case NETEASE -> NetEaseApi.isLoggedIn();
            case BILIBILI -> BilibiliApi.isLoggedIn();
            case KUGOU -> !KugouApi.cookie(KugouApi.Platform.STANDARD).isBlank();
            case KUGOU_CONCEPT -> !KugouApi.cookie(KugouApi.Platform.CONCEPT).isBlank();
        };
    }

    public static synchronized void save(LoginPlatform platform, String cookie, String nickname) {
        if (cookie == null || cookie.isBlank()) {
            return;
        }

        ENTRIES.put(platform.id(), new Entry(cookie.trim(), nickname == null ? "" : nickname.trim()));
        applyToApi(platform.id(), cookie);
        write();
    }

    public static synchronized void clear(LoginPlatform platform) {
        ENTRIES.remove(platform.id());
        clearApi(platform);
        write();
    }

    public static synchronized void clearAll() {
        ENTRIES.clear();

        for (LoginPlatform platform : LoginPlatform.values()) {
            clearApi(platform);
        }

        write();
    }

    private static void clearApi(LoginPlatform platform) {
        switch (platform) {
            case NETEASE -> NetEaseApi.setCookie("");
            case BILIBILI -> BilibiliApi.setCookie("");
            case KUGOU -> KugouApi.setCookie(KugouApi.Platform.STANDARD, "");
            case KUGOU_CONCEPT -> KugouApi.setCookie(KugouApi.Platform.CONCEPT, "");
        }
    }

    private static void write() {
        try {
            if (FILE.getParentFile() != null) {
                FILE.getParentFile().mkdirs();
            }

            JsonObject root = new JsonObject();

            for (Map.Entry<String, Entry> entry : ENTRIES.entrySet()) {
                JsonObject object = new JsonObject();
                object.addProperty("cookie", entry.getValue().cookie());
                object.addProperty("nickname", entry.getValue().nickname());
                root.add(entry.getKey(), object);
            }

            Files.writeString(FILE.toPath(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not save login store: " + e.getMessage());
        }
    }

    private static String stringOf(JsonObject object, String key) {
        if (!object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }

        try {
            return object.get(key).getAsString();
        } catch (Exception e) {
            return "";
        }
    }
}
