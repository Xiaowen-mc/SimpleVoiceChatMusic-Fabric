package dev.klash.svcm.fabric.util;

import dev.klash.svcm.fabric.config.ModConfig;
import dev.klash.svcm.fabric.config.PluginSettings;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 直链预检：只读取前 1 KiB，提前发现 403/404、网页、0 字节的 CDN。
 *
 * <p>失败结果会缓存一段时间，避免反复点同一个坏链接。</p>
 */
public final class LinkPreflight {

    public record Result(boolean ok, String reason) {
    }

    private record Failure(String reason, long at) {
    }

    private static final Map<String, Failure> FAILURES = new ConcurrentHashMap<>();

    private LinkPreflight() {
    }

    public static Result check(String url) {
        if (!ModConfig.preflightEnabled() || url == null || url.isBlank()) {
            return new Result(true, "");
        }

        long ttl = ModConfig.failureCacheSeconds() * 1000L;
        Failure cached = FAILURES.get(url);

        if (cached != null) {
            if (ttl <= 0 || System.currentTimeMillis() - cached.at() < ttl) {
                return new Result(false, cached.reason());
            }

            FAILURES.remove(url);
        }

        HttpURLConnection connection = null;

        try {
            connection = (HttpURLConnection) URI.create(url).toURL().openConnection();
            int timeout = ModConfig.preflightTimeoutMs();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeout);
            connection.setReadTimeout(timeout);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", PluginSettings.get().httpUserAgent());
            connection.setRequestProperty("Range", "bytes=0-1023");

            int status = connection.getResponseCode();

            if (status == 401 || status == 403) {
                return fail(url, "HTTP " + status + "（防盗链或需要登录）");
            }

            if (status == 404) {
                return fail(url, "HTTP 404（资源不存在）");
            }

            if (status >= 500) {
                return fail(url, "HTTP " + status + "（服务器错误）");
            }

            if (status >= 400) {
                return fail(url, "HTTP " + status);
            }

            String type = connection.getContentType();

            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[1024];
                int read = input.read(buffer);

                if (read <= 0 && connection.getContentLengthLong() > 0) {
                    return fail(url, "返回 0 字节");
                }

                if (read > 0 && type != null && type.toLowerCase(java.util.Locale.ROOT).startsWith("text/html")) {
                    return fail(url, "返回的是网页而不是音频");
                }
            }

            return new Result(true, "");
        } catch (Exception e) {
            return fail(url, String.valueOf(e.getMessage()));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static Result fail(String url, String reason) {
        if (ModConfig.failureCacheSeconds() > 0) {
            FAILURES.put(url, new Failure(reason, System.currentTimeMillis()));
        }

        return new Result(false, reason);
    }
}
