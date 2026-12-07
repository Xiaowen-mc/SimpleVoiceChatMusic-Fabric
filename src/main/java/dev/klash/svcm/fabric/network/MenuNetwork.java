package dev.klash.svcm.fabric.network;

import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.config.PlayerPreferences;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

/**
 * 客户端 GUI 的网络协议。
 *
 * <p>服务端下发状态 / 打开菜单，客户端回传按钮操作。操作最终转成
 * {@code /music ...} 命令执行，保证和手打命令行为一致。</p>
 */
public final class MenuNetwork {

    private static final String NAMESPACE = "simplevoicechatmusic";

    private MenuNetwork() {
    }

    public static void init() {
        PayloadTypeRegistry.clientboundPlay().register(MenuStatePayload.TYPE, MenuStatePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OpenMenuPayload.TYPE, OpenMenuPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MenuActionPayload.TYPE, MenuActionPayload.CODEC);
        PayloadTypeRegistry.serverboundPlay().register(MenuRequestPayload.TYPE, MenuRequestPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(MenuRequestPayload.TYPE, (payload, context) ->
                context.server().execute(() -> sendState(context.player())));

        ServerPlayNetworking.registerGlobalReceiver(MenuActionPayload.TYPE, (payload, context) ->
                context.server().execute(() -> handleAction(context.player(), payload)));
    }

    public static void sendState(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, MenuStatePayload.TYPE)) {
            return;
        }

        MusicManager.Session session = MusicManager.get().session(player);
        AudioTrack track = session.player().getPlayingTrack();
        String queue = String.join("\n", session.upcoming(20));
        ServerPlayNetworking.send(player, new MenuStatePayload(
                track == null ? "" : session.currentTitle(),
                track == null ? "" : session.currentArtist(),
                (int) Math.min(Integer.MAX_VALUE, session.positionMs()),
                (int) Math.min(Integer.MAX_VALUE, session.durationMs()),
                (int) session.volumePercent(),
                (int) Math.round(session.bassboost()),
                session.loop().name().toLowerCase(java.util.Locale.ROOT),
                session.paused(),
                session.queue().size(),
                queue,
                PlayerPreferences.sourceFor(player.getUUID()).id()));
    }

    public static boolean openMenu(ServerPlayer player) {
        if (!ServerPlayNetworking.canSend(player, OpenMenuPayload.TYPE)) {
            return false;
        }

        ServerPlayNetworking.send(player, OpenMenuPayload.INSTANCE);
        sendState(player);
        return true;
    }

    private static void handleAction(ServerPlayer player, MenuActionPayload payload) {
        String command = switch (payload.action()) {
            case "pause" -> "/music pause";
            case "resume" -> "/music resume";
            case "skip" -> "/music skip";
            case "stop" -> "/music stop";
            case "volume" -> "/music volume " + sanitizeInt(payload.value(), 0, 100, 100);
            case "bass" -> "/music bassboost " + sanitizeInt(payload.value(), 0, 200, 0);
            case "loop" -> "/music loop " + sanitizeLoop(payload.value());
            case "source" -> "/music source " + sanitizeSource(payload.value());
            case "play" -> "/music play " + sanitizeQuery(payload.value());
            default -> null;
        };

        if (command != null && !command.endsWith(" ")) {
            var server = player.level().getServer();

            if (server != null) {
                server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), command);
            }
        }

        sendState(player);
    }

    private static int sanitizeInt(String raw, int min, int max, int fallback) {
        try {
            return Math.max(min, Math.min(max, Integer.parseInt(raw.trim())));
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String sanitizeLoop(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        return value.equals("one") || value.equals("all") ? value : "off";
    }

    private static String sanitizeSource(String raw) {
        var source = PlayerPreferences.Source.fromInput(raw);
        return source == null ? "all" : source.id();
    }

    private static String sanitizeQuery(String raw) {
        String value = raw == null ? "" : raw.trim();
        // 去掉可能破坏命令的换行
        return value.replace('\n', ' ').replace('\r', ' ');
    }

    // ------------------------------------------------------------------ payloads

    public record OpenMenuPayload() implements CustomPacketPayload {
        public static final OpenMenuPayload INSTANCE = new OpenMenuPayload();
        public static final Type<OpenMenuPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(NAMESPACE, "open_menu"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenMenuPayload> CODEC =
                StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MenuRequestPayload() implements CustomPacketPayload {
        public static final MenuRequestPayload INSTANCE = new MenuRequestPayload();
        public static final Type<MenuRequestPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(NAMESPACE, "menu_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MenuRequestPayload> CODEC =
                StreamCodec.unit(INSTANCE);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MenuActionPayload(String action, String value) implements CustomPacketPayload {
        public static final Type<MenuActionPayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(NAMESPACE, "menu_action"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MenuActionPayload> CODEC =
                StreamCodec.of((buffer, payload) -> {
                    buffer.writeUtf(payload.action() == null ? "" : payload.action(), 32);
                    buffer.writeUtf(payload.value() == null ? "" : payload.value(), 1024);
                }, buffer -> new MenuActionPayload(buffer.readUtf(32), buffer.readUtf(1024)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record MenuStatePayload(String title, String artist, int position, int duration,
                                   int volume, int bass, String loop, boolean paused,
                                   int queueCount, String queue, String source)
            implements CustomPacketPayload {
        public static final Type<MenuStatePayload> TYPE =
                new Type<>(Identifier.fromNamespaceAndPath(NAMESPACE, "menu_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, MenuStatePayload> CODEC =
                StreamCodec.of((buffer, payload) -> {
                    buffer.writeUtf(payload.title(), 512);
                    buffer.writeUtf(payload.artist(), 256);
                    buffer.writeVarInt(payload.position());
                    buffer.writeVarInt(payload.duration());
                    buffer.writeVarInt(payload.volume());
                    buffer.writeVarInt(payload.bass());
                    buffer.writeUtf(payload.loop(), 16);
                    buffer.writeBoolean(payload.paused());
                    buffer.writeVarInt(payload.queueCount());
                    buffer.writeUtf(payload.queue(), 8192);
                    buffer.writeUtf(payload.source(), 32);
                }, buffer -> new MenuStatePayload(
                        buffer.readUtf(512), buffer.readUtf(256),
                        buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readVarInt(), buffer.readVarInt(),
                        buffer.readUtf(16), buffer.readBoolean(),
                        buffer.readVarInt(), buffer.readUtf(8192), buffer.readUtf(32)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
