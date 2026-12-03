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
        dispatcher.register(Commands.literal("music")
                .then(Commands.literal("play")
                        .then(Commands.argument("query", StringArgumentType.greedyString())
                                .executes(MusicCommand::play)))
                .then(Commands.literal("search")
                        .then(Commands.argument("query", StringArgumentType.greedyString())
                                .executes(MusicCommand::search)))
                .then(Commands.literal("queue").executes(MusicCommand::queue))
                .then(Commands.literal("now-playing").executes(MusicCommand::queue))
                .then(Commands.literal("skip").executes(MusicCommand::skip))
                .then(Commands.literal("pause").executes(ctx -> pause(ctx, true)))
                .then(Commands.literal("resume").executes(ctx -> pause(ctx, false)))
                .then(Commands.literal("stop").executes(MusicCommand::stop))
                .then(Commands.literal("volume")
                        .then(Commands.argument("value", IntegerArgumentType.integer(0, 100))
                                .executes(MusicCommand::volume)))
                .then(Commands.literal("loop")
                        .then(Commands.literal("off").executes(ctx -> loop(ctx, MusicManager.LoopMode.OFF)))
                        .then(Commands.literal("one").executes(ctx -> loop(ctx, MusicManager.LoopMode.ONE)))
                        .then(Commands.literal("all").executes(ctx -> loop(ctx, MusicManager.LoopMode.ALL))))
                .then(Commands.literal("listen").executes(MusicCommand::listen))
                .then(Commands.literal("login")
                        .then(Commands.argument("source", StringArgumentType.word())
                                .then(Commands.argument("cookie", StringArgumentType.greedyString())
                                        .executes(MusicCommand::login))))
                .then(Commands.literal("collect").executes(MusicCommand::collect))
                .then(Commands.literal("favourites").executes(MusicCommand::favourites))
                .then(Commands.literal("catalogue")
                        .then(Commands.literal("list").executes(MusicCommand::favourites)))
                .then(Commands.literal("menu").executes(ctx -> {
                    ctx.getSource().sendSuccess(() ->
                            c(ChatFormatting.YELLOW, "图形菜单需要安装客户端模组"), false);
                    return 1;
                })));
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

        MusicManager.Session session = MusicManager.get().session(player);
        reply(ctx, c(ChatFormatting.GRAY, Lang.tr("play.resolving", "query", query)));

        Thread worker = new Thread(() -> {
            try {
                String url;
                String chosenTitle = null;
                String chosenArtist = null;

                if (query.startsWith("netease://")) {
                    url = NetEaseApi.songUrl(Long.parseLong(query.substring("netease://".length())));
                } else if (query.startsWith("kugou://") || query.startsWith("kugouconcept://")) {
                    url = KugouApi.songUrl(query);
                } else if (query.contains("bilibili.com") || query.startsWith("BV")
                        || query.startsWith("av")) {
                    var audio = BilibiliApi.resolveFromInput(query);
                    url = audio == null ? null : audio.url();
                } else if (query.startsWith("http://") || query.startsWith("https://")) {
                    url = query;
                } else {
                    var songs = KugouApi.search(query, 8, 1);

                    if (songs.isEmpty()) {
                        error(ctx, Lang.tr("play.not-found", "query", query));
                        return;
                    }

                    url = null;
                    boolean loggedIn = !KugouApi.cookie(KugouApi.Platform.STANDARD).isBlank();
                    chosenTitle = null;
                    chosenArtist = null;

                    for (var song : songs) {
                        if (song.vip() && !loggedIn) {
                            continue;
                        }

                        try {
                            String resolved = KugouApi.songUrl(song.identifier());

                            if (resolved != null && !resolved.isBlank()) {
                                url = resolved;
                                chosenTitle = song.title();
                                chosenArtist = song.artist();
                                break;
                            }
                        } catch (Exception ignored) {
                            // 尝试下一首
                        }
                    }

                    if (url == null || url.isBlank()) {
                        error(ctx, Lang.tr("play.vip-only"));
                        return;
                    }
                }

                if (url == null || url.isBlank()) {
                    error(ctx, Lang.tr("play.failed", "reason", query));
                    return;
                }

                String finalUrl = url;
                String finalTitle = chosenTitle;
                String finalArtist = chosenArtist;
                ctx.getSource().getServer().execute(() -> load(ctx, session, finalUrl, query, finalTitle, finalArtist));
            } catch (Exception e) {
                error(ctx, "解析异常：" + e.getMessage());
            }
        }, "svcm-resolve");
        worker.setDaemon(true);
        worker.start();

        return 1;
    }

    private static void load(CommandContext<CommandSourceStack> ctx, MusicManager.Session session,
                             String url, String query, String metaTitle, String metaArtist) {
        MusicManager.get().playerManager().loadItemOrdered(session, url, new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                session.enqueue(track);
                session.setInfo(url,
                        metaTitle == null ? track.getInfo().title : metaTitle,
                        metaArtist == null ? track.getInfo().author : metaArtist);
                reply(ctx, c(ChatFormatting.GREEN, Lang.tr("play.queued", "track", title(track))));
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                List<AudioTrack> tracks = playlist.getTracks();

                if (tracks.isEmpty()) {
                    error(ctx, "没有找到结果");
                    return;
                }

                session.enqueue(tracks.get(0));
                session.setInfo(url,
                        metaTitle == null ? tracks.get(0).getInfo().title : metaTitle,
                        metaArtist == null ? tracks.get(0).getInfo().author : metaArtist);
                reply(ctx, c(ChatFormatting.GREEN, Lang.tr("play.queued", "track", title(tracks.get(0)))));
            }

            @Override
            public void noMatches() {
                error(ctx, Lang.tr("play.failed", "reason", query));
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                error(ctx, Lang.tr("play.failed", "reason", String.valueOf(exception.getMessage())));
            }
        });
    }

    private static int search(CommandContext<CommandSourceStack> ctx) {
        String query = StringArgumentType.getString(ctx, "query");
        reply(ctx, c(ChatFormatting.GRAY, Lang.tr("search.searching", "query", query)));

        int limit = dev.klash.svcm.fabric.config.ModConfig.perSourceLimit();
        String mode = dev.klash.svcm.fabric.config.ModConfig.defaultSource();
        boolean all = mode.equals("all");

        Thread worker = new Thread(() -> {
            try {
                if (all || mode.equals("bilibili")) {
                reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source", "B站")));

                for (var video : BilibiliApi.search(query, limit)) {
                    var line = Component.literal("  " + video.title())
                            .withStyle(ChatFormatting.WHITE)
                            .append(Component.literal(" / " + video.author()).withStyle(ChatFormatting.GRAY))
                            .append(Component.literal("  "))
                            .append(clickable("[播放]", ChatFormatting.GREEN,
                                    "/music play https://www.bilibili.com/video/" + video.bvid(),
                                    "点击播放"));
                    reply(ctx, line);
                }
                }
            } catch (Exception e) {
                error(ctx, Lang.tr("search.failed", "reason", "B站: " + e.getMessage()));
            }

            try {
                if (all || mode.equals("kugou")) {
                reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source", "酷狗")));

                for (var song : KugouApi.search(query, limit, 1)) {
                    var line = Component.literal("  " + song.displayName())
                            .withStyle(song.vip() ? ChatFormatting.GOLD : ChatFormatting.WHITE)
                            .append(Component.literal(song.vip() ? " [VIP]" : "").withStyle(ChatFormatting.GOLD));
                    reply(ctx, line);
                }
                }
            } catch (Exception e) {
                error(ctx, Lang.tr("search.failed", "reason", "酷狗: " + e.getMessage()));
            }

            try {
                if (all || mode.equals("netease")) {
                reply(ctx, c(ChatFormatting.AQUA, Lang.tr("search.header", "source", "网易云")));

                for (var song : NetEaseApi.search(query, limit)) {
                    var line = Component.literal("  " + song.artist() + " - " + song.title())
                            .withStyle(ChatFormatting.WHITE)
                            .append(Component.literal("  "))
                            .append(clickable("[播放]", ChatFormatting.GREEN,
                                    "/music play netease://" + song.id(), "点击播放"));
                    reply(ctx, line);
                }
                }
            } catch (Exception e) {
                error(ctx, Lang.tr("search.failed", "reason", "网易云: " + e.getMessage()));
            }
        }, "svcm-search");
        worker.setDaemon(true);
        worker.start();

        return 1;
    }

    private static int listen(CommandContext<CommandSourceStack> ctx) {
        var cfg = dev.klash.svcm.fabric.config.ModConfig.class;

        if (!dev.klash.svcm.fabric.config.ModConfig.webEnabled()) {
            error(ctx, "网页收听未启用（web.enabled: false）");
            return 1;
        }

        String token = dev.klash.svcm.fabric.config.ModConfig.webToken();
        String suffix = token.isEmpty() ? "" : "?token=" + token;
        reply(ctx, c(ChatFormatting.AQUA, "网页收听：")
                .append(c(ChatFormatting.WHITE,
                        "http://localhost:" + dev.klash.svcm.fabric.config.ModConfig.webPort()
                                + "/" + suffix)));
        reply(ctx, c(ChatFormatting.GRAY, "把地址中的 localhost 换成服务器地址即可"));
        return 1;
    }

    private static int login(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer caller = ctx.getSource().getPlayer();

        if (caller != null && !dev.klash.svcm.fabric.config.ModConfig.isAdmin(
                caller.getUUID(), caller.getName().getString())) {
            error(ctx, "你不在 music.admins 名单中");
            return 0;
        }

        String source = StringArgumentType.getString(ctx, "source").toLowerCase();
        String cookie = StringArgumentType.getString(ctx, "cookie");

        switch (source) {
            case "kugou" -> KugouApi.setCookie(KugouApi.Platform.STANDARD, cookie);
            case "kugouconcept" -> KugouApi.setCookie(KugouApi.Platform.CONCEPT, cookie);
            case "netease" -> NetEaseApi.setCookie(cookie);
            default -> {
                error(ctx, "未知音源，可用：kugou / kugouconcept / netease");
                return 1;
            }
        }

        reply(ctx, c(ChatFormatting.GREEN, "已设置 " + source + " 登录凭证（本次运行有效）"));
        return 1;
    }

    private static int collect(CommandContext<CommandSourceStack> ctx) {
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

        boolean added = CatalogueStore.add(player.getUUID(), track.getIdentifier(),
                track.getInfo().title, track.getInfo().author);
        reply(ctx, c(added ? ChatFormatting.GREEN : ChatFormatting.YELLOW,
                added ? "已收藏：" + title(track) : "已在收藏中"));
        return 1;
    }

    private static int favourites(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        var entries = CatalogueStore.list(player.getUUID());

        if (entries.isEmpty()) {
            reply(ctx, c(ChatFormatting.GRAY, "收藏夹为空，用 /music collect 收藏当前歌曲"));
            return 1;
        }

        reply(ctx, c(ChatFormatting.AQUA, "—— 收藏 (" + entries.size() + ") ——"));
        int index = 1;

        for (var entry : entries) {
            String label = entry.artist().isBlank() ? entry.title() : entry.artist() + " - " + entry.title();
            reply(ctx, Component.literal("  " + index + ". " + label).withStyle(ChatFormatting.WHITE)
                    .append(Component.literal("  "))
                    .append(clickable("[播放]", ChatFormatting.GREEN, "/music play " + entry.url(), "点击播放")));
            index++;
        }

        return 1;
    }

    private static int queue(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        AudioTrack current = session.player().getPlayingTrack();

        reply(ctx, c(ChatFormatting.AQUA, Lang.tr("queue.current", "track", current == null ? "无" : title(current), "count", String.valueOf(session.queue().size())))
                .append(c(ChatFormatting.WHITE, current == null ? "无" : title(current)))
                .append(c(ChatFormatting.GRAY, " | 队列：" + session.queue().size() + " 首")));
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

    private static int volume(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        int value = IntegerArgumentType.getInteger(ctx, "value");
        MusicManager.get().session(player).volume(value);
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr("control.volume", "value", String.valueOf(value))));
        return 1;
    }

    private static int loop(CommandContext<CommandSourceStack> ctx, MusicManager.LoopMode mode) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.get().session(player).loop(mode);
        reply(ctx, c(ChatFormatting.GREEN, Lang.tr("control.loop", "mode", mode.name().toLowerCase())));
        return 1;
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
