package dev.klash.svcm.fabric.login;

import java.util.Locale;

/**
 * 可登录的音源平台。
 */
public enum LoginPlatform {
    NETEASE("netease", "网易云", "MUSIC_U="),
    BILIBILI("bilibili", "B 站", "SESSDATA="),
    KUGOU("kugou", "酷狗", "token="),
    KUGOU_CONCEPT("kugouconcept", "酷狗概念版", "token=");

    private final String id;
    private final String label;
    private final String requiredCookie;

    LoginPlatform(String id, String label, String requiredCookie) {
        this.id = id;
        this.label = label;
        this.requiredCookie = requiredCookie;
    }

    public String id() {
        return id;
    }

    public String label() {
        return label;
    }

    public String requiredCookie() {
        return requiredCookie;
    }

    public static LoginPlatform parse(String raw) {
        String value = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);

        return switch (value) {
            case "netease", "网易云", "网易云音乐", "wyy" -> NETEASE;
            case "bilibili", "b站", "哔哩哔哩", "bili" -> BILIBILI;
            case "kugou", "kg", "酷狗" -> KUGOU;
            case "kugouconcept", "kugou-concept", "kgc", "酷狗概念版", "概念版" -> KUGOU_CONCEPT;
            default -> null;
        };
    }
}
