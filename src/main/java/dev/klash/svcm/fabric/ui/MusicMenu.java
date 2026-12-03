package dev.klash.svcm.fabric.ui;

import dev.klash.svcm.fabric.audio.MusicManager;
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
import java.util.Optional;

/**
 * /music menu 的服务端 Dialog 菜单。
 *
 * <p>按钮本身只是 {@link ClickEvent.RunCommand}，点击后由客户端执行对应命令，
 * 所以菜单不需要额外的网络通道，也不需要客户端模组。</p>
 */
public final class MusicMenu {

    private MusicMenu() {
    }

    public static void open(ServerPlayer player) {
        MusicManager.Session session = MusicManager.get().session(player);
        String title = session.currentTitle();
        String artist = session.currentArtist();
        String now = title.isBlank() ? "当前没有播放"
                : "当前：" + (artist.isBlank() ? title : artist + " - " + title);
        String status = "队列 " + session.queue().size() + " 首 · 音量 " + session.volumePercent() + "%"
                + (session.paused() ? " · 已暂停" : "");

        CommonDialogData common = new CommonDialogData(
                Component.literal("音乐播放器"),
                Optional.of(Component.literal("SimpleVoiceChatMusic")),
                true,
                false,
                DialogAction.CLOSE,
                List.of(new PlainMessage(Component.literal(now), 300),
                        new PlainMessage(Component.literal(status), 300)),
                List.of());

        List<ActionButton> actions = List.of(
                button("暂停", "/music pause"),
                button("继续", "/music resume"),
                button("跳过", "/music skip"),
                button("停止", "/music stop"),
                button("音量 +10", "/music volume up"),
                button("音量 -10", "/music volume down"),
                button("收藏", "/music collect"),
                button("队列", "/music queue"),
                button("网页收听", "/music listen"),
                button("刷新", "/music menu"));

        ActionButton exit = new ActionButton(
                new CommonButtonData(Component.literal("关闭"), Optional.empty(), 150),
                Optional.empty());

        player.openDialog(Holder.direct(new MultiActionDialog(common, actions, Optional.of(exit), 2)));
    }

    private static ActionButton button(String label, String command) {
        return new ActionButton(
                new CommonButtonData(Component.literal(label), Optional.empty(), 150),
                Optional.of(new StaticAction(new ClickEvent.RunCommand(command))));
    }
}
