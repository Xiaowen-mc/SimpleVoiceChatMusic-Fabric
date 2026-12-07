package dev.klash.svcm.fabric.voice;

import de.maxhenkel.voicechat.api.Group;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.config.ModConfig;
import net.minecraft.server.level.ServerPlayer;

/**
 * 自动加入默认语音组（对齐插件版的「音乐」组）。
 */
public final class SvcmGroups {

    private SvcmGroups() {
    }

    public static void autoJoin(ServerPlayer player) {
        if (!ModConfig.autoJoinGroup()) {
            return;
        }

        VoicechatServerApi api = SvcmVoicePlugin.api();

        if (api == null) {
            return;
        }

        VoicechatConnection connection = api.getConnectionOf(player.getUUID());

        if (connection == null || connection.getGroup() != null) {
            return;
        }

        String name = ModConfig.autoGroupName();
        Group group = api.getGroups().stream()
                .filter(candidate -> name.equals(candidate.getName()))
                .findFirst()
                .orElse(null);

        if (group == null) {
            String password = ModConfig.autoGroupPassword();
            group = api.createGroup(name, password.isEmpty() ? null : password,
                    ModConfig.autoGroupPersistent());
        }

        if (group != null) {
            connection.setGroup(group);
            SimpleVoiceChatMusicFabric.LOGGER.info("Auto-joined group " + name + " for "
                    + player.getStringUUID());
        }
    }
}
