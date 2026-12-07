package dev.klash.svcm.fabric.client;

import dev.klash.svcm.fabric.network.MenuNetwork.MenuActionPayload;
import dev.klash.svcm.fabric.network.MenuNetwork.MenuRequestPayload;
import dev.klash.svcm.fabric.network.MenuNetwork.MenuStatePayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * 客户端音乐播放器菜单：与服务端通过 {@link MenuActionPayload} 交互。
 */
public final class MusicScreen extends Screen {

    private static final int PANEL_WIDTH = 480;
    private static final int PANEL_HEIGHT = 400;
    private static final int BG = 0xD00B1018;
    private static final int PANEL = 0xFF121A24;
    private static final int ACCENT = 0xFF4FC3F7;
    private static final int TEXT = 0xFFE6F2FF;
    private static final int MUTED = 0xFF8AA2C2;
    private static final int BAR_BG = 0xFF1B2632;

    private static final List<String> SOURCES = List.of(
            "all", "bilibili", "netease", "kugou", "kugouconcept", "youtube", "soundcloud");

    private MenuStatePayload state;
    private long stateAt;
    private int ticks;
    private EditBox searchBox;

    public MusicScreen() {
        super(Component.literal("SimpleVoiceChatMusic"));
    }

    @Override
    protected void init() {
        int panelX = (width - panelWidth()) / 2;
        int panelY = panelY();
        int columns = 3;
        int gap = 8;
        int buttonWidth = (panelWidth() - 32 - gap * (columns - 1)) / columns;
        int buttonHeight = 20;
        int startY = panelY + 214;

        String[][] buttons = {
                {"gui.simplevoicechatmusic.pause_resume", "toggle"},
                {"gui.simplevoicechatmusic.skip", "skip"},
                {"gui.simplevoicechatmusic.stop", "stop"},
                {"gui.simplevoicechatmusic.volume_down", "vol-"},
                {"gui.simplevoicechatmusic.volume_up", "vol+"},
                {"gui.simplevoicechatmusic.bass_down", "bass-"},
                {"gui.simplevoicechatmusic.bass_up", "bass+"},
                {"gui.simplevoicechatmusic.loop", "loop"},
                {"gui.simplevoicechatmusic.source", "source"},
                {"gui.simplevoicechatmusic.refresh", "refresh"},
                {"gui.simplevoicechatmusic.play_input", "play-input"},
                {"gui.simplevoicechatmusic.close", "close"},
        };

        for (int i = 0; i < buttons.length; i++) {
            int row = i / columns;
            int column = i % columns;
            int x = panelX + 16 + column * (buttonWidth + gap);
            int y = startY + row * (buttonHeight + gap);
            String action = buttons[i][1];
            addRenderableWidget(Button.builder(Component.translatable(buttons[i][0]),
                            button -> doAction(action))
                    .bounds(x, y, buttonWidth, buttonHeight)
                    .build());
        }

        searchBox = new EditBox(font, panelX + 16, panelY + 326, panelWidth() - 32, 20,
                Component.translatable("gui.simplevoicechatmusic.search_hint"));
        searchBox.setMaxLength(512);
        searchBox.setHint(Component.translatable("gui.simplevoicechatmusic.search_hint"));
        addRenderableWidget(searchBox);

        ClientPlayNetworking.send(MenuRequestPayload.INSTANCE);
    }

    @Override
    public void tick() {
        if (++ticks % 20 == 0 && ClientPlayNetworking.canSend(MenuRequestPayload.TYPE)) {
            ClientPlayNetworking.send(MenuRequestPayload.INSTANCE);
        }
    }

