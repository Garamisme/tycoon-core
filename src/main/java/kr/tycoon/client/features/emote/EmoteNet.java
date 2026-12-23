package kr.tycoon.client.features.emote;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.features.social.PresenceClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/**
 * 이모트 네트워크 — 같은 마크 서버에 있는 타이쿤 사용자끼리 이모트를 주고받는 방(api.tycoonclient.com/emote/ws)과
 * 내 이모트 휠(/cosmetics/me).
 *
 * <p>방 1개 = 마크 서버 1개, 방 키 = sha256(정규화한 "host:port") — 주소 원문은 우리 서버로 가지 않는다.
 * 모든 HTTP·WebSocket 은 데몬 스레드. 실패는 조용히(이모트만 안 퍼지고 게임은 그대로), 끊기면 5초→60초 백오프로 재접속.
 */
public final class EmoteNet {

    private static final String API = "https://api.tycoonclient.com";
    private static final String WS = "wss://api.tycoonclient.com/emote/ws?room=";
    private static final String UA = "MinecraftClient-Emote/1.0";
    private static final long BACKOFF_MIN_MS = 5_000;
    private static final long BACKOFF_MAX_MS = 60_000;
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "core-emote-net");
        t.setDaemon(true);
        return t;
    });

    private static volatile String room;        // 지금 있어야 할 방(없으면 null)
    private static volatile WebSocket socket;
    private static volatile boolean connecting;
    private static long nextAttemptMs;
    private static long backoffMs;

    private static volatile List<String> wheel = List.of();
    private static volatile List<String> owned = List.of();
    private static volatile int loadoutVersion;
    private static volatile boolean loadoutLoading;

    private EmoteNet() {
    }

    // ── 방 키 ───────────────────────────────────────────────────────────────

    /**
     * 서버 주소 → 방 키. 대소문자·기본 포트(25565) 차이만 흡수한다.
     * ponytail: 같은 서버를 다른 별칭(IP·다른 도메인)으로 들어오면 다른 방이 된다. 문제 되면 서버 디렉터리 id 로 묶을 것.
     */
    static String roomKey(String address) {
        if (address == null || address.isBlank()) {
            return null;
        }
        String a = address.trim().toLowerCase(Locale.ROOT);
        if (a.endsWith(".")) {
            a = a.substring(0, a.length() - 1);
        }
        if (a.indexOf(':') < 0) {   // 포트 없음 → 기본 포트. ':' 가 있으면(포트·IPv6) 그대로.
            a = a + ":25565";
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(a.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 방 가명 = sha256(roomKey + ":" + 하이픈 없는 uuid) 앞 16 hex. 워커 roomTag 와 같아야 한다.
     * 방은 uuid 대신 이 값만 보낸다 → 밖에서 들어온 사람은 모르는 사람의 uuid 를 얻지 못하고,
     * 같은 서버에 있는 우리는 월드에 보이는 플레이어 uuid 로 다시 계산해 맞춰 본다.
     */
    static String tag(String roomKey, UUID who) {
        try {
            String s = roomKey + ":" + who.toString().replace("-", "");
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(s.getBytes(StandardCharsets.UTF_8))).substring(0, 16);
        } catch (Exception e) {
            return null;
        }
    }

    private static final Map<UUID, String> TAGS = new ConcurrentHashMap<>();   // 지금 방 기준 캐시

    /** 지금 방에서 이 플레이어의 가명. 방이 없으면 null. 렌더 스레드에서 불린다(캐시라 해시는 사람당 1번). */
    static String tagOf(UUID who) {
        String r = room;
        if (r == null || who == null) {
            return null;
        }
        return TAGS.computeIfAbsent(who, u -> tag(r, u));
    }

    // ── 방 연결 (H2 클라 틱) ─────────────────────────────────────────────────

    public static void tick(Minecraft mc) {
        String want = null;
        if (Config.get().modules.emoteShare && PresenceClient.allowed() && mc.player != null) {
            ServerData sd = mc.getCurrentServer();   // 싱글플레이면 null
            want = sd == null ? null : roomKey(sd.ip);
        }
        if (!Objects.equals(want, room)) {
            room = want;
            TAGS.clear();   // 가명은 방마다 다르다
            closeSocket();
            EmoteController.clearRemote();
            backoffMs = 0;
            nextAttemptMs = 0;
        }
        if (want != null && socket == null && !connecting && System.currentTimeMillis() >= nextAttemptMs) {
            connect(want);
        }
    }

    private static void connect(String key) {
        connecting = true;
        POOL.submit(() -> {
            try {
                EmoteCatalog.ensureLoaded();
                String tk = PresenceClient.sessionToken();
                if (tk == null) {
                    throw new IllegalStateException("no session");
                }
                WebSocket ws = HTTP.newWebSocketBuilder()
                        .header("Authorization", "Bearer " + tk)
                        .header("User-Agent", UA)
                        .connectTimeout(Duration.ofSeconds(10))
                        .buildAsync(URI.create(WS + key), new Listener(key)).join();
                if (!key.equals(room)) {   // 그 사이 서버를 옮겼다
                    ws.sendClose(WebSocket.NORMAL_CLOSURE, "moved");
                    return;
                }
                socket = ws;
                backoffMs = 0;
                CoreLog.info("emote room connected");
            } catch (Exception e) {
                // 401 이면 토큰이 죽었을 수 있다 — 다음 시도는 새로 인증.
                PresenceClient.invalidateToken();
                scheduleRetry();
                CoreLog.info("emote room connect failed: " + e);
            } finally {
                connecting = false;
            }
        });
    }

    private static void scheduleRetry() {
        backoffMs = backoffMs == 0 ? BACKOFF_MIN_MS : Math.min(BACKOFF_MAX_MS, backoffMs * 2);
        nextAttemptMs = System.currentTimeMillis() + backoffMs;
    }

    private static void closeSocket() {
        WebSocket ws = socket;
        socket = null;
        if (ws != null) {
            try {
                ws.sendClose(WebSocket.NORMAL_CLOSURE, "bye");
            } catch (Exception ignored) {
                // 이미 끊김
            }
        }
    }

    public static void sendPlay(String id) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "play");
        o.addProperty("id", id);
        send(o.toString());
    }

    public static void sendStop() {
        send("{\"type\":\"stop\"}");
    }

    private static void send(String text) {
        WebSocket ws = socket;
        if (ws != null) {
            try {
                ws.sendText(text, true);
            } catch (Exception ignored) {
                // 끊긴 소켓 — onClose 가 재접속을 건다
            }
        }
    }

    /** 방에서 온 메시지 한 개. WebSocket 스레드에서 불린다(EmoteController 상태는 동시성 안전). */
    static void handle(String text) {
        JsonObject m = JsonParser.parseString(text).getAsJsonObject();
        String type = m.has("type") ? m.get("type").getAsString() : "";
        switch (type) {
            case "state" -> {
                for (JsonElement el : m.getAsJsonArray("playing")) {
                    JsonObject p = el.getAsJsonObject();
                    remotePlay(p.get("tag").getAsString(), p.get("id").getAsString(), p.get("started_at").getAsLong());
                }
            }
            case "play" -> remotePlay(m.get("tag").getAsString(), m.get("id").getAsString(), System.currentTimeMillis());
            case "stop" -> EmoteController.stopRemote(m.get("tag").getAsString());
            case "error" -> CoreLog.info("emote room: " + text);
            default -> { }
        }
    }

    private static void remotePlay(String tag, String id, long startedAtMs) {
        EmoteCatalog.Entry e = EmoteCatalog.get(id);
        if (tag != null && tag.matches("[0-9a-f]{16}") && e != null) {
            // 서버·내 시계 차이로 음수가 나올 수 있다 → 0 으로. 이미 끝난 건 tick 이 바로 치운다.
            EmoteController.playRemote(tag, e, Math.max(0, System.currentTimeMillis() - startedAtMs));
        }
    }

    private static final class Listener implements WebSocket.Listener {
        private final String key;
        private final StringBuilder buf = new StringBuilder();

        Listener(String key) {
            this.key = key;
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            buf.append(data);
            if (last) {
                String text = buf.toString();
                buf.setLength(0);
                try {
                    handle(text);
                } catch (Exception e) {
                    CoreLog.info("emote room: bad message " + e);
                }
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int status, String reason) {
            dropped(ws);
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            dropped(ws);
        }

        private void dropped(WebSocket ws) {
            if (socket == ws) {
                socket = null;
                EmoteController.clearRemote();
                if (key.equals(room)) {
                    scheduleRetry();
                }
            }
        }
    }

    // ── 내 휠 (/cosmetics/me) ────────────────────────────────────────────────

    /** 휠에 둔 이모트 id(빈 칸 제외). 아직 못 받았으면 빈 목록. */
    public static List<String> wheel() {
        return wheel;
    }

    public static List<String> owned() {
        return owned;
    }

    /** 받을 때마다 1씩 오른다 — 열린 휠 화면이 다시 그릴지 판단한다. */
    public static int loadoutVersion() {
        return loadoutVersion;
    }

    public static boolean loadoutLoading() {
        return loadoutLoading;
    }

    /** 휠·소유 목록을 백그라운드로 다시 받는다(휠을 열 때마다 — 런처에서 바꾼 게 바로 보이게). */
    public static void refreshLoadout() {
        if (loadoutLoading) {
            return;
        }
        loadoutLoading = true;
        EmoteCatalog.ensureLoaded();
        POOL.submit(() -> {
            try {
                String tk = PresenceClient.sessionToken();
                if (tk == null) {
                    return;
                }
                HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder()
                        .uri(URI.create(API + "/cosmetics/me")).timeout(Duration.ofSeconds(15))
                        .header("Authorization", "Bearer " + tk).header("User-Agent", UA).GET().build(),
                        HttpResponse.BodyHandlers.ofString());
                if (r.statusCode() == 401) {
                    PresenceClient.invalidateToken();
                    return;
                }
                if (r.statusCode() != 200) {
                    return;
                }
                JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
                wheel = ids(o.getAsJsonArray("emote_wheel"));
                owned = ids(o.getAsJsonArray("owned"));
                loadoutVersion++;
            } catch (Exception e) {
                CoreLog.info("emote loadout failed: " + e);
            } finally {
                loadoutLoading = false;
            }
        });
    }

    private static List<String> ids(JsonArray arr) {
        List<String> out = new ArrayList<>();
        if (arr != null) {
            for (JsonElement el : arr) {
                if (el != null && el.isJsonPrimitive()) {
                    out.add(el.getAsString());
                }
            }
        }
        return List.copyOf(out);
    }
}
