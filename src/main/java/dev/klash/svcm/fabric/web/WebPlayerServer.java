package dev.klash.svcm.fabric.web;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.config.ModConfig;
import dev.klash.svcm.fabric.config.PluginSettings;
import net.minecraft.server.MinecraftServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 网页收听服务：状态页 + JSON 接口 + 音频流代理。
 *
 * <p>浏览器直接访问酷狗 / B 站 / 网易云的直链会被防盗链拦掉，所以这里由服务端
 * 带上正确的 Referer / User-Agent 拉流，再转发给浏览器，并转发 Range 以支持拖动进度。</p>
 */
public final class WebPlayerServer {

    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private static final ExecutorService WORKERS = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "svcm-web");
        thread.setDaemon(true);
        return thread;
    });

    private static HttpServer server;

    private WebPlayerServer() {
    }

    public static void start(MinecraftServer minecraftServer) {
        if (!ModConfig.webEnabled() || server != null) {
            return;
        }

        try {
            server = HttpServer.create(new InetSocketAddress(ModConfig.webPort()), 0);
            server.createContext("/api/now", exchange -> guard(exchange, WebPlayerServer::nowJson, "application/json"));
            server.createContext("/api/rooms", exchange -> guard(exchange, WebPlayerServer::nowJson, "application/json"));
            server.createContext("/api/spectra", exchange -> guard(exchange, WebPlayerServer::spectraJson, "application/json"));
            server.createContext("/api/default", exchange -> guard(exchange, WebPlayerServer::defaultJson, "application/json"));
            server.createContext("/api/queue", exchange -> guard(exchange, WebPlayerServer::queueJson, "application/json"));
            server.createContext("/audio", WebPlayerServer::audio);
            server.createContext("/qr/", WebPlayerServer::qr);
            server.createContext("/", exchange -> guard(exchange, WebPlayerServer::page, "text/html"));
            server.setExecutor(WORKERS);
            server.start();
            SimpleVoiceChatMusicFabric.LOGGER.info("Web player listening on port " + ModConfig.webPort());
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not start web player: " + e.getMessage());
            server = null;
        }
    }

    public static void stop() {
        HttpServer current = server;
        server = null;

        if (current != null) {
            current.stop(0);
            SimpleVoiceChatMusicFabric.LOGGER.info("Web player stopped");
        }
    }

    private static void guard(HttpExchange exchange, Handler handler, String contentType) throws IOException {
        try {
            if (!authorized(exchange)) {
                deny(exchange);
                return;
            }

            byte[] body = handler.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", contentType + "; charset=utf-8");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.debug("web error: " + e.getMessage());
        } finally {
            exchange.close();
        }
    }

    private static void qr(HttpExchange exchange) throws IOException {
        try {
            if (!authorized(exchange)) {
                deny(exchange);
                return;
            }

            String path = exchange.getRequestURI().getPath();
            String id = path.substring("/qr/".length());

            if (id.endsWith(".png")) {
                id = id.substring(0, id.length() - 4);
            }

            byte[] png = dev.klash.svcm.fabric.login.LoginManager.qrPng(id);

            if (png == null) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            exchange.getResponseHeaders().set("Content-Type", "image/png");
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.sendResponseHeaders(200, png.length);

            try (OutputStream out = exchange.getResponseBody()) {
                out.write(png);
            }
        } finally {
            exchange.close();
        }
    }

    private static void audio(HttpExchange exchange) throws IOException {        try {
            if (!authorized(exchange)) {
                deny(exchange);
                return;
            }

            String query = exchange.getRequestURI().getQuery();
            String playerName = queryParam(query, "player");
            MusicManager.Session session = null;
            MusicManager.Session fallback = null;

            for (MusicManager.Session candidate : MusicManager.get().sessions()) {
                if (playerName != null) {
                    if (candidate.ownerName().equalsIgnoreCase(playerName)) {
                        session = candidate;
                        break;
                    }
                } else {
                    if (fallback == null) {
                        fallback = candidate;
                    }

                    if (!candidate.currentUrl().isBlank()) {
                        session = candidate;
                        break;
                    }
                }
            }

            if (session == null) {
                session = fallback;
            }

            String url = session == null ? "" : session.currentUrl();

            if (url.isBlank()) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("User-Agent", PluginSettings.get().httpUserAgent())
                    .header("Accept", "*/*");

            String referer = refererFor(url);

            if (referer != null) {
                request.header("Referer", referer);
            }

            String range = exchange.getRequestHeaders().getFirst("Range");

            if (range != null && !range.isBlank()) {
                request.header("Range", range);
            }

            HttpResponse<InputStream> upstream;

            try {
                upstream = HTTP.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
            } catch (Exception e) {
                SimpleVoiceChatMusicFabric.LOGGER.debug("web audio fetch failed: " + e.getMessage());
                exchange.sendResponseHeaders(502, -1);
                return;
            }

            int status = upstream.statusCode();

            if (status >= 400) {
                SimpleVoiceChatMusicFabric.LOGGER.debug("web audio upstream status " + status + " for " + url);
                upstream.body().close();
                exchange.sendResponseHeaders(502, -1);
                return;
            }

            var headers = exchange.getResponseHeaders();
            headers.set("Content-Type", upstream.headers().firstValue("Content-Type").orElse("audio/mpeg"));
            headers.set("Cache-Control", "no-store");
            headers.set("Content-Disposition", "inline");
            upstream.headers().firstValue("Accept-Ranges").ifPresent(value -> headers.set("Accept-Ranges", value));
            upstream.headers().firstValue("Content-Range").ifPresent(value -> headers.set("Content-Range", value));

            long length = upstream.headers().firstValueAsLong("Content-Length").orElse(-1L);
            boolean head = "HEAD".equalsIgnoreCase(exchange.getRequestMethod());
            exchange.sendResponseHeaders(status, head ? -1 : (length > 0 ? length : 0));

            if (!head) {
                try (InputStream in = upstream.body(); OutputStream out = exchange.getResponseBody()) {
                    byte[] buffer = new byte[16384];
                    int read;

                    while ((read = in.read(buffer)) >= 0) {
                        out.write(buffer, 0, read);
                    }

                    out.flush();
                }
            } else {
                upstream.body().close();
            }
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.debug("audio proxy error: " + e.getMessage());

            try {
                exchange.sendResponseHeaders(500, -1);
            } catch (Exception ignored) {
            }
        } finally {
            exchange.close();
        }
    }

    private static String nowJson() {
        List<Map<String, Object>> rooms = new ArrayList<>();

        for (MusicManager.Session session : MusicManager.get().sessions()) {
            if (session.player().getPlayingTrack() == null) {
                continue;
            }

            Map<String, Object> room = new LinkedHashMap<>();
            room.put("id", session.id());
            room.put("player", session.ownerName());
            room.put("title", session.currentTitle());
            room.put("artist", session.currentArtist());
            room.put("position", session.positionMs());
            room.put("duration", session.durationMs());
            room.put("paused", session.paused());
            room.put("queue", session.queue().size());
            room.put("upcoming", session.upcoming(8));
            rooms.add(room);
        }

        return GSON.toJson(rooms);
    }

    private static String spectraJson() {
        List<Map<String, Object>> result = new ArrayList<>();

        for (MusicManager.Session session : MusicManager.get().sessions()) {
            if (session.player().getPlayingTrack() == null) {
                continue;
            }

            Map<String, Object> room = new LinkedHashMap<>();
            room.put("id", session.id());
            room.put("bands", dev.klash.svcm.fabric.audio.Spectrum.get(session.id()));
            result.add(room);
        }

        return GSON.toJson(result);
    }

    private static String defaultJson() {
        Map<String, Object> result = new LinkedHashMap<>();
        String room = "";

        for (MusicManager.Session session : MusicManager.get().sessions()) {
            if (session.player().getPlayingTrack() != null) {
                room = session.id();
                break;
            }
        }

        result.put("room", room);
        return GSON.toJson(result);
    }

    private static String queueJson() {
        Map<String, Object> result = new LinkedHashMap<>();

        for (MusicManager.Session session : MusicManager.get().sessions()) {
            result.put(session.ownerName(), session.upcoming(50));
        }

        return GSON.toJson(result);
    }

    private static String page() {
        return """
                <!doctype html>
                <html lang="zh">
                <head>
                <meta charset="utf-8">
                <meta name="viewport" content="width=device-width,initial-scale=1">
                <title>SimpleVoiceChatMusic</title>
                <style>
                :root{color-scheme:dark;--bg:#0d1117;--card:#161b22;--line:#30363d;--fg:#e6edf3;--dim:#8b949e;--accent:#58a6ff;--green:#3fb950}
                *{box-sizing:border-box}
                body{margin:0;background:radial-gradient(1200px 600px at 20% -10%,#1b2a4a 0%,var(--bg) 55%);color:var(--fg);
                font:15px/1.5 -apple-system,BlinkMacSystemFont,"Segoe UI","Microsoft YaHei",sans-serif;min-height:100vh}
                header{display:flex;align-items:center;justify-content:space-between;padding:20px 24px 8px;max-width:980px;margin:0 auto}
                h1{font-size:19px;margin:0;letter-spacing:.4px}
                h1 span{color:var(--accent)}
                #status{color:var(--dim);font-size:13px}
                main{max-width:980px;margin:0 auto;padding:8px 24px 220px}
                #rooms{display:grid;grid-template-columns:repeat(auto-fill,minmax(280px,1fr));gap:12px}
                .card{background:var(--card);border:1px solid var(--line);border-radius:14px;padding:14px 16px;cursor:pointer;
                transition:border-color .15s,transform .15s;position:relative;overflow:hidden}
                .card:hover{border-color:#4a5568;transform:translateY(-1px)}
                .card.active{border-color:var(--accent);box-shadow:0 0 0 1px var(--accent) inset}
                .who{display:flex;align-items:center;justify-content:space-between;font-size:12px;color:var(--dim)}
                .tag{font-size:11px;padding:1px 7px;border-radius:99px;border:1px solid var(--line)}
                .tag.live{color:var(--green);border-color:#22452c}
                .tag.paused{color:#d29922;border-color:#4d3a12}
                .name{font-weight:600;margin:8px 0 2px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
                .artist{color:var(--dim);font-size:13px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
                .bar{height:3px;background:#21262d;border-radius:99px;margin:10px 0 6px;overflow:hidden}
                .bar i{display:block;height:100%;background:linear-gradient(90deg,#1f6feb,#58a6ff);border-radius:99px}
                .spec{display:flex;align-items:flex-end;gap:2px;height:34px;margin:10px 0 4px}
                .spec i{flex:1;min-height:2px;border-radius:2px;background:linear-gradient(180deg,#7c4dff,#58a6ff);transition:height .08s linear}
                .meta{display:flex;justify-content:space-between;font-size:12px;color:var(--dim)}
                #empty{color:var(--dim);text-align:center;padding:60px 0}
                #dock{position:fixed;left:0;right:0;bottom:0;background:rgba(13,17,23,.92);backdrop-filter:blur(12px);
                border-top:1px solid var(--line);padding:12px 24px 18px;display:none}
                #dock.show{display:block}
                #dock .inner{max-width:980px;margin:0 auto;display:flex;gap:16px;align-items:center;flex-wrap:wrap}
                #now{min-width:200px;flex:1}
                #now b{display:block;font-size:14px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
                #now small{color:var(--dim)}
                audio{flex:2;min-width:260px;height:38px;filter:invert(.92) hue-rotate(180deg)}
                @media(max-width:560px){main{padding:8px 14px 200px}header{padding:16px 14px 6px}#dock{padding:10px 14px 14px}}
                </style>
                </head>
                <body>
                <header>
                  <h1>SimpleVoiceChat<span>Music</span></h1>
                  <div id="status">连接中…</div>
                </header>
                <main>
                  <div id="rooms"></div>
                  <div id="empty" hidden>当前没有玩家在播放音乐</div>
                </main>
                <div id="dock">
                  <div class="inner">
                    <div id="now"><b>未选择</b><small></small></div>
                    <audio id="audio" controls preload="none"></audio>
                  </div>
                </div>
                <script>
                const token = new URLSearchParams(location.search).get('token') || '';
                const suffix = token ? '?token=' + encodeURIComponent(token) : '';
                const roomsEl = document.getElementById('rooms');
                const emptyEl = document.getElementById('empty');
                const statusEl = document.getElementById('status');
                const dockEl = document.getElementById('dock');
                const nowEl = document.getElementById('now');
                const audio = document.getElementById('audio');
                let selected = null;
                let currentKey = '';
                let rooms = [];
                let spectra = {};

                const fmt = ms => {
                  const total = Math.max(0, Math.round((ms || 0) / 1000));
                  return Math.floor(total / 60) + ':' + String(total % 60).padStart(2, '0');
                };

                const esc = value => String(value == null ? '' : value)
                  .replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;')
                  .replace(/"/g, '&quot;').replace(/'/g, '&#39;');

                function setStatus(text, bad) {
                  statusEl.textContent = text;
                  statusEl.style.color = bad ? '#f85149' : '';
                }

                function render() {
                  roomsEl.innerHTML = rooms.map(room => {
                    const active = room.player === selected;
                    const progress = room.duration > 0 ? Math.min(100, room.position / room.duration * 100) : 0;
                    return '<div class="card' + (active ? ' active' : '') + '" data-player="' + esc(room.player) + '">'
                      + '<div class="who"><span>' + esc(room.player) + '</span>'
                      + '<span class="tag ' + (room.paused ? 'paused' : 'live') + '">' + (room.paused ? '已暂停' : '直播中') + '</span></div>'
                      + '<div class="name">' + esc(room.title || '未知歌曲') + '</div>'
                      + '<div class="artist">' + esc(room.artist || '') + '</div>'
                      + '<div class="spec" data-room="' + esc(room.id) + '">'
                      + Array.from({length: 16}, () => '<i style="height:4%"></i>').join('') + '</div>'
                      + '<div class="bar"><i style="width:' + progress + '%"></i></div>'
                      + '<div class="meta"><span>' + fmt(room.position) + ' / ' + fmt(room.duration) + '</span>'
                      + '<span>队列 ' + room.queue + '</span></div></div>';
                  }).join('');
                  emptyEl.hidden = rooms.length > 0;

                  roomsEl.querySelectorAll('.card').forEach(card => {
                    card.onclick = () => {
                      selected = card.dataset.player;
                      currentKey = '';
                      render();
                      const room = rooms.find(item => item.player === selected);
                      if (room) attach(room, true);
                    };
                  });

                  const room = rooms.find(item => item.player === selected);
                  if (!room) {
                    if (rooms.length) selected = rooms[0].player;
                    else { dockEl.classList.remove('show'); currentKey = ''; }
                    return;
                  }

                  dockEl.classList.add('show');
                  nowEl.innerHTML = '<b>' + esc(room.player) + ' · ' + esc(room.title || '未知歌曲') + '</b>'
                    + '<small>' + esc(room.artist || '') + '</small>';
                  if (room.paused && !audio.paused && audio.dataset.player === room.player) audio.pause();
                  const key = room.player + '|' + room.title + '|' + room.duration;
                  if (key !== currentKey) attach(room, audio.src !== '' && !audio.paused);
                }

                function attach(room, autoplay) {
                  currentKey = room.player + '|' + room.title + '|' + room.duration;
                  audio.dataset.seek = String(Math.max(0, room.position) / 1000);
                  audio.dataset.player = room.player;
                  audio.src = '/audio?player=' + encodeURIComponent(room.player) + '&t=' + Date.now() + (token ? '&token=' + encodeURIComponent(token) : '');
                  if (autoplay) audio.play().catch(() => {});
                }

                audio.addEventListener('loadedmetadata', () => {
                  const seek = parseFloat(audio.dataset.seek || '0');
                  if (seek > 0.5 && isFinite(audio.duration)) {
                    audio.currentTime = Math.min(seek, Math.max(0, audio.duration - 0.5));
                  }
                  audio.dataset.seek = '0';
                });

                audio.addEventListener('error', () => {
                  if (audio.dataset.player) setStatus('音频加载失败，稍后重试', true);
                });

                async function refresh() {
                  try {
                    const response = await fetch('/api/now' + suffix, {cache: 'no-store'});
                    if (!response.ok) throw new Error('HTTP ' + response.status);
                    rooms = await response.json();
                    render();
                    paintSpectra();
                    setStatus('在线 · ' + rooms.length + ' 个播放中');
                  } catch (e) {
                    setStatus('连接失败', true);
                  }
                }

                function paintSpectra() {
                  document.querySelectorAll('.spec').forEach(el => {
                    const bands = spectra[el.dataset.room];
                    if (!bands) return;
                    const bars = el.children;
                    for (let i = 0; i < bars.length; i++) {
                      bars[i].style.height = Math.max(3, Math.round((bands[i] || 0) * 100)) + '%';
                    }
                  });
                }

                async function refreshSpectra() {
                  if (document.hidden) return;
                  try {
                    const response = await fetch('/api/spectra' + suffix, {cache: 'no-store'});
                    if (!response.ok) return;
                    const list = await response.json();
                    spectra = {};
                    for (const item of list) spectra[item.id] = item.bands;
                    paintSpectra();
                  } catch (e) {
                  }
                }

                document.addEventListener('visibilitychange', () => {
                  if (!document.hidden) refresh();
                });

                refresh();
                setInterval(refresh, 2500);
                setInterval(refreshSpectra, 150);
                </script>
                </body>
                </html>
                """;
    }

    private static boolean authorized(HttpExchange exchange) {
        String token = ModConfig.webToken();

        if (token.isEmpty()) {
            return true;
        }

        String query = exchange.getRequestURI().getQuery();
        String fromQuery = queryParam(query, "token");

        if (fromQuery != null && fromQuery.equals(token)) {
            return true;
        }

        String cookie = exchange.getRequestHeaders().getFirst("Cookie");

        if (cookie != null) {
            for (String part : cookie.split(";")) {
                String value = part.trim();

                if (value.startsWith("svcm_token=") && value.substring("svcm_token=".length()).equals(token)) {
                    return true;
                }
            }
        }

        return false;
    }

    private static void deny(HttpExchange exchange) throws IOException {
        byte[] body = "403 需要 token：在地址后追加 ?token=<web.token>".getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(403, body.length);

        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static String queryParam(String query, String name) {
        if (query == null || query.isBlank()) {
            return null;
        }

        for (String part : query.split("&")) {
            int equals = part.indexOf('=');

            if (equals > 0 && part.substring(0, equals).equals(name)) {
                try {
                    return URLDecoder.decode(part.substring(equals + 1), StandardCharsets.UTF_8);
                } catch (Exception ignored) {
                    return part.substring(equals + 1);
                }
            }
        }

        return null;
    }

    private static String refererFor(String url) {
        try {
            String host = URI.create(url).getHost();

            if (host == null) {
                return null;
            }

            if (host.contains("bilivideo") || host.contains("bilibili")) {
                return "https://www.bilibili.com/";
            }

            if (host.contains("kugou")) {
                return "https://www.kugou.com/";
            }

            if (host.contains("126.net") || host.contains("163.com")) {
                return "https://music.163.com/";
            }
        } catch (Exception ignored) {
        }

        return null;
    }

    private interface Handler {
        String get();
    }
}
