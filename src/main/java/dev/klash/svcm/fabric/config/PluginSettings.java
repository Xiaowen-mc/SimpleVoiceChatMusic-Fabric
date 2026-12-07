package dev.klash.svcm.fabric.config;

/**
 * Fabric 版配置占位（里程碑 2）。
 *
 * <p>先提供音源 API 需要的默认值，后续里程碑接入 YAML 文件。</p>
 */
public final class PluginSettings {

    public record Bilibili(String searchUrl, String viewUrl, String viewUrlAid,
                           String playUrl, String pgcSeasonUrl, String pgcPlayUrl) {
    }

    private static final PluginSettings INSTANCE = new PluginSettings();

    private final Bilibili bilibili = new Bilibili(
            "https://api.bilibili.com/x/web-interface/search/type?search_type=video&keyword={query}&page=1&page_size={limit}",
            "https://api.bilibili.com/x/web-interface/view?bvid={bvid}",
            "https://api.bilibili.com/x/web-interface/view?aid={aid}",
            "https://api.bilibili.com/x/player/playurl?bvid={bvid}&cid={cid}&fnval=16&fnver=0&fourk=1",
            "https://api.bilibili.com/pgc/view/web/season?ep_id={epId}&season_id={seasonId}",
            "https://api.bilibili.com/pgc/player/web/playurl?ep_id={epId}&cid={cid}&fnval=16&fnver=0&fourk=1");

    private PluginSettings() {
    }

    public static PluginSettings get() {
        return INSTANCE;
    }

    public Bilibili bilibili() {
        return bilibili;
    }

    public String httpUserAgent() {
        return "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                + "(KHTML, like Gecko) Chrome/122.0 Safari/537.36";
    }

    public String httpReferer() {
        return "";
    }

    public long httpConnectTimeoutMs() {
        return 8000L;
    }

    public long httpReadTimeoutMs() {
        return 15000L;
    }

    public String netEaseQuality() {
        return "exhigh";
    }
}
