package dev.klash.svcm.fabric.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每个玩家自己的偏好：默认音源、是否隐藏歌词 / Boss 栏。
 *
 * <p>持久化在 {@code config/simplevoicechatmusic/player-preferences.json}。</p>
 */
public final class PlayerPreferences {

    public enum Source {
        ALL("all", "全部音源"),
        BILIBILI("bilibili", "B 站"),
        NETEASE("netease", "网易云"),
        KUGOU("kugou", "酷狗"),
        KUGOU_CONCEPT("kugouconcept", "酷狗概念版"),
        YOUTUBE("youtube", "YouTube"),
        SOUNDCLOUD("soundcloud", "SoundCloud");

        private final String id;
        private final String label;

        Source(String id, String label) {
            this.id = id;
            this.label = label;
        }

        public String id() {
            return id;
        }

        public String label() {
            return label;
        }

        public static Source fromInput(String raw) {
            String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);

            return switch (value) {
                case "all", "any", "全部", "全部音源" -> ALL;
                case "bilibili", "b站", "哔哩哔哩", "bili" -> BILIBILI;
                case "netease", "网易云", "网易" -> NETEASE;
                case "youtube", "yt" -> YOUTUBE;
                case "soundcloud", "sc" -> SOUNDCLOUD;
                case "kugou", "kg", "酷狗" -> KUGOU;
                case "kugouconcept", "kugou-concept", "kgc", "酷狗概念版", "概念版" -> KUGOU_CONCEPT;
                default -> null;
            };
        }
    }

    private record Pref(Source source, boolean hideLyrics, boolean hideProgress, String language) {
        static final Pref EMPTY = new Pref(null, false, false, "");
    }

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Map<UUID, Pref> CACHE = new ConcurrentHashMap<>();

    private PlayerPreferences() {
    }

    public static void load() {
        CACHE.clear();
        File file = file();

        if (file == null || !file.isFile()) {
            return;
        }

        try {
            JsonObject root = JsonParser.parseString(Files.readString(file.toPath(), StandardCharsets.UTF_8))
                    .getAsJsonObject();

            for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
                UUID uuid;

                try {
                    uuid = UUID.fromString(entry.getKey());
                } catch (IllegalArgumentException e) {
                    continue;
                }

                JsonElement value = entry.getValue();

                if (value.isJsonPrimitive()) {
                    CACHE.put(uuid, new Pref(Source.fromInput(value.getAsString()), false, false, ""));
                    continue;
                }

                if (!value.isJsonObject()) {
                    continue;
                }

                JsonObject object = value.getAsJsonObject();
                CACHE.put(uuid, new Pref(
                        Source.fromInput(stringOf(object, "source")),
                        boolOf(object, "hideLyrics"),
                        boolOf(object, "hideProgress"),
                        stringOf(object, "language")));
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not load player preferences: " + e.getMessage());
        }
    }

    public static Source sourceFor(UUID uuid) {
        Pref pref = CACHE.get(uuid);

        if (pref != null && pref.source() != null) {
            return pref.source();
        }

        Source fallback = Source.fromInput(ModConfig.defaultSource());
        return fallback == null ? Source.ALL : fallback;
    }

    public static void setSource(UUID uuid, Source source) {
        update(uuid, pref -> new Pref(source, pref.hideLyrics(), pref.hideProgress(), pref.language()));
    }

    public static void clearSource(UUID uuid) {
        update(uuid, pref -> new Pref(null, pref.hideLyrics(), pref.hideProgress(), pref.language()));
    }

    public static boolean hideLyrics(UUID uuid) {
        Pref pref = CACHE.get(uuid);
        return pref != null && pref.hideLyrics();
    }

    public static void setHideLyrics(UUID uuid, boolean hidden) {
        update(uuid, pref -> new Pref(pref.source(), hidden, pref.hideProgress(), pref.language()));
    }

    public static boolean hideProgress(UUID uuid) {
        Pref pref = CACHE.get(uuid);
        return pref != null && pref.hideProgress();
    }

    public static void setHideProgress(UUID uuid, boolean hidden) {
        update(uuid, pref -> new Pref(pref.source(), pref.hideLyrics(), hidden, pref.language()));
    }

    public static String language(UUID uuid) {
        Pref pref = CACHE.get(uuid);
        return pref == null ? "" : pref.language();
    }

    public static void setLanguage(UUID uuid, String language) {
        update(uuid, pref -> new Pref(pref.source(), pref.hideLyrics(), pref.hideProgress(),
                language == null ? "" : language));
    }

    private static void update(UUID uuid, java.util.function.UnaryOperator<Pref> operator) {
        CACHE.compute(uuid, (key, current) -> operator.apply(current == null ? Pref.EMPTY : current));
        save();
    }

    private static void save() {
        File file = file();

        if (file == null) {
            return;
        }

        try {
            if (file.getParentFile() != null && !file.getParentFile().isDirectory()) {
                file.getParentFile().mkdirs();
            }

            JsonObject root = new JsonObject();

            CACHE.forEach((uuid, pref) -> {
                JsonObject object = new JsonObject();

                if (pref.source() != null) {
                    object.addProperty("source", pref.source().id());
                }

                object.addProperty("hideLyrics", pref.hideLyrics());
                object.addProperty("hideProgress", pref.hideProgress());

                if (!pref.language().isBlank()) {
                    object.addProperty("language", pref.language());
                }

                root.add(uuid.toString(), object);
            });

            Files.writeString(file.toPath(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not save player preferences: " + e.getMessage());
        }
    }

    private static File file() {
        return new File("config/simplevoicechatmusic/player-preferences.json");
    }

    private static String stringOf(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return "";
        }

        try {
            return object.get(key).getAsString();
        } catch (Exception e) {
            return "";
        }
    }

    private static boolean boolOf(JsonObject object, String key) {
        if (object == null || !object.has(key) || object.get(key).isJsonNull()) {
            return false;
        }

        try {
            return object.get(key).getAsBoolean();
        } catch (Exception e) {
            return false;
        }
    }
}
