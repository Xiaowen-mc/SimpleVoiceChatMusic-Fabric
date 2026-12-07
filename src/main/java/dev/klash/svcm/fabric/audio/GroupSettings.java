package dev.klash.svcm.fabric.audio;

import dev.klash.svcm.fabric.config.ModConfig;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 每个语音组共享的音量 / 低音 / 循环模式。
 *
 * <p>没有语音组的玩家按自己的 UUID 单独一份，保证单人也能正常用。</p>
 */
public final class GroupSettings {

    private static final Map<String, GroupSettings> SETTINGS = new ConcurrentHashMap<>();

    public volatile int volume;
    public volatile float bassboost;
    public volatile MusicManager.LoopMode loop = MusicManager.LoopMode.OFF;

    private GroupSettings(int volume, float bassboost) {
        this.volume = Math.max(0, Math.min(100, volume));
        this.bassboost = Math.max(0f, Math.min(200f, bassboost));
    }

    public static GroupSettings of(String key) {
        return SETTINGS.computeIfAbsent(key,
                ignored -> new GroupSettings(ModConfig.defaultVolume(), ModConfig.defaultBassboost()));
    }

    public static void clearAll() {
        SETTINGS.clear();
    }
}
