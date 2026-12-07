package dev.klash.svcm.fabric.audio;

import com.sedmelluq.discord.lavaplayer.filter.equalizer.EqualizerFactory;
import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter;
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManager;
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManagers;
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
import dev.klash.svcm.fabric.config.ModConfig;
import dev.klash.svcm.fabric.config.PlayerPreferences;
import dev.klash.svcm.fabric.config.PluginSettings;
import dev.klash.svcm.fabric.voice.SvcmVoicePlugin;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.world.BossEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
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

    private static final ScheduledExecutorService PUMP =
            Executors.newScheduledThreadPool(2, r -> {
                Thread t = new Thread(r, "svcm-audio");
                t.setDaemon(true);
                return t;
            });

    private static final MusicManager INSTANCE = new MusicManager();

    /** 低音增强 EQ 曲线（对齐插件版） */
    private static final float[] BASS_BOOST = {
            0.2f, 0.15f, 0.1f, 0.05f, 0.0f, -0.05f, -0.1f, -0.1f,
            -0.1f, -0.1f, -0.1f, -0.1f, -0.1f, -0.1f, -0.1f
    };

    private final AudioPlayerManager playerManager = new DefaultAudioPlayerManager();
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    private MusicManager() {
        playerManager.getConfiguration().setOutputFormat(StandardAudioDataFormats.DISCORD_PCM_S16_LE);
        playerManager.getConfiguration().setFilterHotSwapEnabled(true);
        registerSources();
        SimpleVoiceChatMusicFabric.LOGGER.info("Lavaplayer ready");

        long interval = Math.max(100L, ModConfig.bossBarIntervalTicks() * 50L);
        PUMP.scheduleAtFixedRate(this::tickDisplays, interval, interval, TimeUnit.MILLISECONDS);
    }

    private void registerSources() {
        List<Class<? extends AudioSourceManager>> excluded = new ArrayList<>(List.of(
                // 使用 v2 的 YouTube 源
                com.sedmelluq.discord.lavaplayer.source.youtube.YoutubeAudioSourceManager.class,
                // HTTP 源自己建，才能配 UA / Referer / 超时
                HttpAudioSourceManager.class,
                // Twitch 初始化会联网，国内网络容易超时
                com.sedmelluq.discord.lavaplayer.source.twitch.TwitchStreamAudioSourceManager.class));

        if (!ModConfig.allSourcesSoundcloud()) {
            excluded.add(com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudAudioSourceManager.class);
        }

        AudioSourceManagers.registerRemoteSources(playerManager, excluded.toArray(new Class[0]));

        if (ModConfig.allSourcesYoutube()) {
            playerManager.registerSourceManager(new dev.lavalink.youtube.YoutubeAudioSourceManager());
        }

        // 直链兜底放最后，避免把平台链接当普通文件
        playerManager.registerSourceManager(createHttpSourceManager());
    }

    private static HttpAudioSourceManager createHttpSourceManager() {
        PluginSettings settings = PluginSettings.get();
        HttpAudioSourceManager manager = new HttpAudioSourceManager();

        manager.configureRequests(config -> org.apache.http.client.config.RequestConfig.copy(config)
                .setConnectTimeout((int) settings.httpConnectTimeoutMs())
                .setSocketTimeout((int) settings.httpReadTimeoutMs())
                .build());

        String userAgent = settings.httpUserAgent();
        String referer = settings.httpReferer();

        manager.configureBuilder(builder -> {
            if (!userAgent.isEmpty() || !referer.isEmpty()) {
                List<org.apache.http.Header> headers = new ArrayList<>();

                if (!userAgent.isEmpty()) {
                    headers.add(new org.apache.http.message.BasicHeader("User-Agent", userAgent));
                }

                if (!referer.isEmpty()) {
                    headers.add(new org.apache.http.message.BasicHeader("Referer", referer));
                }

                builder.setDefaultHeaders(headers);
            }

            builder.addInterceptorFirst((org.apache.http.HttpRequestInterceptor) (request, context) -> {
                if (request.containsHeader("Referer")) {
                    return;
                }

                String host = null;

                try {
                    org.apache.http.HttpHost target =
                            org.apache.http.client.protocol.HttpClientContext.adapt(context).getTargetHost();

                    if (target != null) {
                        host = target.getHostName();
                    }
                } catch (Exception ignored) {
                }

                if (host != null && (host.endsWith("bilivideo.com")
                        || host.endsWith("bilivideo.cn")
                        || host.endsWith("hdslb.com"))) {
                    request.setHeader("Referer", "https://www.bilibili.com/");
                }
            });
        });

        return manager;
    }

    public static MusicManager get() {
        return INSTANCE;
    }

    public AudioPlayerManager playerManager() {
        return playerManager;
    }

    public Iterable<Session> sessions() {
        return sessions.values();
    }

    public Session session(ServerPlayer player) {
        String key = groupKey(player);

        // 语音组内共用同一个播放器：任何成员的命令都作用在正在播放的那个会话上
        for (Session session : sessions.values()) {
            if (session.currentGroupKey().equals(key) && session.active()) {
                return session;
            }
        }

        return sessions.computeIfAbsent(player.getUUID(), id -> new Session(player, key));
    }

    /**
     * 音量 / 低音 / 循环的共享键：在语音组里按组共享，否则按玩家。
     */
    /**
     * 同一语音组只保留一个正在播放的会话（对齐插件版的组播放器）。
     */
    private void stopGroupSiblings(Session self) {
        String key = self.currentGroupKey();

        for (Session other : sessions.values()) {
            if (other != self && other.currentGroupKey().equals(key)) {
                other.stopFromGroup();
            }
        }
    }

    public static String groupKey(ServerPlayer player) {
        VoicechatServerApi api = SvcmVoicePlugin.api();

        if (api != null) {
            VoicechatConnection connection = api.getConnectionOf(player.getUUID());

            if (connection != null && connection.getGroup() != null) {
                return "group:" + connection.getGroup().getId();
            }
        }

        return "player:" + player.getUUID();
    }

    private void tickDisplays() {
        for (Session session : sessions.values()) {
            MinecraftServer server = session.server();

            if (server == null) {
                continue;
            }

            server.execute(() -> {
                try {
                    session.tickDisplay();
                } catch (Exception e) {
                    SimpleVoiceChatMusicFabric.LOGGER.warn("display tick: " + e.getMessage());
                }
            });
        }
    }

    public final class Session extends AudioEventAdapter {
        private final ServerPlayer owner;
        private final AudioPlayer player;
        private final LinkedBlockingQueue<AudioTrack> queue = new LinkedBlockingQueue<>();
        private final MutableAudioFrame frame = new MutableAudioFrame(java.nio.ByteBuffer.allocate(7680));
        private final java.nio.ByteBuffer pcmBuffer = java.nio.ByteBuffer.allocate(1920);
        private final EqualizerFactory equalizer = new EqualizerFactory();
        private GroupSettings settings;
        private String groupKey;
        private float appliedBass = -1f;
        private StaticAudioChannel channel;
        private OpusEncoder encoder;
        private volatile String sourceId = "";
        private volatile String title = "";
        private volatile String artist = "";
        private ServerBossEvent bossBar;
        private java.util.List<dev.klash.svcm.fabric.source.NetEaseApi.LyricLine> lyrics = java.util.List.of();
        private String lyricQuery = "";
        private long lyricRequestedAt = 0L;

        private Session(ServerPlayer player, String groupKey) {
            this.owner = player;
            this.groupKey = groupKey;
            this.settings = GroupSettings.of(groupKey);
            this.player = playerManager.createPlayer();
            this.player.setVolume(settings.volume);
            this.player.setFilterFactory(equalizer);
            this.player.addListener(this);
            applyBass();
        }

        MinecraftServer server() {
            return owner.level().getServer();
        }

        public String ownerName() {
            return owner.getName().getString();
        }

        public String id() {
            return owner.getStringUUID();
        }

        public String currentTitle() {
            AudioTrack track = player.getPlayingTrack();

            if (track == null) {
                return "";
            }

            if (isRealTitle(title)) {
                return title;
            }

            TrackMetadata.Meta meta = TrackMetadata.get(track.getIdentifier());

            if (meta != null && isRealTitle(meta.title())) {
                return meta.title();
            }

            String infoTitle = track.getInfo().title;

            return isRealTitle(infoTitle) ? infoTitle : fromUri(track.getInfo().uri);
        }

        public String currentArtist() {
            AudioTrack track = player.getPlayingTrack();

            if (track == null) {
                return "";
            }

            if (!artist.isBlank()) {
                return artist;
            }

            TrackMetadata.Meta meta = TrackMetadata.get(track.getIdentifier());

            if (meta != null && !meta.author().isBlank()) {
                return meta.author();
            }

            String infoAuthor = track.getInfo().author;

            return infoAuthor == null || infoAuthor.equalsIgnoreCase("unknown artist") ? "" : infoAuthor;
        }

        public boolean paused() {
            return player.isPaused();
        }

        public long volumePercent() {
            return settings.volume;
        }

        public List<String> upcoming(int limit) {
            List<String> result = new java.util.ArrayList<>();

            for (AudioTrack track : queue) {
                if (result.size() >= limit) {
                    break;
                }

                result.add(label(track));
            }

            return result;
        }

        public String currentUrl() {
            AudioTrack track = player.getPlayingTrack();
            return track == null ? "" : track.getInfo().uri;
        }

        public long positionMs() {
            AudioTrack track = player.getPlayingTrack();
            return track == null ? 0L : track.getPosition();
        }

        public long durationMs() {
            AudioTrack track = player.getPlayingTrack();
            return track == null ? 0L : track.getDuration();
        }

        public AudioPlayer player() {
            return player;
        }

        public LoopMode loop() {
            return settings.loop;
        }

        public void loop(LoopMode mode) {
            settings.loop = mode == null ? LoopMode.OFF : mode;
        }

        /**
         * 记录一首歌的显示信息。若这首歌正在播放，则同步刷新当前会话信息。
         */
        public void setInfo(String id, String trackTitle, String trackArtist) {
            if (id == null || id.isBlank()) {
                return;
            }

            TrackMetadata.put(id, trackTitle, trackArtist);
            AudioTrack playing = player.getPlayingTrack();

            if (playing != null && id.equals(playing.getIdentifier())) {
                applyMeta(id, trackTitle, trackArtist);
            }
        }

        private void applyMeta(String id, String trackTitle, String trackArtist) {
            this.sourceId = id == null ? "" : id;
            this.title = trackTitle == null ? "" : trackTitle;
            this.artist = trackArtist == null ? "" : trackArtist;
            this.lyrics = java.util.List.of();
            this.lyricQuery = "";
            this.lyricRequestedAt = 0L;
        }

        @Override
        public void onTrackStart(AudioPlayer audioPlayer, AudioTrack track) {
            String id = track.getIdentifier();
            TrackMetadata.Meta meta = TrackMetadata.get(id);

            if (meta != null) {
                applyMeta(id, meta.title(), meta.author());
                return;
            }

            String infoTitle = track.getInfo().title;
            String infoAuthor = track.getInfo().author;
            applyMeta(id, isRealTitle(infoTitle) ? infoTitle : "",
                    infoAuthor == null || infoAuthor.equalsIgnoreCase("unknown artist") ? "" : infoAuthor);
        }

        public static String label(AudioTrack track) {
            String id = track.getIdentifier();
            TrackMetadata.Meta meta = TrackMetadata.get(id);
            String trackTitle = meta != null && isRealTitle(meta.title()) ? meta.title() : track.getInfo().title;
            String trackArtist = meta != null && !meta.author().isBlank() ? meta.author() : track.getInfo().author;

            if (!isRealTitle(trackTitle)) {
                trackTitle = fromUri(track.getInfo().uri);
            }

            if (trackArtist == null || trackArtist.isBlank()
                    || trackArtist.equalsIgnoreCase("unknown artist")) {
                return trackTitle;
            }

            return trackArtist + " - " + trackTitle;
        }

        private static boolean isRealTitle(String value) {
            return value != null && !value.isBlank() && !value.equalsIgnoreCase("unknown title");
        }

        private void tickDisplay() {
            syncGroupSettings();
            AudioTrack track = player.getPlayingTrack();

            if (track == null || owner.isRemoved()) {
                Spectrum.clear(id());
                hideBossBar();
                return;
            }

            long position = track.getPosition();
            long duration = track.getDuration();
            String displayTitle = currentTitle();
            String displayArtist = currentArtist();

            if (displayTitle.isBlank()) {
                displayTitle = fromUri(track.getInfo().uri);
            }

            String label = displayArtist.isBlank() ? displayTitle : displayArtist + " - " + displayTitle;

            if (label.isBlank()) {
                label = fromUri(track.getInfo().uri);
            }

            boolean showBossBar = ModConfig.bossBarEnabled()
                    && !PlayerPreferences.hideProgress(owner.getUUID());

            if (!showBossBar) {
                hideBossBar();
            } else {
                if (bossBar == null) {
                    bossBar = new ServerBossEvent(java.util.UUID.randomUUID(), Component.literal(label),
                            bossBarColor(), bossBarOverlay());
                    bossBar.addPlayer(owner);
                }

                bossBar.setName(Component.literal(label + "  " + fmt(position) + "/" + fmt(duration)));
                bossBar.setProgress(duration > 0 ? Math.min(1f, (float) position / duration) : 0f);
            }

            if (ModConfig.lyricsEnabled() && !PlayerPreferences.hideLyrics(owner.getUUID())) {
                fetchAndShowLyrics(track, position);
            }
        }

        private static BossEvent.BossBarColor bossBarColor() {
            return switch (ModConfig.bossBarColor()) {
                case "PINK" -> BossEvent.BossBarColor.PINK;
                case "RED" -> BossEvent.BossBarColor.RED;
                case "GREEN" -> BossEvent.BossBarColor.GREEN;
                case "YELLOW" -> BossEvent.BossBarColor.YELLOW;
                case "PURPLE" -> BossEvent.BossBarColor.PURPLE;
                case "WHITE" -> BossEvent.BossBarColor.WHITE;
                default -> BossEvent.BossBarColor.BLUE;
            };
        }

        private static BossEvent.BossBarOverlay bossBarOverlay() {
            return switch (ModConfig.bossBarOverlay()) {
                case "NOTCHED_10" -> BossEvent.BossBarOverlay.NOTCHED_10;
                case "NOTCHED_12" -> BossEvent.BossBarOverlay.NOTCHED_12;
                case "NOTCHED_20" -> BossEvent.BossBarOverlay.NOTCHED_20;
                default -> BossEvent.BossBarOverlay.PROGRESS;
            };
        }

        private static Style lyricsStyle() {
            String color = ModConfig.lyricsColor().toLowerCase(java.util.Locale.ROOT);
            Style style;

            if (color.startsWith("#") && color.length() == 7) {
                try {
                    style = Style.EMPTY.withColor(TextColor.fromRgb(Integer.parseInt(color.substring(1), 16)));
                } catch (NumberFormatException e) {
                    style = Style.EMPTY.withColor(ChatFormatting.BLUE);
                }
            } else {
                ChatFormatting formatting = switch (color) {
                    case "black" -> ChatFormatting.BLACK;
                    case "dark_blue" -> ChatFormatting.DARK_BLUE;
                    case "dark_green" -> ChatFormatting.DARK_GREEN;
                    case "dark_aqua" -> ChatFormatting.DARK_AQUA;
                    case "dark_red" -> ChatFormatting.DARK_RED;
                    case "dark_purple" -> ChatFormatting.DARK_PURPLE;
                    case "gold" -> ChatFormatting.GOLD;
                    case "gray" -> ChatFormatting.GRAY;
                    case "dark_gray" -> ChatFormatting.DARK_GRAY;
                    case "green" -> ChatFormatting.GREEN;
                    case "aqua" -> ChatFormatting.AQUA;
                    case "red" -> ChatFormatting.RED;
                    case "light_purple" -> ChatFormatting.LIGHT_PURPLE;
                    case "yellow" -> ChatFormatting.YELLOW;
                    case "white" -> ChatFormatting.WHITE;
                    default -> ChatFormatting.BLUE;
                };
                style = Style.EMPTY.withColor(formatting);
            }

            return ModConfig.lyricsBold() ? style.withBold(true) : style;
        }

        private void fetchAndShowLyrics(AudioTrack track, long position) {
            String query = currentTitle() + " " + currentArtist();

            if (lyrics.isEmpty() && !query.isBlank()
                    && !query.equals(lyricQuery)
                    && System.currentTimeMillis() - lyricRequestedAt > 3000) {
                lyricQuery = query;
                lyricRequestedAt = System.currentTimeMillis();
                final String q = query;
                final long dur = track.getDuration();
                final String id = sourceId;

                Thread worker = new Thread(() -> {
                    try {
                        java.util.List<dev.klash.svcm.fabric.source.NetEaseApi.LyricLine> lines;
                        String kugouId = dev.klash.svcm.fabric.source.KugouApi.identifierOf(id);

                        if (kugouId != null) {
                            lines = dev.klash.svcm.fabric.source.KugouApi.lyricsFor(kugouId, dur,
                                    currentTitle(), currentArtist());
                        } else {
                            lines = dev.klash.svcm.fabric.source.NetEaseApi.lyricsForTitle(q, dur);
                        }

                        if (lines != null) {
                            this.lyrics = lines;
                        }
                    } catch (Exception ignored) {
                    }
                }, "svcm-lyrics");
                worker.setDaemon(true);
                worker.start();
                return;
            }

            if (lyrics.isEmpty()) {
                return;
            }

            String text = "";
            long target = position + ModConfig.lyricsOffsetMs();

            for (var line : lyrics) {
                if (line.timeMs() <= target) {
                    text = line.text();
                } else {
                    break;
                }
            }

            if (!text.isBlank()) {
                owner.sendSystemMessage(Component.literal(text).withStyle(lyricsStyle()), true);
            }
        }

        private void hideBossBar() {
            if (bossBar != null) {
                bossBar.removePlayer(owner);
                bossBar = null;
            }
        }

        private static String fromUri(String uri) {
            if (uri == null || uri.isBlank()) {
                return "未知歌曲";
            }

            String path = uri;
            int query = path.indexOf('?');

            if (query >= 0) {
                path = path.substring(0, query);
            }

            int slash = path.lastIndexOf('/');
            String name = slash >= 0 ? path.substring(slash + 1) : path;

            try {
                name = java.net.URLDecoder.decode(name, java.nio.charset.StandardCharsets.UTF_8);
            } catch (Exception ignored) {
            }

            int dot = name.lastIndexOf('.');

            if (dot > 0) {
                name = name.substring(0, dot);
            }

            return name.isBlank() ? "未知歌曲" : name;
        }

        private static String fmt(long ms) {
            long seconds = Math.max(0, ms / 1000);
            return String.format("%d:%02d", seconds / 60, seconds % 60);
        }

        public void volume(long value) {
            int clamped = (int) Math.max(0, Math.min(100, value));
            settings.volume = clamped;
            player.setVolume(clamped);
        }

        public float bassboost() {
            return settings.bassboost;
        }

        public void setBassBoost(float percentage) {
            settings.bassboost = Math.max(0f, Math.min(200f, percentage));
            applyBass();
        }

        private void applyBass() {
            float clamped = settings.bassboost;
            appliedBass = clamped;
            float multiplier = clamped / 100.0f;

            for (int i = 0; i < BASS_BOOST.length; i++) {
                equalizer.setGain(i, BASS_BOOST[i] * multiplier);
            }
        }

        private void syncGroupSettings() {
            String liveKey = MusicManager.groupKey(owner);

            if (!liveKey.equals(groupKey)) {
                groupKey = liveKey;
                settings = GroupSettings.of(liveKey);
                appliedBass = -1f;
            }

            if (player.getVolume() != settings.volume) {
                player.setVolume(settings.volume);
            }

            if (Math.abs(appliedBass - settings.bassboost) > 0.01f) {
                applyBass();
            }
        }

        /**
         * /music kill：停掉当前播放并清空队列，保留音量 / 低音设置。
         */
        public void reset() {
            queue.clear();
            player.stopTrack();
            player.setPaused(false);
            applyMeta("", "", "");
            Spectrum.clear(id());
            hideBossBar();
        }

        public boolean enqueue(AudioTrack track) {
            syncGroupSettings();
            ensureChannel();

            if (player.startTrack(track, true)) {
                MusicManager.this.stopGroupSiblings(this);
                return true;
            }

            if (queue.size() >= ModConfig.queueSize()) {
                return false;
            }

            return queue.offer(track);
        }

        String groupKey() {
            return groupKey;
        }

        String currentGroupKey() {
            return MusicManager.groupKey(owner);
        }

        boolean active() {
            return player.getPlayingTrack() != null || !queue.isEmpty();
        }

        void stopFromGroup() {
            queue.clear();
            player.stopTrack();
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
                dev.klash.svcm.fabric.voice.SvcmGroups.autoJoin(owner);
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

            try {
                if (player.provide(frame)) {
                    byte[] data = frame.getData();
                    Spectrum.update(id(), data);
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

                    target.send(encoder.encode(mono));
                }
            } catch (Exception e) {
                SimpleVoiceChatMusicFabric.LOGGER.debug("Audio pump error: " + e.getMessage());
            }
        }

        @Override
        public void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason reason) {
            if (reason != AudioTrackEndReason.FINISHED && reason != AudioTrackEndReason.LOAD_FAILED) {
                return;
            }

            if (settings.loop == LoopMode.ONE) {
                player.startTrack(track.makeClone(), false);
                return;
            }

            if (settings.loop == LoopMode.ALL) {
                queue.offer(track.makeClone());
            }

            AudioTrack next = queue.poll();

            if (next != null) {
                player.startTrack(next, false);
            }
        }
    }
}
