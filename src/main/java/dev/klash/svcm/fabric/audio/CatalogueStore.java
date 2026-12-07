package dev.klash.svcm.fabric.audio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 玩家收藏目录（歌单）。
 *
 * <p>每个玩家一个 JSON：{@code {"我的喜欢":[...],"自定义歌单":[...]}}。
 * 旧版单列表格式（顶层数组）会自动迁移到「我的喜欢」。</p>
 */
public final class CatalogueStore {

    public record Entry(String url, String title, String artist) {
    }

    public static final String DEFAULT_LIST = "我的喜欢";

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File DIR = new File("config/simplevoicechatmusic/catalogue");

    private CatalogueStore() {
    }

    private static File file(UUID uuid) {
        return new File(DIR, uuid + ".json");
    }

    /**
     * 所有目录名，第一个固定是「我的喜欢」。
     */
    public static List<String> lists(UUID uuid) {
        List<String> result = new ArrayList<>();
        result.add(DEFAULT_LIST);

        for (String name : loadAll(uuid).keySet()) {
            if (!name.equals(DEFAULT_LIST)) {
                result.add(name);
            }
        }

        return result;
    }

    public static boolean has(UUID uuid, String name) {
        return lists(uuid).stream().anyMatch(candidate -> candidate.equalsIgnoreCase(name));
    }

    public static List<Entry> list(UUID uuid) {
        return list(uuid, DEFAULT_LIST);
    }

    public static List<Entry> list(UUID uuid, String name) {
        Map<String, List<Entry>> all = loadAll(uuid);

        for (Map.Entry<String, List<Entry>> entry : all.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(name)) {
                return entry.getValue();
            }
        }

        return List.of();
    }

    public static boolean create(UUID uuid, String name) {
        String trimmed = cleanName(name);

        if (trimmed.isBlank() || trimmed.equalsIgnoreCase(DEFAULT_LIST)) {
            return false;
        }

        Map<String, List<Entry>> all = loadAll(uuid);

        if (all.keySet().stream().anyMatch(existing -> existing.equalsIgnoreCase(trimmed))) {
            return false;
        }

        all.put(trimmed, new ArrayList<>());
        return saveAll(uuid, all);
    }

    public static boolean delete(UUID uuid, String name) {
        if (name.equalsIgnoreCase(DEFAULT_LIST)) {
            return false;
        }

        Map<String, List<Entry>> all = loadAll(uuid);
        String key = all.keySet().stream()
                .filter(existing -> existing.equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);

        if (key == null) {
            return false;
        }

        all.remove(key);
        return saveAll(uuid, all);
    }

    public static boolean add(UUID uuid, String name, String url, String title, String artist) {
        if (url == null || url.isBlank()) {
            return false;
        }

        Map<String, List<Entry>> all = loadAll(uuid);
        String key = all.keySet().stream()
                .filter(existing -> existing.equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);

        if (key == null) {
            return false;
        }

        List<Entry> entries = all.get(key);

        for (Entry entry : entries) {
            if (url.equals(entry.url())) {
                return false;
            }
        }

        entries.add(new Entry(url, title == null ? "" : title, artist == null ? "" : artist));
        return saveAll(uuid, all);
    }

    public static boolean remove(UUID uuid, String name, int index) {
        Map<String, List<Entry>> all = loadAll(uuid);
        String key = all.keySet().stream()
                .filter(existing -> existing.equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);

        if (key == null) {
            return false;
        }

        List<Entry> entries = all.get(key);

        if (index < 0 || index >= entries.size()) {
            return false;
        }

        entries.remove(index);
        return saveAll(uuid, all);
    }

    public static Map<String, String> asMap(UUID uuid) {
        Map<String, String> map = new LinkedHashMap<>();

        for (Entry entry : list(uuid)) {
            map.put(entry.url(), entry.artist().isBlank() ? entry.title() : entry.artist() + " - " + entry.title());
        }

        return map;
    }

    private static Map<String, List<Entry>> loadAll(UUID uuid) {
        Map<String, List<Entry>> result = new LinkedHashMap<>();
        result.put(DEFAULT_LIST, new ArrayList<>());
        File file = file(uuid);

        if (!file.isFile()) {
            return result;
        }

        try {
            String json = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            JsonElement root = JsonParser.parseString(json);

            if (root.isJsonArray()) {
                // 旧格式：顶层就是「我的喜欢」数组
                List<Entry> entries = GSON.fromJson(root, new TypeToken<List<Entry>>() {
                }.getType());
                result.put(DEFAULT_LIST, entries == null ? new ArrayList<>() : new ArrayList<>(entries));
                return result;
            }

            if (!root.isJsonObject()) {
                return result;
            }

            JsonObject object = root.getAsJsonObject();

            if (object.has("lists") && object.get("lists").isJsonObject()) {
                object = object.getAsJsonObject("lists");
            }

            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                if (!entry.getValue().isJsonArray()) {
                    continue;
                }

                List<Entry> entries = GSON.fromJson(entry.getValue(), new TypeToken<List<Entry>>() {
                }.getType());
                result.put(entry.getKey(), entries == null ? new ArrayList<>() : new ArrayList<>(entries));
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not read catalogue: " + e.getMessage());
        }

        return result;
    }

    private static boolean saveAll(UUID uuid, Map<String, List<Entry>> all) {
        try {
            DIR.mkdirs();
            Files.writeString(file(uuid).toPath(), GSON.toJson(all), StandardCharsets.UTF_8);
            return true;
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not save catalogue: " + e.getMessage());
            return false;
        }
    }

    private static String cleanName(String name) {
        return name == null ? "" : name.trim();
    }
}
