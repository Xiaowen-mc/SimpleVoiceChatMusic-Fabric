package dev.klash.svcm.fabric.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.klash.svcm.fabric.network.MenuNetwork.MenuStatePayload;
import dev.klash.svcm.fabric.network.MenuNetwork.OpenMenuPayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;

/**
 * 客户端入口：注册 GUI 按键和服务端菜单数据包。
 */
public final class SvcmClient implements ClientModInitializer {

    private static KeyMapping openMenuKey;

    @Override
    public void onInitializeClient() {
        openMenuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.simplevoicechatmusic.menu",
                InputConstants.Type.KEYBOARD,
                InputConstants.KEY_M,
                KeyMapping.Category.MISC));

        ClientPlayNetworking.registerGlobalReceiver(OpenMenuPayload.TYPE, (payload, context) ->
                context.client().execute(() -> context.client().gui.setScreen(new MusicScreen())));

        ClientPlayNetworking.registerGlobalReceiver(MenuStatePayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof MusicScreen screen) {
                        screen.update(payload);
                    }
                }));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (openMenuKey.consumeClick() && client.gui.screen() == null) {
                client.gui.setScreen(new MusicScreen());
            }
        });
    }
}
