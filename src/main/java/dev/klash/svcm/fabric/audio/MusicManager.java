package dev.klash.svcm.fabric.audio;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter;
import com.sedmelluq.discord.lavaplayer.source.http.HttpAudioSourceManager;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * 服务端播放核心（里程碑 1）。
 *
 * <p>每位玩家一个 AudioPlayer 与队列；SVC 音频推送在里程碑 3 接入。</p>
 */
public final class MusicManager {

    public enum LoopMode { OFF, ONE, ALL }

    private static final MusicManager INSTANCE = new MusicManager();

    private final AudioPlayerManager playerManager = new DefaultAudioPlayerManager();
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    private MusicManager() {
        playerManager.registerSourceManager(new HttpAudioSourceManager());
        SimpleVoiceChatMusicFabric.LOGGER.info("Lavaplayer ready (http source)");
    }

    public static MusicManager get() {
        return INSTANCE;
    }

    public AudioPlayerManager playerManager() {
        return playerManager;
    }

    public Session session(ServerPlayer player) {
        return sessions.computeIfAbsent(player.getUUID(), id -> new Session(player));
    }

    public final class Session extends AudioEventAdapter {
        private final UUID uuid;
        private final AudioPlayer player;
        private final LinkedBlockingQueue<AudioTrack> queue = new LinkedBlockingQueue<>();
        private volatile LoopMode loop = LoopMode.OFF;
        private volatile long volume = 100;

        private Session(ServerPlayer player) {
            this.uuid = player.getUUID();
            this.player = playerManager.createPlayer();
            this.player.addListener(this);
        }

        public AudioPlayer player() {
            return player;
        }

        public LoopMode loop() {
            return loop;
        }

        public void loop(LoopMode mode) {
            this.loop = mode;
        }

        public long volume() {
            return volume;
        }

        public void volume(long value) {
            this.volume = Math.max(0, Math.min(100, value));
            player.setVolume((int) volume);
        }

        public boolean enqueue(AudioTrack track) {
            if (player.startTrack(track, true)) {
                return true;
            }

            return queue.offer(track);
        }

        public LinkedBlockingQueue<AudioTrack> queue() {
            return queue;
        }

        @Override
        public void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason reason) {
            if (reason == AudioTrackEndReason.FINISHED || reason == AudioTrackEndReason.LOAD_FAILED) {
                if (loop == LoopMode.ONE) {
                    player.startTrack(track.makeClone(), false);
                    return;
                }

                if (loop == LoopMode.ALL) {
                    queue.offer(track.makeClone());
                }

                AudioTrack next = queue.poll();

                if (next != null) {
                    player.startTrack(next, false);
                }
            }
        }
    }
}
