package dev.klash.svcm.fabric.ui;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.klash.svcm.fabric.audio.CatalogueStore;
import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.config.Lang;
import dev.klash.svcm.fabric.config.PlayerPreferences;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.Input;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.Action;
import net.minecraft.server.dialog.action.CommandTemplate;
import net.minecraft.server.dialog.action.ParsedTemplate;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.dialog.input.TextInput;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * /music menu 的服务端 Dialog 菜单（无客户端模组时使用）。
 *
 * <p>结构对齐插件版：主界面（正在播放 / 搜索框 / 传输控制）、队列、音量、
 * 我的音乐（目录）、设置、高级。</p>
 */
public final class MusicMenu {

    private static final int BUTTON_WIDTH = 140;
    private static final int BODY_WIDTH = 300;

    private MusicMenu() {
    }

    public static void open(ServerPlayer player) {
        openMain(player);
    }

    public static void openMain(ServerPlayer player) {
        player.openDialog(Holder.direct(buildMain(player)));
    }

    public static void openQueue(ServerPlayer player) {
        player.openDialog(Holder.direct(buildQueue(player)));
    }

    public static void openVolume(ServerPlayer player) {
        player.openDialog(Holder.direct(buildVolume(player)));
    }

    public static void openLibrary(ServerPlayer player) {
        player.openDialog(Holder.direct(buildLibrary(player)));
    }

    public static void openSettings(ServerPlayer player) {
        player.openDialog(Holder.direct(buildSettings(player)));
    }

    public static void openAdvanced(ServerPlayer player) {
        player.openDialog(Holder.direct(buildAdvanced(player)));
    }

    public static void openCatalogue(ServerPlayer player, String name) {
        player.openDialog(Holder.direct(buildCatalogue(player, name)));
    }

    // ------------------------------------------------------------------ main

    private static Dialog buildMain(ServerPlayer player) {
        MusicManager.Session session = MusicManager.get().session(player);
        String title = session.currentTitle();
        String artist = session.currentArtist();
        String now = title.isBlank()
                ? Lang.tr(player, "menu.nothing")
                : Lang.tr(player, "menu.now", "track",
                        artist.isBlank() ? title : artist + " - " + title);
        String status = Lang.tr(player, "menu.status",
                "queue", String.valueOf(session.queue().size()),
                "volume", String.valueOf(session.volumePercent()),
                "bass", formatBass(session.bassboost()),
                "loop", session.loop().name().toLowerCase(Locale.ROOT),
                "source", PlayerPreferences.sourceFor(player.getUUID()).label());

        List<DialogBody> body = new ArrayList<>();
        body.add(new PlainMessage(Component.literal(now), BODY_WIDTH));
        body.add(new PlainMessage(Component.literal(status), BODY_WIDTH));

        List<String> upcoming = session.upcoming(3);

        if (!upcoming.isEmpty()) {
            StringBuilder preview = new StringBuilder();

            for (int i = 0; i < upcoming.size(); i++) {
                if (i > 0) {
                    preview.append('\n');
                }
                preview.append(i + 1).append(". ").append(upcoming.get(i));
            }

            body.add(new PlainMessage(Component.literal(preview.toString()), BODY_WIDTH));
        }

        body.add(new PlainMessage(Component.literal(Lang.tr(player, "menu.hint")), BODY_WIDTH));

        List<Input> inputs = List.of(new Input("query", new TextInput(
                BODY_WIDTH, Component.literal(Lang.tr(player, "menu.query-label")),
                true, "", 512, Optional.empty())));

        List<ActionButton> actions = List.of(
                command(player, "menu.play", template("/music play ${query}")),
                command(player, "menu.search", template("/music menu-search ${query}")),
                session.paused()
                        ? command(player, "menu.resume", staticAction("/music resume"))
                        : command(player, "menu.pause", staticAction("/music pause")),
                command(player, "menu.skip", staticAction("/music skip")),
                command(player, "menu.stop", staticAction("/music stop")),
                nav(player, "menu.queue", "/music menu queue"),
                nav(player, "menu.volume", "/music menu volume"),
                nav(player, "menu.library", "/music menu library"),
                nav(player, "menu.settings", "/music menu settings"),
                nav(player, "menu.advanced", "/music menu advanced"));

        return dialog(player, "menu.title", body, inputs, actions, 3, closeButton(player));
    }

