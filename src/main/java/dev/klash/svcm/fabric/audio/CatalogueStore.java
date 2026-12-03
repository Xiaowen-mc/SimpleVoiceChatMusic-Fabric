package dev.klash.svcm.fabric.audio;

import com.google.gson.Gson;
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
 * 收藏歌单（每个玩家一个 JSON）。
 */
public final class CatalogueStore {

    public record Entry(String url, String title, String artist) {
    }

    private static final Gson GSON = new Gson();
    private static final File DIR = new File("config/simplevoicechatmusic/catalogue");

    private CatalogueStore() {
    }

    private static File file(UUID uuid) {
        return new File(DIR, uuid + ".json");
    }

    public static List<Entry> list(UUID uuid) {
        try {
            File file = file(uuid);

            if (!file.isFile()) {
                return List.of();
            }

            String json = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            List<Entry> entries = GSON.fromJson(json, new TypeToken<List<Entry>>() {
            }.getType());
            return entries == null ? List.of() : entries;
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not read catalogue: " + e.getMessage());
            return List.of();
        }
    }

    public static boolean add(UUID uuid, String url, String title, String artist) {
        if (url == null || url.isBlank()) {
            return false;
        }

        List<Entry> entries = new ArrayList<>(list(uuid));

        for (Entry entry : entries) {
            if (url.equals(entry.url())) {
                return false;
            }
        }

        entries.add(new Entry(url, title, artist));
        return save(uuid, entries);
    }

    public static boolean remove(UUID uuid, int index) {
        List<Entry> entries = new ArrayList<>(list(uuid));

        if (index < 0 || index >= entries.size()) {
            return false;
        }

        entries.remove(index);
        return save(uuid, entries);
    }

    private static boolean save(UUID uuid, List<Entry> entries) {
        try {
            DIR.mkdirs();
            Files.writeString(file(uuid).toPath(), GSON.toJson(entries), StandardCharsets.UTF_8);
            return true;
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not save catalogue: " + e.getMessage());
            return false;
        }
    }

    public static Map<String, String> asMap(UUID uuid) {
        Map<String, String> map = new LinkedHashMap<>();

        for (Entry entry : list(uuid)) {
            map.put(entry.url(), entry.artist().isBlank() ? entry.title() : entry.artist() + " - " + entry.title());
        }

        return map;
    }
}