    public void update(MenuStatePayload next) {
        this.state = next;
        this.stateAt = System.currentTimeMillis();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        graphics.fill(0, 0, width, height, BG);

        int panelX = (width - panelWidth()) / 2;
        int panelY = panelY();
        graphics.fill(panelX, panelY, panelX + panelWidth(), panelY + PANEL_HEIGHT, PANEL);
        graphics.fill(panelX, panelY, panelX + panelWidth(), panelY + 2, ACCENT);

        graphics.text(font, Component.translatable("gui.simplevoicechatmusic.title"),
                panelX + 16, panelY + 12, TEXT);
        graphics.text(font, Component.literal("SimpleVoiceChatMusic"), panelX + 16, panelY + 26, MUTED);

        if (state == null) {
            graphics.text(font, Component.translatable("gui.simplevoicechatmusic.loading"),
                    panelX + 16, panelY + 52, MUTED);
            super.extractRenderState(graphics, mouseX, mouseY, partialTick);
            return;
        }

        Component title = state.title().isBlank()
                ? Component.translatable("gui.simplevoicechatmusic.nothing")
                : Component.literal(state.title());
        String artist = state.artist().isBlank() ? "" : state.artist();
        graphics.text(font, title, panelX + 16, panelY + 52, TEXT);
        graphics.text(font, Component.literal(artist), panelX + 16, panelY + 66, MUTED);

        long position = positionNow();
        int barX = panelX + 16;
        int barY = panelY + 90;
        int barWidth = panelWidth() - 32;
        graphics.fill(barX, barY, barX + barWidth, barY + 4, BAR_BG);

        if (state.duration() > 0) {
            int filled = (int) Math.min(barWidth, position * barWidth / state.duration());
            graphics.fill(barX, barY, barX + filled, barY + 4, ACCENT);
        }

        graphics.text(font, Component.literal(fmt(position) + " / " + fmt(state.duration())),
                barX, barY + 8, MUTED);

        String mode = state.loop().isBlank() ? "off" : state.loop();
        Component status = Component.translatable("gui.simplevoicechatmusic.status",
                state.volume(), state.bass(), labelLoop(mode), labelSource(state.source()));

        if (state.paused()) {
            status = status.copy().append(Component.translatable("gui.simplevoicechatmusic.paused"));
        }

        graphics.text(font, status, barX, barY + 24, TEXT);

        graphics.text(font, Component.translatable("gui.simplevoicechatmusic.queue_header",
                        state.queueCount()),
                panelX + 16, panelY + 136, MUTED);

        String[] queue = state.queue().isBlank() ? new String[0] : state.queue().split("\n");
        int shown = Math.min(5, queue.length);

        for (int i = 0; i < shown; i++) {
            graphics.text(font, Component.literal("  " + (i + 1) + ". " + queue[i]),
                    panelX + 16, panelY + 150 + i * 12, TEXT);
        }

        if (state.queueCount() > shown) {
            graphics.text(font, Component.translatable("gui.simplevoicechatmusic.more",
                            state.queueCount() - shown),
                    panelX + 16, panelY + 150 + shown * 12, MUTED);
        }

        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.text(font, Component.translatable("gui.simplevoicechatmusic.hint"),
                panelX + 16, panelY + PANEL_HEIGHT - 16, MUTED);
    }

    private void doAction(String action) {
        if (state == null && !action.equals("refresh") && !action.equals("close")) {
            return;
        }

        String value = "";

        switch (action) {
            case "toggle" -> action = state.paused() ? "resume" : "pause";
            case "vol-" -> {
                action = "volume";
                value = Integer.toString(Math.max(0, state.volume() - 10));
            }
            case "vol+" -> {
                action = "volume";
                value = Integer.toString(Math.min(100, state.volume() + 10));
            }
            case "bass-" -> {
                action = "bass";
                value = Integer.toString(Math.max(0, state.bass() - 25));
            }
            case "bass+" -> {
                action = "bass";
                value = Integer.toString(Math.min(200, state.bass() + 25));
            }
            case "loop" -> {
                action = "loop";
                value = nextLoop(state.loop());
            }
            case "source" -> {
                action = "source";
                value = nextSource(state.source());
            }
            case "refresh" -> {
                ClientPlayNetworking.send(MenuRequestPayload.INSTANCE);
                return;
            }
            case "play-input" -> {
                String query = searchBox == null ? "" : searchBox.getValue().trim();

                if (query.isBlank()) {
                    return;
                }

                ClientPlayNetworking.send(new MenuActionPayload("play", query));
                searchBox.setValue("");
                return;
            }
            case "close" -> {
                onClose();
                return;
            }
            default -> {
            }
        }

        ClientPlayNetworking.send(new MenuActionPayload(action, value));
    }

    private long positionNow() {
        if (state == null) {
            return 0;
        }

        long position = state.position();

        if (!state.paused()) {
            position += System.currentTimeMillis() - stateAt;
        }

        return Math.max(0, Math.min(position, Math.max(0, state.duration())));
    }

    private int panelWidth() {
        return Math.min(width - 40, PANEL_WIDTH);
    }

    private int panelY() {
        return Math.max(16, (height - PANEL_HEIGHT) / 2);
    }

    private static String fmt(long ms) {
        long seconds = Math.max(0, ms / 1000);
        return (seconds / 60) + ":" + String.format("%02d", seconds % 60);
    }

    private static Component labelLoop(String loop) {
        return Component.translatable(switch (loop) {
            case "one" -> "gui.simplevoicechatmusic.loop_one";
            case "all" -> "gui.simplevoicechatmusic.loop_all";
            default -> "gui.simplevoicechatmusic.loop_off";
        });
    }

    private static Component labelSource(String source) {
        return Component.translatable(switch (source) {
            case "bilibili" -> "gui.simplevoicechatmusic.source_bilibili";
            case "netease" -> "gui.simplevoicechatmusic.source_netease";
            case "kugou" -> "gui.simplevoicechatmusic.source_kugou";
            case "kugouconcept" -> "gui.simplevoicechatmusic.source_kugouconcept";
            case "youtube" -> "gui.simplevoicechatmusic.source_youtube";
            case "soundcloud" -> "gui.simplevoicechatmusic.source_soundcloud";
            default -> "gui.simplevoicechatmusic.source_all";
        });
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

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
