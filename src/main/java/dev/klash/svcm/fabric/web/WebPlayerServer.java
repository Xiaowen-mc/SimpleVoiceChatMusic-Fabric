package dev.klash.svcm.fabric.web;

import com.google.gson.Gson;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.klash.svcm.fabric.SimpleVoiceChatMusicFabric;
import dev.klash.svcm.fabric.audio.MusicManager;
import dev.klash.svcm.fabric.config.ModConfig;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 网页收听服务（第一版：状态页 + JSON 接口）。
 */
public final class WebPlayerServer {

    private static final Gson GSON = new Gson();
    private static HttpServer server;

    private WebPlayerServer() {
    }

    public static void start(MinecraftServer mcServer) {
        if (!ModConfig.webEnabled() || server != null) {
            return;
        }

        try {
            server = HttpServer.create(new InetSocketAddress(ModConfig.webPort()), 0);
            server.createContext("/api/now", exchange -> handle(exchange, WebPlayerServer::nowJson));
            server.createContext("/audio", WebPlayerServer::audio);
            server.createContext("/", exchange -> handle(exchange, WebPlayerServer::page));
            server.setExecutor(null);
            server.start();
            SimpleVoiceChatMusicFabric.LOGGER.info("Web player on port " + ModConfig.webPort());
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.warn("Could not start web player: " + e.getMessage());
        }
    }

    private static void handle(HttpExchange exchange, Handler handler) {
        try {
            String token = ModConfig.webToken();

            if (!token.isEmpty()) {
                String query = exchange.getRequestURI().getQuery();

                if (query == null || !query.contains("token=" + token)) {
                    exchange.sendResponseHeaders(403, -1);
                    exchange.close();
                    return;
                }
            }

            byte[] body = handler.get().getBytes(StandardCharsets.UTF_8);
            String type = exchange.getRequestURI().getPath().startsWith("/api/") ? "application/json" : "text/html";
            exchange.getResponseHeaders().set("Content-Type", type + "; charset=utf-8");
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

    private static void audio(HttpExchange exchange) {
        try {
            String token = ModConfig.webToken();
            String query = exchange.getRequestURI().getQuery();

            if (!token.isEmpty() && (query == null || !query.contains("token=" + token))) {
                exchange.sendResponseHeaders(403, -1);
                return;
            }

            String playerName = null;

            if (query != null) {
                for (String part : query.split("&")) {
                    if (part.startsWith("player=")) {
                        playerName = java.net.URLDecoder.decode(part.substring(7),
                                java.nio.charset.StandardCharsets.UTF_8);
                    }
                }
            }

            String url = "";

            for (MusicManager.Session session : MusicManager.get().sessions()) {
                if (playerName == null || session.ownerName().equalsIgnoreCase(playerName)) {
                    url = session.currentUrl();
                    break;
                }
            }

            if (url.isEmpty()) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }

            exchange.getResponseHeaders().set("Location", url);
            exchange.sendResponseHeaders(302, -1);
        } catch (Exception e) {
            SimpleVoiceChatMusicFabric.LOGGER.debug("audio error: " + e.getMessage());
        } finally {
            exchange.close();
        }
    }

    private static String nowJson() {
        List<Map<String, Object>> rooms = new ArrayList<>();

        for (MusicManager.Session session : MusicManager.get().sessions()) {
            Map<String, Object> room = new LinkedHashMap<>();
            room.put("player", session.ownerName());
            room.put("playing", session.currentTitle());
            room.put("position", session.positionMs());
            room.put("duration", session.durationMs());
            room.put("queue", session.queue().size());
            rooms.add(room);
        }

        return GSON.toJson(rooms);
    }

    private static String page() {
        String data = nowJson();
        return """
                <!doctype html><html lang="zh"><head><meta charset="utf-8">
                <title>SimpleVoiceChatMusic</title>
                <style>body{background:#111;color:#eee;font-family:sans-serif;padding:24px}
                .card{background:#1c1c1c;border-radius:12px;padding:16px;margin:12px 0}
                h1{font-size:20px}a{color:#6cf}</style></head><body>
                <h1>SimpleVoiceChatMusic</h1>
                <audio id="player" controls style="width:100%%;margin:12px 0"></audio>
                <div id="rooms">加载中…</div>
                <script>
                const data=%s;
                const token=new URLSearchParams(location.search).get('token')||'';
                const el=document.getElementById('rooms');
                if(!data.length){el.textContent='当前没有播放';}
                else{
                  el.innerHTML=data.map(r=>`<div class="card" data-player="${r.player}"><b>${r.player}</b><br>
                  ${r.playing}<br><small>${Math.round(r.position/1000)}s /
                  ${Math.round(r.duration/1000)}s · 队列 ${r.queue}</small></div>`).join('');
                }
                document.querySelectorAll('.card').forEach(card=>{
                  card.onclick=()=>{
                    const p=card.dataset.player;
                    document.getElementById('player').src=
                      '/audio?player='+encodeURIComponent(p)+'&token='+encodeURIComponent(token);
                  };
                });
                </script></body></html>
                """.formatted(data);
    }

    private interface Handler {
        String get();
    }
}
