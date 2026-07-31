package kr.dongleland.core.features.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import kr.dongleland.core.features.social.SocialData.Friend;
import net.minecraft.client.Minecraft;

/**
 * 프레즌스("어느 서버 접속 중") 조회 — 우리 백엔드(api.tycoonclient.com, Workers+D1).
 *
 * <p>신원 증명은 <b>hasJoined 핸드셰이크</b>: 인게임 토큰으로 Mojang join 을 한 뒤
 * 우리 /auth 에 username+serverId 만 보내면(MS/MC 토큰은 우리 서버로 안 감) 서버가
 * hasJoined 로 검증하고 세션 토큰을 발급한다(런처 presence.py 와 같은 기법).
 *
 * <p>이 클라이언트는 <b>소비자</b>다 — 자기 상태를 게시하는 건 런처 몫이고, 여기서는
 * 친구들의 상태를 조회만 한다. 모든 HTTP 는 데몬 스레드, 결과는 {@link SocialData} 로.
 */
public final class PresenceClient {

    private static final String API = "https://api.tycoonclient.com";
    private static final String CONTENT = "https://content.tycoonclient.com";
    private static final String JOIN = "https://sessionserver.mojang.com/session/minecraft/join";
    // Cloudflare 는 UA 없는 요청을 막을 수 있으므로 우리 도메인 요청엔 반드시 UA 를 넣는다.
    private static final String UA = "MinecraftClient-Presence/1.0";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "core-presence");
        t.setDaemon(true);
        return t;
    });
    private static final SecureRandom RNG = new SecureRandom();

    private static volatile String token;
    private static volatile long tokenExpMs;
    private static volatile Map<String, String> serverNames;   // servers.json: id → name

    private PresenceClient() {
    }

    /** 친구들의 접속 상태를 조회해 data 에 반영. 실패는 조용히 무시(무음 폴백). */
    public static void refresh(SocialData data, List<Friend> friends) {
        if (friends == null || friends.isEmpty()) {
            data.setPresence(Map.of());
            return;
        }
        String access;
        String uuid;
        String name;
        try {
            access = Minecraft.getInstance().getUser().getAccessToken();
            uuid = Minecraft.getInstance().getUser().getProfileId().toString().replace("-", "").toLowerCase();
            name = Minecraft.getInstance().getUser().getName();
        } catch (Exception e) {
            return;
        }
        if (access == null || access.isEmpty()) {
            return;
        }
        String ids = friends.stream()
                .map(f -> f.profileId().replace("-", "").toLowerCase())
                .collect(Collectors.joining(","));
        POOL.submit(() -> {
            try {
                String tk = ensureAuth(access, uuid, name);
                if (tk == null) {
                    return;
                }
                JsonObject res = queryPresence(tk, ids);
                if (res == null) {   // 401 → 재인증 1회
                    token = null;
                    tk = ensureAuth(access, uuid, name);
                    if (tk == null) {
                        return;
                    }
                    res = queryPresence(tk, ids);
                    if (res == null) {
                        return;
                    }
                }
                data.setPresence(parsePresence(res));
            } catch (Exception ignore) {
                // 백엔드가 죽어도 친구 탭은 그대로 — 배지만 안 뜬다.
            }
        });
    }

    // ── hasJoined 인증 ────────────────────────────────────────────────────────
    private static String ensureAuth(String access, String uuidNoDash, String name) throws Exception {
        String t = token;
        if (t != null && System.currentTimeMillis() < tokenExpMs - 60_000) {
            return t;
        }
        String serverId = randomHex();

        JsonObject join = new JsonObject();
        join.addProperty("accessToken", access);
        join.addProperty("selectedProfile", uuidNoDash);
        join.addProperty("serverId", serverId);
        HttpResponse<String> jr = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(JOIN)).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(join.toString())).build(),
                HttpResponse.BodyHandlers.ofString());
        if (jr.statusCode() != 204) {
            return null;
        }

        JsonObject authBody = new JsonObject();
        authBody.addProperty("username", name);
        authBody.addProperty("serverId", serverId);
        HttpResponse<String> ar = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(API + "/auth")).timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json").header("User-Agent", UA)
                .POST(HttpRequest.BodyPublishers.ofString(authBody.toString())).build(),
                HttpResponse.BodyHandlers.ofString());
        if (ar.statusCode() != 200) {
            return null;
        }
        JsonObject o = JsonParser.parseString(ar.body()).getAsJsonObject();
        String tok = o.has("token") ? o.get("token").getAsString() : null;
        if (tok == null) {
            return null;
        }
        long exp = o.has("expires_at") ? o.get("expires_at").getAsLong() * 1000L
                : System.currentTimeMillis() + 3_600_000L;
        token = tok;
        tokenExpMs = exp;
        return tok;
    }

    // ── presence 조회 ─────────────────────────────────────────────────────────
    /** 200 → JsonObject, 401 → null(재인증 신호), 그 외 → 예외. */
    private static JsonObject queryPresence(String tk, String ids) throws Exception {
        String url = API + "/presence?uuids=" + java.net.URLEncoder.encode(ids, java.nio.charset.StandardCharsets.UTF_8);
        HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(url)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + tk).header("User-Agent", UA)
                .header("Accept", "application/json").GET().build(),
                HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() == 401) {
            return null;
        }
        if (r.statusCode() != 200) {
            throw new IllegalStateException("presence " + r.statusCode());
        }
        return JsonParser.parseString(r.body()).getAsJsonObject();
    }

    private static Map<String, String> parsePresence(JsonObject res) {
        Map<String, String> out = new HashMap<>();
        JsonObject p = res.has("presence") && res.get("presence").isJsonObject()
                ? res.getAsJsonObject("presence") : null;
        if (p == null) {
            return out;
        }
        Map<String, String> names = serverNames();
        for (Map.Entry<String, JsonElement> e : p.entrySet()) {
            if (!e.getValue().isJsonObject()) {
                continue;
            }
            JsonObject v = e.getValue().getAsJsonObject();
            String sid = v.has("server_id") ? v.get("server_id").getAsString() : "";
            if (sid.isEmpty()) {
                continue;
            }
            out.put(e.getKey().toLowerCase(), names.getOrDefault(sid, sid));
        }
        return out;
    }

    // ── server_id → 이름 (servers.json, 1회 캐시, 실패 시 raw id 폴백) ──────────
    private static Map<String, String> serverNames() {
        Map<String, String> m = serverNames;
        if (m != null) {
            return m;
        }
        m = new HashMap<>();
        try {
            HttpResponse<String> r = HTTP.send(HttpRequest.newBuilder()
                    .uri(URI.create(CONTENT + "/servers.json")).timeout(Duration.ofSeconds(10))
                    .header("User-Agent", UA).GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() == 200) {
                JsonObject o = JsonParser.parseString(r.body()).getAsJsonObject();
                JsonArray arr = o.has("servers") ? o.getAsJsonArray("servers") : new JsonArray();
                for (JsonElement el : arr) {
                    JsonObject s = el.getAsJsonObject();
                    if (s.has("id") && s.has("name")) {
                        m.put(s.get("id").getAsString(), s.get("name").getAsString());
                    }
                }
            }
        } catch (Exception ignore) {
            // 실패해도 raw server_id 로 표시된다.
        }
        serverNames = m;
        return m;
    }

    private static String randomHex() {
        byte[] b = new byte[16];
        RNG.nextBytes(b);
        StringBuilder sb = new StringBuilder(32);
        for (byte x : b) {
            sb.append(Character.forDigit((x >> 4) & 0xF, 16)).append(Character.forDigit(x & 0xF, 16));
        }
        return sb.toString();
    }
}
