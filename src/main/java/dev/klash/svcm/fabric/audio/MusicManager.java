package dev.klash.svcm.fabric.audio;

import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter;
import com.sedmelluq.discord.lavaplayer.source.http.HttpAudioSourceManager;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason;
import com.sedmelluq.discord.lavaplayer.track.playback.MutableAudioFrame;
import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.StaticAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.voice.SvcmVoicePlugin;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 服务端播放核心：lavaplayer + SVC 组音频推送。
 */
public final class MusicManager {

    public enum LoopMode { OFF, ONE, ALL }

    private static final MusicManager INSTANCE = new MusicManager();
    private static final ScheduledExecutorService PUMP =
            Executors.newScheduledThreadPool(2, r -> {
                Thread t = new Thread(r, "svcm-audio");
                t.setDaemon(true);
                return t;
            });

    private final AudioPlayerManager playerManager = new DefaultAudioPlayerManager();
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    private MusicManager() {
        playerManager.getConfiguration().setOutputFormat(StandardAudioDataFormats.DISCORD_PCM_S16_LE);
        playerManager.registerSourceManager(new HttpAudioSourceManager());
        SimpleVoiceChatMusicFabric.LOGGER.info("Lavaplayer ready");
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
        private final ServerPlayer owner;
        private final AudioPlayer player;
        private final LinkedBlockingQueue<AudioTrack> queue = new LinkedBlockingQueue<>();
        private final MutableAudioFrame frame = new MutableAudioFrame(java.nio.ByteBuffer.allocate(7680));
        private final java.nio.ByteBuffer pcmBuffer = java.nio.ByteBuffer.allocate(1920);
        private volatile LoopMode loop = LoopMode.OFF;
        private StaticAudioChannel channel;
        private OpusEncoder encoder;
        private long framesSent;
        private Group channelGroup;
        private int groupTicks;

        private Session(ServerPlayer player) {
            this.owner = player;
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

        public void volume(long value) {
            player.setVolume((int) Math.max(0, Math.min(100, value)));
        }

        public boolean enqueue(AudioTrack track) {
            ensureChannel();

            if (player.startTrack(track, true)) {
                return true;
            }

            if (queue.size() >= dev.klash.svcm.fabric.config.ModConfig.queueSize()) {
                return false;
            }

            return queue.offer(track);
        }

        public LinkedBlockingQueue<AudioTrack> queue() {
            return queue;
        }

        private void ensureChannel() {
            if (channel != null) {
                return;
            }

            VoicechatServerApi api = SvcmVoicePlugin.api();

            if (api == null || owner.isRemoved()) {
                return;
            }

            try {
                VoicechatConnection connection = api.getConnectionOf(owner.getUUID());

                if (connection == null) {
                    return;
                }

                channel = api.createStaticAudioChannel(UUID.randomUUID(),
                        api.fromServerLevel(owner.level()), connection);
                channel.setBypassGroupIsolation(true);
                channel.addTarget(connection);
                encoder = api.createEncoder();

                Group group = connection.getGroup();
                this.channelGroup = group;
                MinecraftServer server = owner.level().getServer();

                if (group != null && server != null) {
                    for (ServerPlayer other : server.getPlayerList().getPlayers()) {
                        VoicechatConnection otherConnection = api.getConnectionOf(other.getUUID());

                        if (otherConnection != null && otherConnection.getGroup() != null
                                && group.getId().equals(otherConnection.getGroup().getId())) {
                            channel.addTarget(otherConnection);
                        }
                    }
                }

                SimpleVoiceChatMusicFabric.LOGGER.info("SVC audio channel ready for "
                        + owner.getStringUUID());
                PUMP.scheduleAtFixedRate(this::pump, 0, 20, TimeUnit.MILLISECONDS);
            } catch (Exception e) {
                SimpleVoiceChatMusicFabric.LOGGER.warn("Could not create SVC audio channel: " + e.getMessage());
            }
        }

        private void pump() {
            StaticAudioChannel target = channel;

            if (target == null || encoder == null) {
                return;
            }

            if (player.getPlayingTrack() == null || player.isPaused()) {
                return;
            }

            groupTicks++;

            if (groupTicks % 50 == 0) {
                checkGroup();
            }

            try {
                if (player.provide(frame)) {
                    byte[] data = frame.getData();
                    short[] stereo = new short[data.length / 2];
                    java.nio.ByteBuffer.wrap(data).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                            .asShortBuffer().get(stereo);
                    short[] mono;

                    if (stereo.length >= 1920) {
                        mono = new short[stereo.length / 2];

                        for (int i = 0; i < mono.length; i++) {
                            mono[i] = (short) ((stereo[i * 2] + stereo[i * 2 + 1]) / 2);
                        }
                    } else {
                        mono = stereo;
                    }

                    byte[] opus = encoder.encode(mono);
                    target.send(opus);
                    framesSent++;

                    if (framesSent % 2000 == 0) {
                        SimpleVoiceChatMusicFabric.LOGGER.debug("SVC audio frames sent: " + framesSent);
                    }
                }
            } catch (Exception e) {
                SimpleVoiceChatMusicFabric.LOGGER.debug("Audio pump error: " + e.getMessage());
            }
        }

        private void checkGroup() {
            VoicechatServerApi api = SvcmVoicePlugin.api();

            if (api == null) {
                return;
            }

            VoicechatConnection connection = api.getConnectionOf(owner.getUUID());
            Group now = connection == null ? null : connection.getGroup();
            Group previous = channelGroup;

            if (previous != null && now == null) {
                // 退出群组：停止播放并释放通道
                player.stopTrack();
                queue.clear();
                channelGroup = null;

                if (channel != null) {
                    channel.clearTargets();
                    channel = null;
                    encoder = null;
                }

                owner.sendSystemMessage(Component.literal("已退出语音组，音乐已停止"));
                return;
            }

            if (now != null && channel != null
                    && (previous == null || !previous.getId().equals(now.getId()))) {
                channelGroup = now;
                retarget(api, now);
            }
        }

        private void retarget(VoicechatServerApi api, Group group) {
            if (channel == null || owner.level().getServer() == null) {
                return;
            }

            channel.clearTargets();
            VoicechatConnection self = api.getConnectionOf(owner.getUUID());

            if (self != null) {
                channel.addTarget(self);
            }

            for (ServerPlayer other : owner.level().getServer().getPlayerList().getPlayers()) {
                VoicechatConnection otherConnection = api.getConnectionOf(other.getUUID());

                if (otherConnection != null && otherConnection.getGroup() != null
                        && group.getId().equals(otherConnection.getGroup().getId())) {
                    channel.addTarget(otherConnection);
                }
            }
        }

        @Override
        public void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason reason) {
            if (reason != AudioTrackEndReason.FINISHED && reason != AudioTrackEndReason.LOAD_FAILED) {
                return;
            }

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
