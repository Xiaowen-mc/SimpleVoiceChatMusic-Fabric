package dev.klash.svcm.fabric.login;

import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.config.ModConfig;
import dev.klash.svcm.fabric.source.BilibiliApi;
import dev.klash.svcm.fabric.source.KugouApi;
import dev.klash.svcm.fabric.source.NetEaseApi;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerPlayer;

import java.io.File;
import java.nio.file.Files;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 扫码登录流程：申请二维码 → 网页展示 PNG → 轮询状态 → 保存凭证。
 */
public final class LoginManager {

    private static final int POLL_INTERVAL_MS = 2000;
    private static final int POLL_ATTEMPTS = 90;
    private static final int QR_SIZE = 512;
    private static final long SESSION_TTL_MS = 5 * 60 * 1000L;

    private record Session(String id, LoginPlatform platform, String content, long createdAt, byte[] png) {
    }

    private record State(int code, boolean waiting, boolean scanned, boolean success, boolean expired,
                         String cookie, String nickname, String detail) {
        boolean failed() {
            return !waiting && !scanned && !success && !expired;
        }
    }

    private static final Map<String, Session> SESSIONS = new ConcurrentHashMap<>();
    private static final AtomicBoolean IN_PROGRESS = new AtomicBoolean(false);

    private LoginManager() {
    }

    public static boolean busy() {
        return IN_PROGRESS.get();
    }

    /**
     * 供网页 {@code /qr/<id>.png} 读取；过期或不存在时返回 null。
     */
    public static byte[] qrPng(String id) {
        Session session = SESSIONS.get(id);

        if (session == null) {
            return null;
        }

        if (System.currentTimeMillis() - session.createdAt() > SESSION_TTL_MS) {
            SESSIONS.remove(id);
            return null;
        }

        return session.png();
    }

    public static void start(ServerPlayer player, LoginPlatform platform) {
        if (!IN_PROGRESS.compareAndSet(false, true)) {
            player.sendSystemMessage(colored("已有登录流程在进行中，请稍后再试", ChatFormatting.RED));
            return;
        }

        if (platform == LoginPlatform.NETEASE) {
            NetEaseApi.resetQrSession();
        }

        player.sendSystemMessage(colored("正在申请 " + platform.label() + " 二维码…", ChatFormatting.GRAY));

        Thread worker = new Thread(() -> {
            String key;
            String content;

            try {
                switch (platform) {
                    case NETEASE -> {
                        key = NetEaseApi.qrKey();
                        content = NetEaseApi.qrContent(key);
                    }
                    case BILIBILI -> {
                        BilibiliApi.Qr qr = BilibiliApi.qrGenerate();
                        key = qr.key();
                        content = qr.url();
                    }
                    default -> {
                        KugouApi.Qr qr = KugouApi.qrKey(kugouPlatform(platform));
                        key = qr.key();
                        content = qr.url();
                    }
                }
            } catch (Exception e) {
                SimpleVoiceChatMusicFabric.LOGGER.warn(platform.id() + " qr key failed: " + e.getMessage());
                IN_PROGRESS.set(false);
                send(player, colored("申请二维码失败：" + e.getMessage(), ChatFormatting.RED));
                return;
            }

            String id = UUID.randomUUID().toString().replace("-", "");

            try {
                byte[] png = QrRenderer.png(content, QR_SIZE);
                SESSIONS.put(id, new Session(id, platform, content, System.currentTimeMillis(), png));
                deliver(player, platform, id, png);
                poll(player, platform, key, id);
            } catch (Exception e) {
                SimpleVoiceChatMusicFabric.LOGGER.warn(platform.id() + " login failed: " + e.getMessage());
                SESSIONS.remove(id);
                IN_PROGRESS.set(false);
                send(player, colored("登录流程失败：" + e.getMessage(), ChatFormatting.RED));
            }
        }, "svcm-login");
        worker.setDaemon(true);
        worker.start();
    }

