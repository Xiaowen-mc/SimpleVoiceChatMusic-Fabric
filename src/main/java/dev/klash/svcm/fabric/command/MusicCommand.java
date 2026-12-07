package dev.klash.svcm.fabric.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import dev.klash.svcm.fabric.audio.CatalogueStore;
import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.config.Lang;
import dev.klash.svcm.fabric.login.LoginManager;
import dev.klash.svcm.fabric.login.LoginPlatform;
import dev.klash.svcm.fabric.login.LoginStore;
import dev.klash.svcm.fabric.source.BilibiliApi;
import dev.klash.svcm.fabric.source.KugouApi;
import dev.klash.svcm.fabric.source.NetEaseApi;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * /music 命令：播放 / 搜索 / 队列 / 控制。
 */
public final class MusicCommand {

    private MusicCommand() {
    }

    private static net.minecraft.network.chat.MutableComponent c(ChatFormatting color, String text) {
        return Component.literal(text).withStyle(color);
    }

    private static Component clickable(String text, ChatFormatting color, String command, String hover) {
        return Component.literal(text).withStyle(style -> style
                .withColor(color)
                .withClickEvent(new ClickEvent.RunCommand(command))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(build("music"));
        dispatcher.register(build("svcmusic"));
    }

    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> build(String name) {
        return Commands.literal(name)
                .then(Commands.literal("play")
                        .then(Commands.argument("query", StringArgumentType.greedyString())
                                .suggests((context, builder) -> {
                                    builder.suggest("https://");
                                    builder.suggest("bilibili://");
                                    builder.suggest("netease:");
                                    builder.suggest("kugou:");
                                    builder.suggest("ytsearch:");
                                    builder.suggest("scsearch:");
                                    return builder.buildFuture();
                                })
                                .executes(MusicCommand::play)))
                .then(Commands.literal("search")
                        .then(Commands.argument("query", StringArgumentType.greedyString())
                                .executes(MusicCommand::search)))
                .then(Commands.literal("queue").executes(MusicCommand::queue))
                .then(Commands.literal("now-playing").executes(MusicCommand::nowPlaying))
                .then(Commands.literal("playing").executes(MusicCommand::nowPlaying))
                .then(Commands.literal("skip").executes(MusicCommand::skip))
                .then(Commands.literal("pause").executes(ctx -> pause(ctx, true)))
                .then(Commands.literal("resume").executes(ctx -> pause(ctx, false)))
                .then(Commands.literal("stop").executes(MusicCommand::stop))
                .then(Commands.literal("volume")
                        .executes(MusicCommand::volumeInfo)
                        .then(Commands.literal("up").executes(ctx -> volumeDelta(ctx, 10)))
                        .then(Commands.literal("down").executes(ctx -> volumeDelta(ctx, -10)))
                        .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                .suggests((context, builder) -> {
                                    for (String value : List.of("0", "10", "25", "50", "75", "100")) {
                                        builder.suggest(value);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(MusicCommand::volume)))
                .then(Commands.literal("bassboost")
                        .executes(MusicCommand::bassboostInfo)
                        .then(Commands.argument("value",
                                        com.mojang.brigadier.arguments.FloatArgumentType.floatArg(0f, 200f))
                                .suggests((context, builder) -> {
                                    for (String value : List.of("0", "50", "100", "150", "200")) {
                                        builder.suggest(value);
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(MusicCommand::bassboost)))
                .then(Commands.literal("loop")
                        .executes(MusicCommand::loopInfo)
                        .then(Commands.literal("off").executes(ctx -> loop(ctx, MusicManager.LoopMode.OFF)))
                        .then(Commands.literal("one").executes(ctx -> loop(ctx, MusicManager.LoopMode.ONE)))
                        .then(Commands.literal("all").executes(ctx -> loop(ctx, MusicManager.LoopMode.ALL))))
                .then(Commands.literal("source")
                        .executes(MusicCommand::sourceInfo)
                        .then(Commands.argument("source", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (var source : dev.klash.svcm.fabric.config.PlayerPreferences.Source.values()) {
                                        builder.suggest(source.id());
                                    }
                                    builder.suggest("reset");
                                    return builder.buildFuture();
                                })
                                .executes(MusicCommand::source)))
                .then(Commands.literal("lang")
                        .executes(MusicCommand::langInfo)
                        .then(Commands.argument("code", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    builder.suggest("auto");
                                    builder.suggest("zh_cn");
                                    builder.suggest("en_us");
                                    return builder.buildFuture();
                                })
                                .executes(MusicCommand::lang)))
                .then(Commands.literal("listen").executes(MusicCommand::listen))
                .then(Commands.literal("web").executes(MusicCommand::listen))
                .then(Commands.literal("login")
                        .executes(MusicCommand::loginStatusAll)
                        .then(Commands.literal("status").executes(MusicCommand::loginStatusAll))
                        .then(Commands.literal("logout").executes(MusicCommand::loginLogoutAll))
                        .then(Commands.argument("platform", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (var platform : dev.klash.svcm.fabric.login.LoginPlatform.values()) {
                                        builder.suggest(platform.id());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(MusicCommand::loginStart)
                                .then(Commands.literal("status").executes(MusicCommand::loginStatus))
                                .then(Commands.literal("logout").executes(MusicCommand::loginLogout))
                                .then(Commands.literal("cookie")
                                        .then(Commands.argument("cookie", StringArgumentType.greedyString())
                                                .executes(MusicCommand::loginCookie)))))
                .then(Commands.literal("collect")
                        .executes(MusicCommand::collect)
                        .then(Commands.argument("identifier", StringArgumentType.greedyString())
                                .executes(MusicCommand::collectIdentifier)))
                .then(Commands.literal("like").executes(MusicCommand::collect))
                .then(Commands.literal("favourites").executes(MusicCommand::favourites))
                .then(Commands.literal("catalogue")
                        .executes(MusicCommand::catalogueInfo)
                        .then(Commands.literal("list")
                                .executes(MusicCommand::catalogueList)
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MusicCommand::catalogueList)))
                        .then(Commands.literal("create")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MusicCommand::catalogueCreate)))
                        .then(Commands.literal("delete")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MusicCommand::catalogueDelete)))
                        .then(Commands.literal("play")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MusicCommand::cataloguePlay)))
                        .then(Commands.literal("add")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MusicCommand::catalogueAdd)))
                        .then(Commands.literal("remove")
                                .then(Commands.argument("name", StringArgumentType.word())
                                        .then(Commands.argument("index", IntegerArgumentType.integer(1, 10000))
                                                .executes(MusicCommand::catalogueRemove)))))
                .then(Commands.literal("menu-search")
                        .then(Commands.argument("query", StringArgumentType.greedyString())
                                .executes(MusicCommand::search)))
                .then(Commands.literal("menu")
                        .executes(MusicCommand::menu)
                        .then(Commands.literal("main").executes(ctx -> menuPage(ctx, "main")))
                        .then(Commands.literal("queue").executes(ctx -> menuPage(ctx, "queue")))
                        .then(Commands.literal("volume").executes(ctx -> menuPage(ctx, "volume")))
                        .then(Commands.literal("library").executes(ctx -> menuPage(ctx, "library")))
                        .then(Commands.literal("settings").executes(ctx -> menuPage(ctx, "settings")))
                        .then(Commands.literal("advanced").executes(ctx -> menuPage(ctx, "advanced")))
                        .then(Commands.literal("catalogue")
                                .then(Commands.argument("name", StringArgumentType.greedyString())
                                        .executes(MusicCommand::menuCatalogue))))
                .then(Commands.literal("kill").executes(MusicCommand::kill))
                .then(Commands.literal("register").executes(MusicCommand::registerService));
    }

    private static void reply(CommandContext<CommandSourceStack> ctx, Component component) {
        ctx.getSource().sendSuccess(() -> component, false);
    }

    private static void error(CommandContext<CommandSourceStack> ctx, String text) {
        ctx.getSource().sendFailure(c(ChatFormatting.RED, text));
    }

    private static int play(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String query = StringArgumentType.getString(ctx, "query");

        if (player == null) {
            return 0;
        }

        if (!checkCooldown(ctx, player)) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        reply(ctx, c(ChatFormatting.GRAY, Lang.tr(player, "play.resolving", "query", query)));

        Thread worker = new Thread(() -> {
            try {
                Resolved resolved;
                String lower = query.toLowerCase(java.util.Locale.ROOT);

                if (query.startsWith("netease://")) {
                    String url = NetEaseApi.songUrl(Long.parseLong(query.substring("netease://".length())));
                    resolved = url == null || url.isBlank() ? null : new Resolved(url, "", "");
                } else if (lower.startsWith("netease:")) {
                    resolved = resolveNetEase(query.substring("netease:".length()).trim());
                } else if (query.startsWith("kugou://") || query.startsWith("kugouconcept://")) {
                    String url = KugouApi.songUrl(query);
                    var meta = KugouApi.metaFor(query);

                    if (url != null && !url.isBlank()) {
                        KugouApi.remember(url, query);
                    }

                    resolved = url == null || url.isBlank() ? null
                            : new Resolved(url, meta == null ? "" : meta.title(), meta == null ? "" : meta.artist());
                } else if (lower.startsWith("kugouconcept:")) {
                    resolved = resolveKugou(query.substring("kugouconcept:".length()).trim(),
                            KugouApi.Platform.CONCEPT);
                } else if (lower.startsWith("kugou:")) {
                    resolved = resolveKugou(query.substring("kugou:".length()).trim(),
                            KugouApi.Platform.STANDARD);
                } else if (lower.startsWith("bilibili://")) {
                    var audio = BilibiliApi.resolveFromInput(query);
                    resolved = audio == null ? null : new Resolved(audio.url(), audio.title(), audio.author());
                } else if (lower.startsWith("bilibili:")) {
                    resolved = resolveBilibiliInput(query.substring("bilibili:".length()).trim());
                } else if (lower.startsWith("ytsearch:") || lower.startsWith("scsearch:")) {
                    resolved = new Resolved(query, "", "");
                } else if (query.contains("bilibili.com") || query.contains("b23.tv")
                        || query.startsWith("BV") || query.startsWith("av")) {
                    var audio = BilibiliApi.resolveFromInput(query);
                    resolved = audio == null ? null : new Resolved(audio.url(), audio.title(), audio.author());
                } else if (lower.contains("youtube.com") || lower.contains("youtu.be")
                        || lower.contains("soundcloud.com")) {
                    // 交给 lavaplayer 的 YouTube / SoundCloud 音源处理
                    resolved = new Resolved(query, "", "");
                } else if (query.startsWith("http://") || query.startsWith("https://")) {
                    var check = dev.klash.svcm.fabric.util.LinkPreflight.check(query);

                    if (!check.ok()) {
                        error(ctx, "直链不可用：" + check.reason());
                        return;
                    }

                    resolved = new Resolved(query, "", "");
                } else {
                    resolved = resolveByQuery(query,
                            dev.klash.svcm.fabric.config.PlayerPreferences.sourceFor(player.getUUID()));
                }

                if (resolved == null) {
                    error(ctx, Lang.tr("play.not-found", "query", query));
                    return;
                }

                Resolved finalResolved = resolved;
                ctx.getSource().getServer().execute(() -> load(ctx, session, finalResolved));
            } catch (Exception e) {
                error(ctx, "解析异常：" + e.getMessage());
            }
        }, "svcm-resolve");
        worker.setDaemon(true);
        worker.start();

        return 1;
    }

    /**
     * 解析后的播放目标：直链 + 展示用的歌名 / 作者（可能为空）。
     */
    private record Resolved(String url, String title, String artist) {
    }

    /**
     * 按玩家选择的音源把关键词解析成可播放目标。
     */
    private static Resolved resolveByQuery(String query,
                                           dev.klash.svcm.fabric.config.PlayerPreferences.Source source) {
        boolean all = source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.ALL;

        if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.KUGOU) {
            try {
                Resolved resolved = resolveKugou(query, KugouApi.Platform.STANDARD);

                if (resolved != null) {
                    return resolved;
                }
            } catch (Exception ignored) {
            }
        }

        if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.KUGOU_CONCEPT) {
            try {
                Resolved resolved = resolveKugou(query, KugouApi.Platform.CONCEPT);

                if (resolved != null) {
                    return resolved;
                }
            } catch (Exception ignored) {
            }
        }

        if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.NETEASE) {
            try {
                Resolved resolved = resolveNetEase(query);

                if (resolved != null) {
                    return resolved;
                }
            } catch (Exception ignored) {
            }
        }

        if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.BILIBILI) {
            try {
                Resolved resolved = resolveBilibili(query);

                if (resolved != null) {
                    return resolved;
                }
            } catch (Exception ignored) {
            }
        }

        if (source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.YOUTUBE) {
            return new Resolved("ytsearch:" + query, "", "");
        }

        if (source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.SOUNDCLOUD) {
            return new Resolved("scsearch:" + query, "", "");
        }

        if (all) {
            if (dev.klash.svcm.fabric.config.ModConfig.allSourcesYoutube()) {
                return new Resolved("ytsearch:" + query, "", "");
            }

            if (dev.klash.svcm.fabric.config.ModConfig.allSourcesSoundcloud()) {
                return new Resolved("scsearch:" + query, "", "");
            }
        }

        return null;
    }

    private static Resolved resolveKugou(String query, KugouApi.Platform platform) throws Exception {
        boolean loggedIn = !KugouApi.cookie(platform).isBlank();

        for (var song : KugouApi.search(query, 8, 1, platform)) {
            if (song.vip() && !loggedIn) {
                continue;
            }

            String url = KugouApi.songUrl(song.identifier());

            if (url != null && !url.isBlank()) {
                KugouApi.remember(url, song.identifier());
                return new Resolved(url, song.title(), song.artist());
            }
        }

        return null;
    }

    private static Resolved resolveNetEase(String query) throws Exception {
        boolean loggedIn = NetEaseApi.isLoggedIn();

        for (var song : NetEaseApi.search(query, 5)) {
            if (song.vip() && !loggedIn) {
                continue;
            }

            String url = NetEaseApi.songUrl(song.id());

            if (url != null && !url.isBlank()) {
                NetEaseApi.remember(url, song);
                return new Resolved(url, song.title(), song.artist());
            }
        }

        return null;
    }

    private static Resolved resolveBilibili(String query) throws Exception {
        for (var video : BilibiliApi.search(query, 3)) {
            var audio = BilibiliApi.resolveFromInput(video.bvid());

            if (audio != null && audio.url() != null && !audio.url().isBlank()) {
                return new Resolved(audio.url(), audio.title(), audio.author());
            }
        }

        return null;
    }

    private static void load(CommandContext<CommandSourceStack> ctx, MusicManager.Session session,
                             Resolved resolved) {
        load(ctx, session, resolved, true);
    }

    private static void load(CommandContext<CommandSourceStack> ctx, MusicManager.Session session,
                             Resolved resolved, boolean announce) {
        MusicManager.get().playerManager().loadItemOrdered(session, resolved.url(), new AudioLoadResultHandler() {
            private void play(AudioTrack track) {
                if (!session.enqueue(track)) {
                    error(ctx, "队列已满（上限 "
                            + dev.klash.svcm.fabric.config.ModConfig.queueSize() + " 首）");
                    return;
                }

                session.setInfo(track.getIdentifier(),
                        firstNonBlank(resolved.title(), track.getInfo().title),
                        firstNonBlank(resolved.artist(), track.getInfo().author));

                if (!resolved.url().equals(track.getIdentifier())) {
                    session.setInfo(resolved.url(), resolved.title(), resolved.artist());
                }

                if (announce) {
                    reply(ctx, c(ChatFormatting.GREEN, Lang.tr("play.queued", "track", title(track))));
                }
            }

            @Override
            public void trackLoaded(AudioTrack track) {
                play(track);
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                List<AudioTrack> tracks = playlist.getTracks();

                if (tracks.isEmpty()) {
                    error(ctx, "没有找到结果");
                    return;
                }

                play(tracks.get(0));
            }

            @Override
            public void noMatches() {
                error(ctx, Lang.tr("play.failed", "reason", resolved.url()));
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                error(ctx, Lang.tr("play.failed", "reason", String.valueOf(exception.getMessage())));
            }
        });
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank() && !first.equalsIgnoreCase("unknown title")) {
            return first;
        }

        if (second != null && !second.isBlank() && !second.equalsIgnoreCase("unknown title")
                && !second.equalsIgnoreCase("unknown artist")) {
            return second;
        }

        return "";
    }

    private static int search(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String query = StringArgumentType.getString(ctx, "query");

        if (player != null && !checkCooldown(ctx, player)) {
            return 0;
        }

        reply(ctx, c(ChatFormatting.GRAY, Lang.tr("search.searching", "query", query)));

        int limit = dev.klash.svcm.fabric.config.ModConfig.maxSearchResults();
        var source = player == null ? dev.klash.svcm.fabric.config.PlayerPreferences.Source.ALL
                : dev.klash.svcm.fabric.config.PlayerPreferences.sourceFor(player.getUUID());
        boolean all = source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.ALL;

        Thread worker = new Thread(() -> {
            if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.BILIBILI) {
                try {
                    reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source", "B站")));

                    for (var video : BilibiliApi.search(query, limit)) {
                        var line = Component.literal("  " + video.title())
                                .withStyle(ChatFormatting.WHITE)
                                .append(Component.literal(" / " + video.author()).withStyle(ChatFormatting.GRAY))
                                .append(Component.literal("  "))
                                .append(clickable("[播放]", ChatFormatting.GREEN,
                                        "/music play https://www.bilibili.com/video/" + video.bvid(),
                                        "点击播放"))
                                .append(Component.literal(" "))
                                .append(clickable("[收藏]", ChatFormatting.GOLD,
                                        "/music collect bilibili://" + video.bvid(),
                                        "收藏到我的喜欢"));
                        reply(ctx, line);
                    }
                } catch (Exception e) {
                    error(ctx, Lang.tr("search.failed", "reason", "B站: " + e.getMessage()));
                }
            }

            if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.KUGOU
                    || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.KUGOU_CONCEPT) {
                KugouApi.Platform platform = source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.KUGOU_CONCEPT
                        ? KugouApi.Platform.CONCEPT : KugouApi.Platform.STANDARD;

                try {
                    reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source",
                            platform == KugouApi.Platform.CONCEPT ? "酷狗概念版" : "酷狗")));

                    for (var song : KugouApi.search(query, limit, 1, platform)) {
                        var line = Component.literal("  " + song.displayName())
                                .withStyle(song.vip() ? ChatFormatting.GOLD : ChatFormatting.WHITE)
                                .append(Component.literal(song.vip() ? " [VIP]" : "").withStyle(ChatFormatting.GOLD))
                                .append(Component.literal("  "))
                                .append(clickable("[播放]", ChatFormatting.GREEN,
                                        "/music play " + song.identifier(), "点击播放"))
                                .append(Component.literal(" "))
                                .append(clickable("[收藏]", ChatFormatting.GOLD,
                                        "/music collect " + song.identifier(), "收藏到我的喜欢"));
                        reply(ctx, line);
                    }
                } catch (Exception e) {
                    error(ctx, Lang.tr("search.failed", "reason", "酷狗: " + e.getMessage()));
                }
            }

            if (all || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.NETEASE) {
                try {
                    reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source", "网易云")));

                    for (var song : NetEaseApi.search(query, limit)) {
                        var line = Component.literal("  " + song.artist() + " - " + song.title())
                                .withStyle(ChatFormatting.WHITE)
                                .append(Component.literal(song.vip() ? " [VIP]" : "").withStyle(ChatFormatting.GOLD))
                                .append(Component.literal("  "))
                                .append(clickable("[播放]", ChatFormatting.GREEN,
                                        "/music play netease://" + song.id(), "点击播放"))
                                .append(Component.literal(" "))
                                .append(clickable("[收藏]", ChatFormatting.GOLD,
                                        "/music collect netease://" + song.id(), "收藏到我的喜欢"));
                        reply(ctx, line);
                    }
                } catch (Exception e) {
                    error(ctx, Lang.tr("search.failed", "reason", "网易云: " + e.getMessage()));
                }
            }

            if ((all && dev.klash.svcm.fabric.config.ModConfig.allSourcesYoutube())
                    || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.YOUTUBE) {
                lavaSearch(ctx, "ytsearch:", query, limit, "YouTube");
            }

            if ((all && dev.klash.svcm.fabric.config.ModConfig.allSourcesSoundcloud())
                    || source == dev.klash.svcm.fabric.config.PlayerPreferences.Source.SOUNDCLOUD) {
                lavaSearch(ctx, "scsearch:", query, limit, "SoundCloud");
            }
        }, "svcm-search");
        worker.setDaemon(true);
        worker.start();

        return 1;
    }

    /**
     * 用 lavaplayer 的搜索音源（YouTube / SoundCloud）列出结果。
     */
    private static void lavaSearch(CommandContext<CommandSourceStack> ctx, String prefix,
                                   String query, int limit, String label) {
        try {
            com.sedmelluq.discord.lavaplayer.track.AudioItem item =
                    MusicManager.get().playerManager().loadItemSync(prefix + query);
            List<AudioTrack> tracks;

            if (item instanceof AudioPlaylist playlist) {
                tracks = playlist.getTracks();
            } else if (item instanceof AudioTrack track) {
                tracks = List.of(track);
            } else {
                return;
            }

            reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source", label)));

            for (int i = 0; i < Math.min(limit, tracks.size()); i++) {
                AudioTrack track = tracks.get(i);
                String title = track.getInfo().title == null || track.getInfo().title.isBlank()
                        ? track.getInfo().uri : track.getInfo().title;
                String author = track.getInfo().author == null ? "" : track.getInfo().author;
                String uri = track.getInfo().uri;
                var line = Component.literal("  " + (author.isBlank() ? title : author + " - " + title))
                        .withStyle(ChatFormatting.WHITE)
                        .append(Component.literal("  "))
                        .append(clickable("[播放]", ChatFormatting.GREEN, "/music play " + uri, "点击播放"))
                        .append(Component.literal(" "))
                        .append(clickable("[收藏]", ChatFormatting.GOLD,
                                "/music collect " + uri, "收藏到我的喜欢"));
                reply(ctx, line);
            }
        } catch (Exception e) {
            error(ctx, Lang.tr("search.failed", "reason", label + ": " + e.getMessage()));
        }
    }

    private static Resolved resolveBilibiliInput(String value) throws Exception {
        if (value == null || value.isBlank()) {
            return null;
        }

        String input = value.startsWith("http://") || value.startsWith("https://")
                ? value : "bilibili://" + value;
        var audio = BilibiliApi.resolveFromInput(input);
        return audio == null ? null : new Resolved(audio.url(), audio.title(), audio.author());
    }

    private static int nowPlaying(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        AudioTrack track = session.player().getPlayingTrack();

        if (track == null) {
            reply(ctx, c(ChatFormatting.GRAY, Lang.tr(player, "now-playing.nothing")));
            return 1;
        }

        reply(ctx, c(ChatFormatting.AQUA, Lang.tr(player, "now-playing.line",
                "track", MusicManager.Session.label(track))));
        reply(ctx, c(ChatFormatting.GRAY, Lang.tr(player, "now-playing.info",
                "position", fmt(track.getPosition()),
                "duration", fmt(track.getDuration()),
                "volume", String.valueOf(session.volumePercent()),
                "bass", formatBass(session.bassboost()),
                "loop", session.loop().name().toLowerCase(java.util.Locale.ROOT))));
        return 1;
    }

    private static int bassboostInfo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        float value = MusicManager.get().session(player).bassboost();
        reply(ctx, c(ChatFormatting.AQUA, Lang.tr(player, "bass.current", "value", formatBass(value)))
                .append(c(ChatFormatting.GRAY, "（/music bassboost <0-200>）")));
        return 1;
    }

    private static int bassboost(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        float value = com.mojang.brigadier.arguments.FloatArgumentType.getFloat(ctx, "value");
        MusicManager.get().session(player).setBassBoost(value);
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr(player, "bass.current", "value", formatBass(value))));
        return 1;
    }

    private static int loopInfo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.LoopMode mode = MusicManager.get().session(player).loop();
        reply(ctx, c(ChatFormatting.AQUA, Lang.tr(player, "loop.current",
                        "mode", mode.name().toLowerCase(java.util.Locale.ROOT)))
                .append(c(ChatFormatting.GRAY, "（/music loop off|one|all）")));
        return 1;
    }

    private static int sourceInfo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        var current = dev.klash.svcm.fabric.config.PlayerPreferences.sourceFor(player.getUUID());
        reply(ctx, c(ChatFormatting.AQUA, "默认音源：")
                .append(c(ChatFormatting.WHITE, current.label())));
        reply(ctx, c(ChatFormatting.GRAY, "可选："));

        for (var source : dev.klash.svcm.fabric.config.PlayerPreferences.Source.values()) {
            String command = "/music source " + source.id();
            reply(ctx, Component.literal("  " + source.label()).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("  "))
                    .append(clickable("[切换]", ChatFormatting.GREEN, command, "点击切换音源")));
        }

        reply(ctx, c(ChatFormatting.GRAY, "  /music source reset  恢复服务器默认"));
        return 1;
    }

    private static int source(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String input = StringArgumentType.getString(ctx, "source");

        if (input.equalsIgnoreCase("reset") || input.equalsIgnoreCase("auto")
                || input.equals("默认")) {
            dev.klash.svcm.fabric.config.PlayerPreferences.clearSource(player.getUUID());
            reply(ctx, c(ChatFormatting.GREEN, "已恢复服务器默认音源："
                    + dev.klash.svcm.fabric.config.PlayerPreferences.sourceFor(player.getUUID()).label()));
            return 1;
        }

        var source = dev.klash.svcm.fabric.config.PlayerPreferences.Source.fromInput(input);

        if (source == null) {
            error(ctx, "未知音源：" + input);
            return 1;
        }

        dev.klash.svcm.fabric.config.PlayerPreferences.setSource(player.getUUID(), source);
        reply(ctx, c(ChatFormatting.GREEN, "默认音源已切换为：" + source.label()));
        return 1;
    }

    private static final java.util.Set<java.util.UUID> KILL_WARNED =
            java.util.concurrent.ConcurrentHashMap.newKeySet();

    private static int kill(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        if (!isAdmin(ctx, player)) {
            error(ctx, "你没有权限重置播放器");
            return 0;
        }

        if (KILL_WARNED.add(player.getUUID())) {
            reply(ctx, c(ChatFormatting.YELLOW, "再次执行 /music kill 确认重置播放器"));
            return 1;
        }

        KILL_WARNED.remove(player.getUUID());
        MusicManager.get().session(player).reset();
        reply(ctx, c(ChatFormatting.GREEN, "播放器已重置"));
        return 1;
    }

    private static int registerService(CommandContext<CommandSourceStack> ctx) {
        var api = dev.klash.svcm.fabric.voice.SvcmVoicePlugin.api();

        if (api == null) {
            error(ctx, "语音服务还没就绪，请确认 Simple Voice Chat 已加载");
            return 0;
        }

        reply(ctx, c(ChatFormatting.GREEN, "语音服务已就绪"));
        return 1;
    }

    private static boolean isAdmin(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        return dev.klash.svcm.fabric.config.ModConfig.isAdmin(
                player.getUUID(), player.getName().getString())
                || ctx.getSource().permissions().hasPermission(
                        net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    private static String formatBass(float value) {
        if (Math.abs(value - Math.round(value)) < 0.001f) {
            return Integer.toString(Math.round(value));
        }

        return String.format(java.util.Locale.ROOT, "%.1f", value);
    }

    private static String fmt(long ms) {
        long seconds = Math.max(0, ms / 1000);
        return String.format("%d:%02d", seconds / 60, seconds % 60);
    }

    private static int langInfo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String code = Lang.code(player);
        String explicit = dev.klash.svcm.fabric.config.PlayerPreferences.language(player.getUUID());
        reply(ctx, c(ChatFormatting.AQUA, "当前语言：")
                .append(c(ChatFormatting.WHITE, code))
                .append(c(ChatFormatting.GRAY, explicit.isBlank()
                        ? "（auto：跟随客户端）" : "（已手动设置）")));
        return 1;
    }

    private static int lang(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String input = StringArgumentType.getString(ctx, "code").trim().toLowerCase(java.util.Locale.ROOT);

        if (input.equals("auto") || input.equals("reset")) {
            dev.klash.svcm.fabric.config.PlayerPreferences.setLanguage(player.getUUID(), "");
            reply(ctx, c(ChatFormatting.GREEN, "语言已设为自动（跟随客户端）"));
            return 1;
        }

        String code = input.startsWith("zh") ? "zh_cn" : input.startsWith("en") ? "en_us" : null;

        if (code == null) {
            error(ctx, "可用语言：auto / zh_cn / en_us");
            return 1;
        }

        dev.klash.svcm.fabric.config.PlayerPreferences.setLanguage(player.getUUID(), code);
        reply(ctx, c(ChatFormatting.GREEN, "语言已切换为：" + code));
        return 1;
    }

    private static int listen(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String disabled = player == null ? "网页收听未启用（web.enabled: false）"
                : Lang.tr(player, "web.disabled");

        if (!dev.klash.svcm.fabric.config.ModConfig.webEnabled()) {
            error(ctx, disabled);
            return 1;
        }

        String token = dev.klash.svcm.fabric.config.ModConfig.webToken();
        String base = dev.klash.svcm.fabric.config.ModConfig.webPublicUrl();

        if (base.isBlank()) {
            base = "http://localhost:" + dev.klash.svcm.fabric.config.ModConfig.webPort() + "/";
        } else if (!base.endsWith("/")) {
            base = base + "/";
        }

        String url = token.isEmpty() ? base : base + "?token=" + token;
        String finalUrl = url;
        String label = player == null ? "网页收听：" : Lang.tr(player, "web.listen");
        String hover = player == null ? "点击打开网页播放器" : Lang.tr(player, "web.hover");

        reply(ctx, c(ChatFormatting.AQUA, label).append(Component.literal(url)
                .withStyle(style -> style
                        .withColor(ChatFormatting.WHITE)
                        .withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(finalUrl)))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))))));

        if (dev.klash.svcm.fabric.config.ModConfig.webPublicUrl().isBlank()) {
            reply(ctx, c(ChatFormatting.GRAY, player == null
                    ? "把 localhost 换成服务器地址即可；也可在配置里设置 web.public-url"
                    : Lang.tr(player, "web.localhost-hint")));
        }

        return 1;
    }

    private static int menuPage(CommandContext<CommandSourceStack> ctx, String page) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            error(ctx, Lang.tr("login.player-only"));
            return 0;
        }

        switch (page) {
            case "queue" -> dev.klash.svcm.fabric.ui.MusicMenu.openQueue(player);
            case "volume" -> dev.klash.svcm.fabric.ui.MusicMenu.openVolume(player);
            case "library" -> dev.klash.svcm.fabric.ui.MusicMenu.openLibrary(player);
            case "settings" -> dev.klash.svcm.fabric.ui.MusicMenu.openSettings(player);
            case "advanced" -> dev.klash.svcm.fabric.ui.MusicMenu.openAdvanced(player);
            default -> dev.klash.svcm.fabric.ui.MusicMenu.openMain(player);
        }

        return 1;
    }

    private static int menuCatalogue(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        dev.klash.svcm.fabric.ui.MusicMenu.openCatalogue(player,
                StringArgumentType.getString(ctx, "name"));
        return 1;
    }

    private static int menu(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            error(ctx, Lang.tr("general.player-only"));
            return 0;
        }

        try {
            if (dev.klash.svcm.fabric.network.MenuNetwork.openMenu(player)) {
                return 1;
            }

            dev.klash.svcm.fabric.ui.MusicMenu.open(player);
        } catch (Exception e) {
            error(ctx, "打开菜单失败：" + e.getMessage());
        }

        return 1;
    }

    private static ServerPlayer loginActor(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            error(ctx, "该命令只能由玩家执行");
            return null;
        }

        if (!isAdmin(ctx, player)) {
            error(ctx, Lang.tr(player, "login.no-permission"));
            return null;
        }

        return player;
    }

    private static int loginStatusAll(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = loginActor(ctx);

        if (player == null) {
            return 0;
        }

        reply(ctx, c(ChatFormatting.AQUA, Lang.tr(player, "login.status-header")));

        for (LoginPlatform platform : LoginPlatform.values()) {
            reply(ctx, loginLine(player, platform));
        }

        reply(ctx, c(ChatFormatting.GRAY, Lang.tr(player, "login.status-hint")));
        return 1;
    }

    private static Component loginLine(ServerPlayer player, LoginPlatform platform) {
        boolean loggedIn = LoginStore.isLoggedIn(platform);
        String nickname = LoginStore.nickname(platform);
        Component state = loggedIn
                ? Component.literal(nickname.isBlank()
                                ? Lang.tr(player, "login.logged-in")
                                : Lang.tr(player, "login.logged-in-as", "nickname", nickname))
                        .withStyle(ChatFormatting.GREEN)
                : Component.literal(Lang.tr(player, "login.not-logged-in")).withStyle(ChatFormatting.RED);
        return Component.literal("  " + platform.label() + "：").withStyle(ChatFormatting.GRAY)
                .append(state);
    }

    private static int loginStart(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = loginActor(ctx);

        if (player == null) {
            return 0;
        }

        LoginPlatform platform = LoginPlatform.parse(StringArgumentType.getString(ctx, "platform"));

        if (platform == null) {
            error(ctx, Lang.tr(player, "login.unknown-platform"));
            return 1;
        }

        LoginManager.start(player, platform);
        return 1;
    }

    private static int loginStatus(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = loginActor(ctx);

        if (player == null) {
            return 0;
        }

        LoginPlatform platform = LoginPlatform.parse(StringArgumentType.getString(ctx, "platform"));

        if (platform == null) {
            error(ctx, Lang.tr(player, "login.unknown-platform"));
            return 1;
        }

        reply(ctx, loginLine(player, platform));
        return 1;
    }

    private static int loginLogout(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = loginActor(ctx);

        if (player == null) {
            return 0;
        }

        LoginPlatform platform = LoginPlatform.parse(StringArgumentType.getString(ctx, "platform"));

        if (platform == null) {
            error(ctx, Lang.tr(player, "login.unknown-platform"));
            return 1;
        }

        LoginStore.clear(platform);
        reply(ctx, c(ChatFormatting.GREEN,
                Lang.tr(player, "login.logout", "platform", platform.label())));
        return 1;
    }

    private static int loginLogoutAll(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = loginActor(ctx);

        if (player == null) {
            return 0;
        }

        LoginStore.clearAll();
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr(player, "login.logout-all")));
        return 1;
    }

    private static int loginCookie(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = loginActor(ctx);

        if (player == null) {
            return 0;
        }

        LoginPlatform platform = LoginPlatform.parse(StringArgumentType.getString(ctx, "platform"));

        if (platform == null) {
            error(ctx, Lang.tr(player, "login.unknown-platform"));
            return 1;
        }

        String cookie = StringArgumentType.getString(ctx, "cookie").trim();

        if (cookie.isBlank() || !cookie.contains(platform.requiredCookie())) {
            error(ctx, Lang.tr(player, "login.cookie-required",
                    "cookie", platform.requiredCookie()));
            return 1;
        }

        reply(ctx, c(ChatFormatting.GRAY, Lang.tr(player, "login.cookie-checking",
                "platform", platform.label())));
        final LoginPlatform target = platform;
        final String value = cookie;
        final ServerPlayer actor = player;

        Thread worker = new Thread(() -> {
            try {
                String nickname = "";

                switch (target) {
                    case NETEASE -> {
                        String fetched = NetEaseApi.loginWithCookie(value);

                        if (fetched == null) {
                            errorAsync(ctx, Lang.tr(actor, "login.cookie-invalid",
                                    "platform", target.label()));
                            return;
                        }

                        nickname = fetched;
                    }
                    case BILIBILI -> {
                        String fetched = BilibiliApi.nickname(value);

                        if (fetched == null) {
                            errorAsync(ctx, Lang.tr(actor, "login.cookie-invalid",
                                    "platform", target.label()));
                            return;
                        }

                        BilibiliApi.setCookie(value);
                        nickname = fetched;
                    }
                    default -> KugouApi.setCookie(
                            target == LoginPlatform.KUGOU_CONCEPT
                                    ? KugouApi.Platform.CONCEPT : KugouApi.Platform.STANDARD,
                            value);
                }

                LoginStore.save(target, value, nickname);
                String display = nickname.isBlank() ? target.label() : nickname;
                async(ctx, () -> reply(ctx, c(ChatFormatting.GREEN,
                        Lang.tr(actor, "login.cookie-ok",
                                "platform", target.label(), "nickname", display))));
            } catch (Exception e) {
                errorAsync(ctx, Lang.tr(actor, "login.failed", "reason", String.valueOf(e.getMessage())));
            }
        }, "svcm-login-cookie");
        worker.setDaemon(true);
        worker.start();
        return 1;
    }

    private static void async(CommandContext<CommandSourceStack> ctx, Runnable task) {
        ctx.getSource().getServer().execute(task);
    }

    private static void errorAsync(CommandContext<CommandSourceStack> ctx, String text) {
        async(ctx, () -> error(ctx, text));
    }

    private static int collect(CommandContext<CommandSourceStack> ctx) {
        return collectCurrent(ctx, CatalogueStore.DEFAULT_LIST);
    }

    private static int collectIdentifier(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String identifier = StringArgumentType.getString(ctx, "identifier").trim();

        if (identifier.isBlank()) {
            error(ctx, "用法：/music collect <链接或标识>");
            return 1;
        }

        boolean added = CatalogueStore.add(player.getUUID(), CatalogueStore.DEFAULT_LIST,
                identifier, "", "");
        reply(ctx, c(added ? ChatFormatting.GREEN : ChatFormatting.YELLOW,
                added ? "已收藏到「我的喜欢」" : "已在收藏中"));
        return 1;
    }

    private static int collectCurrent(CommandContext<CommandSourceStack> ctx, String listName) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        AudioTrack track = session.player().getPlayingTrack();

        if (track == null) {
            error(ctx, "当前没有播放");
            return 1;
        }

        boolean added = CatalogueStore.add(player.getUUID(), listName, track.getIdentifier(),
                session.currentTitle(), session.currentArtist());
        reply(ctx, c(added ? ChatFormatting.GREEN : ChatFormatting.YELLOW,
                added ? Lang.tr(player, "catalogue.collected",
                        "list", listName, "track", MusicManager.Session.label(track))
                        : Lang.tr(player, "catalogue.already", "list", listName)));
        return 1;
    }

    private static int favourites(CommandContext<CommandSourceStack> ctx) {
        return listCatalogue(ctx, CatalogueStore.DEFAULT_LIST);
    }

    private static int catalogueInfo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        var lists = CatalogueStore.lists(player.getUUID());
        reply(ctx, c(ChatFormatting.AQUA, "—— 我的音乐 (" + lists.size() + " 个目录) ——"));

        for (String name : lists) {
            int size = CatalogueStore.list(player.getUUID(), name).size();
            var line = Component.literal("  " + name + " (" + size + ")").withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("  "))
                    .append(clickable("[查看]", ChatFormatting.AQUA,
                            "/music catalogue list " + name, "查看目录内容"))
                    .append(Component.literal(" "))
                    .append(clickable("[播放]", ChatFormatting.GREEN,
                            "/music catalogue play " + name, "播放整个目录"));

            if (!name.equalsIgnoreCase(CatalogueStore.DEFAULT_LIST)) {
                line = line.append(Component.literal(" "))
                        .append(clickable("[删除]", ChatFormatting.RED,
                                "/music catalogue delete " + name, "删除这个目录"));
            }

            reply(ctx, line);
        }

        reply(ctx, c(ChatFormatting.GRAY,
                "/music catalogue create <名字> | add <名字> | remove <名字> <序号>"));
        return 1;
    }

    private static int catalogueList(CommandContext<CommandSourceStack> ctx) {
        return listCatalogue(ctx, nameArgument(ctx));
    }

    private static int listCatalogue(CommandContext<CommandSourceStack> ctx, String name) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        if (!CatalogueStore.has(player.getUUID(), name)) {
            error(ctx, "没有这个目录：" + name);
            return 1;
        }

        var entries = CatalogueStore.list(player.getUUID(), name);

        if (entries.isEmpty()) {
            reply(ctx, c(ChatFormatting.GRAY, Lang.tr(player, "catalogue.empty", "list", name)));
            return 1;
        }

        reply(ctx, c(ChatFormatting.AQUA, "—— " + name + " (" + entries.size() + ") ——"));
        int index = 1;

        for (var entry : entries) {
            String entryArtist = entry.artist() == null ? "" : entry.artist();
            String entryTitle = entry.title() == null ? "" : entry.title();
            String label = entryArtist.isBlank()
                    ? (entryTitle.isBlank() ? entry.url() : entryTitle)
                    : entryArtist + " - " + entryTitle;
            reply(ctx, Component.literal("  " + index + ". " + label).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("  "))
                    .append(clickable("[播放]", ChatFormatting.GREEN, "/music play " + entry.url(), "点击播放"))
                    .append(Component.literal(" "))
                    .append(clickable("[移除]", ChatFormatting.RED,
                            "/music catalogue remove " + name + " " + index, "从目录移除")));
            index++;
        }

        return 1;
    }

    private static int catalogueCreate(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String name = nameArgument(ctx);
        boolean created = CatalogueStore.create(player.getUUID(), name);
        reply(ctx, c(created ? ChatFormatting.GREEN : ChatFormatting.RED,
                created ? "已创建目录：" + name : "目录已存在或名字不合法"));
        return 1;
    }

    private static int catalogueDelete(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String name = nameArgument(ctx);
        boolean deleted = CatalogueStore.delete(player.getUUID(), name);
        reply(ctx, c(deleted ? ChatFormatting.GREEN : ChatFormatting.RED,
                deleted ? "已删除目录：" + name : "不能删除该目录（「我的喜欢」不可删）"));
        return 1;
    }

    private static int catalogueAdd(CommandContext<CommandSourceStack> ctx) {
        return collectCurrent(ctx, nameArgument(ctx));
    }

    private static int cataloguePlay(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String name = nameArgument(ctx);
        var entries = CatalogueStore.list(player.getUUID(), name);

        if (entries.isEmpty()) {
            error(ctx, "「" + name + "」没有歌曲");
            return 1;
        }

        MusicManager.Session session = MusicManager.get().session(player);

        for (var entry : entries) {
            load(ctx, session, new Resolved(entry.url(),
                    entry.title() == null ? "" : entry.title(),
                    entry.artist() == null ? "" : entry.artist()), false);
        }

        reply(ctx, c(ChatFormatting.GREEN, Lang.tr(player, "catalogue.play-queued",
                "name", name, "count", String.valueOf(entries.size()))));
        return 1;
    }

    private static int catalogueRemove(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        String name = StringArgumentType.getString(ctx, "name");
        int index = IntegerArgumentType.getInteger(ctx, "index") - 1;
        boolean removed = CatalogueStore.remove(player.getUUID(), name, index);
        reply(ctx, c(removed ? ChatFormatting.GREEN : ChatFormatting.RED,
                removed ? "已从「" + name + "」移除第 " + (index + 1) + " 首" : "序号无效或目录不存在"));
        return 1;
    }

    private static String nameArgument(CommandContext<CommandSourceStack> ctx) {
        try {
            String name = StringArgumentType.getString(ctx, "name");
            return name == null || name.isBlank() ? CatalogueStore.DEFAULT_LIST : name.trim();
        } catch (IllegalArgumentException e) {
            return CatalogueStore.DEFAULT_LIST;
        }
    }

    private static int queue(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        AudioTrack current = session.player().getPlayingTrack();
        String now = current == null ? "无" : MusicManager.Session.label(current);

        reply(ctx, c(ChatFormatting.AQUA, "当前：")
                .append(c(ChatFormatting.WHITE, now))
                .append(c(ChatFormatting.GRAY, " | 队列：" + session.queue().size() + " 首")));

        var upcoming = session.upcoming(10);

        for (int i = 0; i < upcoming.size(); i++) {
            reply(ctx, c(ChatFormatting.GRAY, "  " + (i + 1) + ". ")
                    .append(c(ChatFormatting.WHITE, upcoming.get(i))));
        }

        if (session.queue().size() > upcoming.size()) {
            reply(ctx, c(ChatFormatting.DARK_GRAY,
                    "  … 还有 " + (session.queue().size() - upcoming.size()) + " 首"));
        }

        return 1;
    }

    private static int skip(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        session.player().stopTrack();
        AudioTrack next = session.queue().poll();

        if (next != null) {
            session.player().startTrack(next, false);
        }

        reply(ctx, c(ChatFormatting.GREEN, Lang.tr("control.skipped")));
        return 1;
    }

    private static int pause(CommandContext<CommandSourceStack> ctx, boolean paused) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.get().session(player).player().setPaused(paused);
        reply(ctx, c(ChatFormatting.GREEN, paused ? Lang.tr("control.paused") : Lang.tr("control.resumed")));
        return 1;
    }

    private static int stop(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        session.queue().clear();
        session.player().stopTrack();
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr("control.stopped")));
        return 1;
    }

    private static int volumeInfo(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        long current = MusicManager.get().session(player).volumePercent();
        reply(ctx, c(ChatFormatting.AQUA, Lang.tr(player, "volume.current",
                        "value", String.valueOf(current)))
                .append(c(ChatFormatting.GRAY, "（/music volume <0-100> 或 up / down）")));
        return 1;
    }

    private static int volumeDelta(CommandContext<CommandSourceStack> ctx, int delta) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        long value = Math.max(0, Math.min(100, session.volumePercent() + delta));
        session.volume(value);
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr(player, "volume.current", "value", String.valueOf(value))));
        return 1;
    }

    private static int volume(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        int value = IntegerArgumentType.getInteger(ctx, "value");
        MusicManager.get().session(player).volume(value);
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr(player, "control.volume", "value", String.valueOf(value))));
        return 1;
    }

    private static int loop(CommandContext<CommandSourceStack> ctx, MusicManager.LoopMode mode) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.get().session(player).loop(mode);
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr(player, "control.loop",
                "mode", mode.name().toLowerCase())));
        return 1;
    }

    private static final java.util.Map<java.util.UUID, Long> COOLDOWNS =
            new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * /music play、/music search 的命令冷却。
     */
    private static boolean checkCooldown(CommandContext<CommandSourceStack> ctx, ServerPlayer player) {
        long cooldown = dev.klash.svcm.fabric.config.ModConfig.commandCooldownMs();

        if (cooldown <= 0) {
            return true;
        }

        long now = System.currentTimeMillis();
        Long last = COOLDOWNS.get(player.getUUID());

        if (last != null && now - last < cooldown) {
            error(ctx, "操作太快，请稍后再试");
            return false;
        }

        COOLDOWNS.put(player.getUUID(), now);
        return true;
    }

    private static String title(AudioTrack track) {
        String title = track.getInfo().title;

        if (title == null || title.isBlank() || title.equalsIgnoreCase("unknown title")) {
            return track.getInfo().uri;
        }

        String author = track.getInfo().author;
        return author == null || author.isBlank() ? title : author + " - " + title;
    }
}
