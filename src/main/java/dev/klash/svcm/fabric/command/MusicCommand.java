package dev.klash.svcm.fabric.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.source.BilibiliApi;
import dev.klash.svcm.fabric.source.KugouApi;
import dev.klash.svcm.fabric.source.NetEaseApi;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * /music 命令（里程碑 1：播放 / 搜索 / 队列 / 控制）。
 */
public final class MusicCommand {

    private MusicCommand() {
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
                .then(Commands.literal("now-playing").executes(MusicCommand::now))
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
                .then(Commands.literal("menu").executes(ctx -> {
                    ctx.getSource().sendSuccess(() -> Component.literal("图形菜单需要安装客户端模组"), false);
                    return 1;
                })));
    }

    private static int play(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();
        String query = StringArgumentType.getString(ctx, "query");

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        ctx.getSource().sendSuccess(() -> Component.literal("正在解析：" + query), false);

        Thread worker = new Thread(() -> {
            try {
                String url;

                if (query.startsWith("netease://")) {
                    long id = Long.parseLong(query.substring("netease://".length()));
                    url = NetEaseApi.songUrl(id);
                } else if (query.startsWith("kugou://") || query.startsWith("kugouconcept://")) {
                    url = KugouApi.songUrl(query);
                } else if (query.startsWith("http://") || query.startsWith("https://")) {
                    url = query;
                } else {
                    var songs = KugouApi.search(query, 8, 1);

                    if (songs.isEmpty()) {
                        ctx.getSource().sendFailure(Component.literal("没有找到：" + query));
                        return;
                    }

                    url = null;

                    for (var song : songs) {
                        try {
                            url = KugouApi.songUrl(song.identifier());

                            if (url != null && !url.isBlank()) {
                                break;
                            }
                        } catch (Exception ignored) {
                            // 尝试下一首
                        }
                    }

                    if (url == null || url.isBlank()) {
                        ctx.getSource().sendFailure(Component.literal(
                                "当前结果都不可播放（多为 VIP 歌曲），请换个关键词或使用直链"));
                        return;
                    }
                }

                if (url == null || url.isBlank()) {
                    ctx.getSource().sendFailure(Component.literal("解析失败：" + query));
                    return;
                }

                String finalUrl = url;
                ctx.getSource().getServer().execute(() -> load(ctx, session, finalUrl, query));
            } catch (Exception e) {
                ctx.getSource().sendFailure(Component.literal("解析异常：" + e.getMessage()));
            }
        }, "svcm-resolve");
        worker.setDaemon(true);
        worker.start();

        return 1;
    }

    private static void load(CommandContext<CommandSourceStack> ctx, MusicManager.Session session,
                             String url, String query) {
        MusicManager.get().playerManager().loadItemOrdered(session, url, new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                session.enqueue(track);
                ctx.getSource().sendSuccess(() -> Component.literal("已加入队列：" + title(track)), false);
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                var tracks = playlist.getTracks();

                if (tracks.isEmpty()) {
                    ctx.getSource().sendFailure(Component.literal("没有找到结果"));
                    return;
                }

                session.enqueue(tracks.get(0));
                ctx.getSource().sendSuccess(() -> Component.literal("已加入队列：" + title(tracks.get(0))), false);
            }

            @Override
            public void noMatches() {
                ctx.getSource().sendFailure(Component.literal("播放失败：" + query));
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                ctx.getSource().sendFailure(Component.literal("播放失败：" + exception.getMessage()));
            }
        });
    }

    private static int search(CommandContext<CommandSourceStack> ctx) {
        String query = StringArgumentType.getString(ctx, "query");
        ctx.getSource().sendSuccess(() -> Component.literal("搜索中：" + query), false);

        Thread worker = new Thread(() -> {
            StringBuilder out = new StringBuilder();

            try {
                out.append("B站：\n");
                for (var video : BilibiliApi.search(query, 5)) {
                    out.append("  ").append(video.title()).append(" / ").append(video.author())
                            .append("  → /music play https://www.bilibili.com/video/")
                            .append(video.bvid()).append("\n");
                }
            } catch (Exception e) {
                out.append("B站搜索失败：").append(e.getMessage()).append("\n");
            }

            try {
                out.append("酷狗：\n");
                for (var song : KugouApi.search(query, 5, 1)) {
                    out.append("  ").append(song.displayName())
                            .append(song.vip() ? " [VIP]" : "").append("\n");
                }
            } catch (Exception e) {
                out.append("酷狗搜索失败：").append(e.getMessage()).append("\n");
            }

            try {
                out.append("网易云：\n");
                for (var song : NetEaseApi.search(query, 5)) {
                    out.append("  ").append(song.artist()).append(" - ").append(song.title())
                            .append("  → /music play netease://").append(song.id()).append("\n");
                }
            } catch (Exception e) {
                out.append("网易云搜索失败：").append(e.getMessage()).append("\n");
            }

            String text = out.toString();
            ctx.getSource().getServer().execute(() -> ctx.getSource().sendSuccess(
                    () -> Component.literal(text), false));
        }, "svcm-search");
        worker.setDaemon(true);
        worker.start();

        return 1;
    }

    private static int queue(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        AudioTrack current = session.player().getPlayingTrack();

        ctx.getSource().sendSuccess(() -> Component.literal(
                "当前：" + (current == null ? "无" : title(current))
                        + " | 队列：" + session.queue().size() + " 首"), false);
        return 1;
    }

    private static int now(CommandContext<CommandSourceStack> ctx) {
        return queue(ctx);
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

        ctx.getSource().sendSuccess(() -> Component.literal("已切歌"), false);
        return 1;
    }

    private static int pause(CommandContext<CommandSourceStack> ctx, boolean paused) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.get().session(player).player().setPaused(paused);
        ctx.getSource().sendSuccess(() -> Component.literal(paused ? "已暂停" : "已继续"), false);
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
        ctx.getSource().sendSuccess(() -> Component.literal("已停止并清空队列"), false);
        return 1;
    }

    private static int volume(CommandContext<CommandSourceStack> ctx) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        int value = IntegerArgumentType.getInteger(ctx, "value");
        MusicManager.get().session(player).volume(value);
        ctx.getSource().sendSuccess(() -> Component.literal("音量：" + value), false);
        return 1;
    }

    private static int loop(CommandContext<CommandSourceStack> ctx, MusicManager.LoopMode mode) {
        ServerPlayer player = ctx.getSource().getPlayer();

        if (player == null) {
            return 0;
        }

        MusicManager.get().session(player).loop(mode);
        ctx.getSource().sendSuccess(() -> Component.literal("循环模式：" + mode.name().toLowerCase()), false);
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