    private static void deliver(ServerPlayer player, LoginPlatform platform, String id, byte[] png) {
        String base = ModConfig.webPublicUrl();

        if (!ModConfig.webEnabled()) {
            // 没有网页服务时落盘，方便服主自己打开
            try {
                File dir = new File("config/simplevoicechatmusic/qr");
                dir.mkdirs();
                File file = new File(dir, platform.id() + "-" + id + ".png");
                Files.write(file.toPath(), png);
                send(player, colored("网页服务未开启，二维码已保存到：" + file.getPath(), ChatFormatting.YELLOW));
                send(player, colored("开启 web.enabled 后可以用 /music login " + platform.id() + " 重新生成",
                        ChatFormatting.GRAY));
            } catch (Exception e) {
                send(player, colored("二维码保存失败：" + e.getMessage(), ChatFormatting.RED));
            }
            return;
        }

        if (base.isBlank()) {
            base = "http://localhost:" + ModConfig.webPort() + "/";
        } else if (!base.endsWith("/")) {
            base = base + "/";
        }

        String token = ModConfig.webToken();
        String url = base + "qr/" + id + ".png" + (token.isEmpty() ? "" : "?token=" + token);
        Component link = Component.literal(url).withStyle(style -> style
                .withColor(ChatFormatting.AQUA)
                .withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(url)))
                .withHoverEvent(new HoverEvent.ShowText(Component.literal("点击打开二维码"))));

        send(player, colored("请用 " + platform.label() + " App 扫描二维码：", ChatFormatting.AQUA)
                .append(Component.literal(" ")).append(link));
        send(player, colored("二维码 5 分钟内有效；扫完后在手机上确认登录", ChatFormatting.GRAY));
    }

    private static void poll(ServerPlayer player, LoginPlatform platform, String key, String sessionId) {
        boolean scannedNotified = false;
        int lastCode = Integer.MIN_VALUE;

        try {
            for (int attempt = 0; attempt < POLL_ATTEMPTS; attempt++) {
                Thread.sleep(POLL_INTERVAL_MS);

                State state;

                try {
                    state = stateOf(platform, key);
                } catch (Exception e) {
                    continue;
                }

                if (state.code() != lastCode) {
                    lastCode = state.code();
                    SimpleVoiceChatMusicFabric.LOGGER.info(platform.id() + " login poll: code="
                            + state.code() + (state.detail() == null ? "" : " " + state.detail()));
                }

                if (state.scanned() && !scannedNotified) {
                    scannedNotified = true;
                    send(player, colored("已扫码，请在手机上确认登录", ChatFormatting.YELLOW));
                }

                if (state.success()) {
                    handleSuccess(player, platform, state);
                    return;
                }

                if (state.expired()) {
                    send(player, colored("二维码已过期，请重新执行 /music login " + platform.id(), ChatFormatting.RED));
                    return;
                }

                if (state.failed()) {
                    String detail = state.detail() == null ? String.valueOf(state.code()) : state.detail();
                    send(player, colored("登录被拒绝或触发风控：" + detail, ChatFormatting.RED));
                    return;
                }
            }

            send(player, colored("登录超时，请重新执行 /music login " + platform.id(), ChatFormatting.RED));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            SESSIONS.remove(sessionId);
            IN_PROGRESS.set(false);
        }
    }

    private static State stateOf(LoginPlatform platform, String key) throws Exception {
        return switch (platform) {
            case NETEASE -> {
                NetEaseApi.QrPoll poll = NetEaseApi.qrPoll(key);
                yield new State(poll.code(), poll.code() == 801, poll.code() == 802,
                        poll.code() == 803, poll.code() == 800,
                        poll.cookie(), poll.nickname(), poll.detail());
            }
            case BILIBILI -> {
                BilibiliApi.QrPoll poll = BilibiliApi.qrPoll(key);
                yield new State(poll.code(), poll.waiting(), poll.scanned(), poll.success(), poll.expired(),
                        poll.cookie(), poll.nickname(), poll.detail());
            }
            default -> {
                KugouApi.QrPoll poll = KugouApi.qrPoll(kugouPlatform(platform), key);
                String cookie = poll.success()
                        ? "token=" + poll.token() + "; userid=" + poll.userid() : null;
                yield new State(poll.status(), poll.waiting(), poll.scanned(), poll.success(), poll.expired(),
                        cookie, poll.userid(), poll.detail());
            }
        };
    }

    private static void handleSuccess(ServerPlayer player, LoginPlatform platform, State state) {
        String cookie = state.cookie();

        if (cookie == null || !cookie.contains(platform.requiredCookie())) {
            SimpleVoiceChatMusicFabric.LOGGER.warn(platform.id()
                    + " login succeeded without required cookie: " + platform.requiredCookie());
            send(player, colored("登录成功但没有拿到 " + platform.requiredCookie() + "，请改用 cookie 登录",
                    ChatFormatting.RED));
            return;
        }

        String nickname = state.nickname() == null ? "" : state.nickname();

        try {
            switch (platform) {
                case NETEASE -> {
                    NetEaseApi.setCookie(cookie);

                    if (nickname.isBlank()) {
                        String fetched = NetEaseApi.nickname();
                        nickname = fetched == null ? "" : fetched;
                    }
                }
                case BILIBILI -> {
                    BilibiliApi.setCookie(cookie);

                    if (nickname.isBlank()) {
                        String fetched = BilibiliApi.nickname(cookie);
                        nickname = fetched == null ? "" : fetched;
                    }
                }
                default -> KugouApi.setCookie(kugouPlatform(platform), cookie);
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn(platform.id() + " apply login failed: " + e.getMessage());
        }

        LoginStore.save(platform, cookie, nickname);
        String display = nickname.isBlank() ? platform.label() : nickname;
        SimpleVoiceChatMusicFabric.LOGGER.info(platform.id() + " login succeeded: " + display);
        send(player, colored(platform.label() + " 登录成功：" + display, ChatFormatting.GREEN));
    }

    private static KugouApi.Platform kugouPlatform(LoginPlatform platform) {
        return platform == LoginPlatform.KUGOU_CONCEPT
                ? KugouApi.Platform.CONCEPT : KugouApi.Platform.STANDARD;
    }

    private static void send(ServerPlayer player, Component message) {
        var server = player.level().getServer();

        if (server == null) {
            return;
        }

        server.execute(() -> player.sendSystemMessage(message));
    }

    private static net.minecraft.network.chat.MutableComponent colored(String text, ChatFormatting color) {
        return Component.literal(text).withStyle(color);
    }
}