    // ----------------------------------------------------------------- queue

    private static Dialog buildQueue(ServerPlayer player) {
        MusicManager.Session session = MusicManager.get().session(player);
        List<String> upcoming = session.upcoming(12);
        String text = upcoming.isEmpty()
                ? Lang.tr(player, "queue.empty")
                : String.join("\n", upcoming);

        List<ActionButton> actions = List.of(
                command(player, "menu.clear-queue", staticAction("/music stop")),
                back(player, "/music menu main"));

        return dialog(player, "menu.queue", List.of(new PlainMessage(Component.literal(text), BODY_WIDTH)),
                List.of(), actions, 1, back(player, "/music menu main"));
    }

    // ---------------------------------------------------------------- volume

    private static Dialog buildVolume(ServerPlayer player) {
        MusicManager.Session session = MusicManager.get().session(player);
        String text = Lang.tr(player, "menu.volume-body",
                "volume", String.valueOf(session.volumePercent()));

        List<ActionButton> actions = List.of(
                command(player, "menu.volume-down", staticAction("/music volume down")),
                command(player, "menu.volume-up", staticAction("/music volume up")),
                nav(player, "menu.refresh", "/music menu volume"),
                back(player, "/music menu main"));

        return dialog(player, "menu.volume", List.of(new PlainMessage(Component.literal(text), BODY_WIDTH)),
                List.of(), actions, 2, back(player, "/music menu main"));
    }

    // --------------------------------------------------------------- library

    private static Dialog buildLibrary(ServerPlayer player) {
        List<String> lists = CatalogueStore.lists(player.getUUID());
        List<ActionButton> actions = new ArrayList<>();
        StringBuilder bodyText = new StringBuilder();

        for (String name : lists) {
            int size = CatalogueStore.list(player.getUUID(), name).size();
            bodyText.append(name).append(" (").append(size).append(")\n");
            actions.add(nav(player, "menu.library-open", "/music menu catalogue " + name,
                    name + " (" + size + ")"));
        }

        actions.add(back(player, "/music menu main"));

        return dialog(player, "menu.library",
                List.of(new PlainMessage(Component.literal(bodyText.toString().trim()), BODY_WIDTH)),
                List.of(), actions, 1, back(player, "/music menu main"));
    }

    private static Dialog buildCatalogue(ServerPlayer player, String name) {
        List<CatalogueStore.Entry> entries = CatalogueStore.list(player.getUUID(), name);
        StringBuilder text = new StringBuilder();

        for (int i = 0; i < Math.min(10, entries.size()); i++) {
            CatalogueStore.Entry entry = entries.get(i);
            String label = entry.title() == null || entry.title().isBlank()
                    ? entry.url() : entry.title();
            text.append(i + 1).append(". ").append(label).append('\n');
        }

        List<ActionButton> actions = new ArrayList<>();
        actions.add(command(player, "menu.catalogue-play", staticAction("/music catalogue play " + name)));
        actions.add(command(player, "menu.catalogue-delete",
                staticAction("/music catalogue delete " + name)));
        actions.add(back(player, "/music menu library"));

        return dialog(player, "menu.library", List.of(new PlainMessage(
                        Component.literal(text.toString().trim()), BODY_WIDTH)),
                List.of(), actions, 1, back(player, "/music menu library"));
    }

    // -------------------------------------------------------------- settings

    private static Dialog buildSettings(ServerPlayer player) {
        MusicManager.Session session = MusicManager.get().session(player);
        String loop = session.loop().name().toLowerCase(Locale.ROOT);
        String source = PlayerPreferences.sourceFor(player.getUUID()).id();
        String text = Lang.tr(player, "menu.status",
                "queue", String.valueOf(session.queue().size()),
                "volume", String.valueOf(session.volumePercent()),
                "bass", formatBass(session.bassboost()),
                "loop", loop,
                "source", PlayerPreferences.sourceFor(player.getUUID()).label());

        List<ActionButton> actions = List.of(
                command(player, "menu.bass-up", staticAction("/music bassboost "
                        + Math.min(200, Math.round(session.bassboost()) + 25))),
                command(player, "menu.bass-down", staticAction("/music bassboost "
                        + Math.max(0, Math.round(session.bassboost()) - 25))),
                command(player, "menu.loop", staticAction("/music loop " + nextLoop(loop))),
                command(player, "menu.source", staticAction("/music source " + nextSource(source))),
                back(player, "/music menu main"));

        return dialog(player, "menu.settings", List.of(new PlainMessage(Component.literal(text), BODY_WIDTH)),
                List.of(), actions, 2, back(player, "/music menu main"));
    }

