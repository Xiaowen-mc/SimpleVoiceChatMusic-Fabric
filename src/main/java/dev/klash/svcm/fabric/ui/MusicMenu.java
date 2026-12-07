package dev.klash.svcm.fabric.ui;

import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.config.Lang;
import dev.klash.svcm.fabric.config.PlayerPreferences;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * /music menu 的服务端 Dialog 菜单（没装客户端模组时使用）。
 *
 * <p>按钮只是 {@link ClickEvent.RunCommand}，点击后由客户端执行对应命令。</p>
 */
public final class MusicMenu {

    private static final List<String> SOURCES = List.of(
            "all", "bilibili", "netease", "kugou", "kugouconcept", "youtube", "soundcloud");

    private MusicMenu() {
    }

    public static void open(ServerPlayer player) {
        MusicManager.Session session = MusicManager.get().session(player);
        String title = session.currentTitle();
        String artist = session.currentArtist();
        String now = title.isBlank()
                ? Lang.tr(player, "menu.nothing")
                : Lang.tr(player, "menu.now", "track",
                        artist.isBlank() ? title : artist + " - " + title);
        String loop = session.loop().name().toLowerCase(Locale.ROOT);
        String sourceId = PlayerPreferences.sourceFor(player.getUUID()).id();
        String source = PlayerPreferences.sourceFor(player.getUUID()).label();
        String status = Lang.tr(player, "menu.status",
                "queue", String.valueOf(session.queue().size()),
                "volume", String.valueOf(session.volumePercent()),
                "bass", formatBass(session.bassboost()),
                "loop", loop,
                "source", source)
                + (session.paused() ? " · " + Lang.tr(player, "control.paused") : "");

        CommonDialogData common = new CommonDialogData(
                Component.literal(Lang.tr(player, "menu.title")),
                Optional.of(Component.literal("SimpleVoiceChatMusic")),
                true,
                false,
                DialogAction.CLOSE,
                List.of(new PlainMessage(Component.literal(now), 300),
                        new PlainMessage(Component.literal(status), 300)),
                List.of());

        float bass = session.bassboost();
        int bassUp = Math.min(200, Math.round(bass) + 25);
        int bassDown = Math.max(0, Math.round(bass) - 25);

        List<ActionButton> actions = List.of(
                button(player, "menu.pause", "/music pause"),
                button(player, "menu.resume", "/music resume"),
                button(player, "menu.skip", "/music skip"),
                button(player, "menu.stop", "/music stop"),
                button(player, "menu.volume-up", "/music volume up"),
                button(player, "menu.volume-down", "/music volume down"),
                button(player, "menu.bass-up", "/music bassboost " + bassUp),
                button(player, "menu.bass-down", "/music bassboost " + bassDown),
                button(player, "menu.loop", "/music loop " + nextLoop(loop)),
                button(player, "menu.source", "/music source " + nextSource(sourceId)),
                button(player, "menu.collect", "/music collect"),
                button(player, "menu.queue", "/music queue"),
                button(player, "menu.web", "/music listen"),
                button(player, "menu.refresh", "/music menu"));

        ActionButton exit = new ActionButton(
                new CommonButtonData(Component.literal(Lang.tr(player, "menu.close")), Optional.empty(), 150),
                Optional.empty());

        player.openDialog(Holder.direct(new MultiActionDialog(common, actions, Optional.of(exit), 3)));
    }

    private static ActionButton button(ServerPlayer player, String labelKey, String command) {
        return new ActionButton(
                new CommonButtonData(Component.literal(Lang.tr(player, labelKey)), Optional.empty(), 150),
                Optional.of(new StaticAction(new ClickEvent.RunCommand(command))));
    }

    private static String nextLoop(String loop) {
        return switch (loop) {
            case "off" -> "one";
            case "one" -> "all";
            default -> "off";
        };
    }

    private static String nextSource(String source) {
        int index = SOURCES.indexOf(source);
        return SOURCES.get((index + 1) % SOURCES.size());
    }

    private static String formatBass(float value) {
        return Math.abs(value - Math.round(value)) < 0.001f
                ? Integer.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
    }
}