    // -------------------------------------------------------------- advanced

    private static Dialog buildAdvanced(ServerPlayer player) {
        String text = Lang.tr(player, "menu.advanced-body");

        List<ActionButton> actions = List.of(
                command(player, "menu.now-playing", staticAction("/music now-playing")),
                command(player, "menu.reset", staticAction("/music kill")),
                command(player, "menu.login-netease", staticAction("/music login netease")),
                command(player, "menu.login-bilibili", staticAction("/music login bilibili")),
                command(player, "menu.logout", staticAction("/music login logout")),
                command(player, "menu.register", staticAction("/music register")),
                back(player, "/music menu main"));

        return dialog(player, "menu.advanced", List.of(new PlainMessage(Component.literal(text), BODY_WIDTH)),
                List.of(), actions, 2, back(player, "/music menu main"));
    }

    // ---------------------------------------------------------------- helpers

    private static Dialog dialog(ServerPlayer player, String titleKey, List<DialogBody> body,
                                 List<Input> inputs, List<ActionButton> actions, int columns,
                                 ActionButton exit) {
        CommonDialogData common = new CommonDialogData(
                Component.literal(Lang.tr(player, titleKey)),
                Optional.of(Component.literal("SimpleVoiceChatMusic")),
                true,
                false,
                DialogAction.CLOSE,
                body,
                inputs);

        return new MultiActionDialog(common, actions, Optional.of(exit), columns);
    }

    private static ActionButton closeButton(ServerPlayer player) {
        return new ActionButton(
                new CommonButtonData(Component.literal(Lang.tr(player, "menu.close")),
                        Optional.empty(), BUTTON_WIDTH),
                Optional.empty());
    }

    private static ActionButton back(ServerPlayer player, String command) {
        return new ActionButton(
                new CommonButtonData(Component.literal(Lang.tr(player, "menu.back")),
                        Optional.empty(), BUTTON_WIDTH),
                Optional.of(staticAction(command)));
    }

    private static ActionButton nav(ServerPlayer player, String labelKey, String command) {
        return nav(player, labelKey, command, Lang.tr(player, labelKey));
    }

    private static ActionButton nav(ServerPlayer player, String labelKey, String command, String label) {
        return new ActionButton(
                new CommonButtonData(Component.literal(label), Optional.empty(), BUTTON_WIDTH),
                Optional.of(staticAction(command)));
    }

    private static ActionButton command(ServerPlayer player, String labelKey, Action action) {
        return new ActionButton(
                new CommonButtonData(Component.literal(Lang.tr(player, labelKey)),
                        Optional.empty(), BUTTON_WIDTH),
                Optional.of(action));
    }

    private static Action staticAction(String command) {
        return new StaticAction(new ClickEvent.RunCommand(command));
    }

    private static Action template(String command) {
        ParsedTemplate parsed = ParsedTemplate.CODEC
                .parse(JsonOps.INSTANCE, new JsonPrimitive(command))
                .result()
                .orElseThrow();
        return new CommandTemplate(parsed);
    }

    private static String nextLoop(String loop) {
        return switch (loop) {
            case "off" -> "one";
            case "one" -> "all";
            default -> "off";
        };
    }

    private static String nextSource(String source) {
        List<String> sources = List.of(
                "all", "bilibili", "netease", "kugou", "kugouconcept", "youtube", "soundcloud");
        int index = sources.indexOf(source);
        return sources.get((index + 1) % sources.size());
    }

    private static String formatBass(float value) {
        return Math.abs(value - Math.round(value)) < 0.001f
                ? Integer.toString(Math.round(value)) : String.format(Locale.ROOT, "%.1f", value);
    }
}
