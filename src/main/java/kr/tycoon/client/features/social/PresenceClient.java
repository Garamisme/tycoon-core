package kr.tycoon.client.features.social;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import kr.tycoon.client.features.social.SocialData.Friend;
import net.minecraft.client.Minecraft;

/**
 * 프레즌스("어느 서버 접속 중") 조회 — 우리 백엔드(api.tycoonclient.com, Workers+D1).
 *
 * <p>신원 증명은 <b>Mojang 서명 플레이어 인증서</b>: 인게임 토큰으로 Mojang 에서 인증서를
 * 받아 공개키·Mojang 서명·개인키 서명만 우리 /auth 에 보내면(MS/MC 토큰은 우리 서버로 안 감)
 * 서버가 Mojang 공개키로 검증하고 세션 토큰을 발급한다(런처 presence.py 와 같은 기법).
 *
 * <p>이 클라이언트는 <b>소비자</b>다 — 자기 상태를 게시하는 건 런처 몫이고, 여기서는
 * 친구들의 상태를 조회만 한다. 모든 HTTP 는 데몬 스레드, 결과는 {@link SocialData} 로.
 */
public final class PresenceClient {

    private static final String API = "https://api.tycoonclient.com";
    private static final String CONTENT = "https://content.tycoonclient.com";
    private static final String CERTS = "https://api.minecraftservices.com/player/certificates";
    // Cloudflare 는 UA 없는 요청을 막을 수 있으므로 우리 도메인 요청엔 반드시 UA 를 넣는다.
    private static final String UA = "MinecraftClient-Presence/1.0";

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "core-presence");
        t.setDaemon(true);
        return t;
    });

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

    /**
     * 우리 백엔드 세션 토큰(이모트 등 다른 기능도 같이 쓴다). <b>블로킹</b> — 렌더 스레드에서 부르지 말 것.
     * 캐시가 살아 있으면 HTTP 없이 바로 돌려준다. 실패하면 null.
     */
    public static String sessionToken() {
        try {
            var user = Minecraft.getInstance().getUser();
            String access = user.getAccessToken();
            if (access == null || access.isEmpty()) {
                return null;
            }
            return ensureAuth(access, user.getProfileId().toString().replace("-", "").toLowerCase(), user.getName());
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 우리 서버에 인증해도 되는가. 런처가 만 14세 이상이라고 답한 사람만 {@code -Dtycoon.social=true} 로 띄운다.
     * 값이 없으면(예전 런처·개발 실행) 막는다 — UUID·닉네임이 동의 없이 나가지 않게.
     */
    public static boolean allowed() {
        return Boolean.getBoolean("tycoon.social");
    }

    /** 서버가 401 을 돌려줬을 때 — 다음 {@link #sessionToken()} 이 새로 인증한다. */
    public static void invalidateToken() {
        token = null;
    }

    // ── 인증서 인증 ───────────────────────────────────────────────────────────
    // Mojang /player/certificates 로 받은 인증서(Mojang 서명 공개키)와, 그 개인키로 서명한
    // "tycoon-auth\n{uuid}\n{ts}" 를 /auth 에 보낸다. 액세스 토큰은 Mojang 에만 간다.
    // (hasJoined 방식은 못 쓴다: 우리 워커 IP 가 Mojang 에서 막힌다.)
    private static String ensureAuth(String access, String uuidNoDash, String name) throws Exception {
        if (!allowed()) {
            return null;
        }
        String t = token;
        if (t != null && System.currentTimeMillis() < tokenExpMs - 60_000) {
            return t;
        }

        HttpResponse<String> cr = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(CERTS)).timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + access).header("User-Agent", UA)
                .POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
        if (cr.statusCode() != 200) {
            return null;
        }
        JsonObject c = JsonParser.parseString(cr.body()).getAsJsonObject();
        JsonObject kp = c.getAsJsonObject("keyPair");
        // Mojang 은 PKCS#8 본문에 "RSA PRIVATE KEY" 머리를 붙여 준다 → 머리를 버리고 본문만 디코드.
        PrivateKey priv = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(pemBody(kp.get("privateKey").getAsString())));
        byte[] spki = pemBody(kp.get("publicKey").getAsString());
        long ts = System.currentTimeMillis();
        Signature sig = Signature.getInstance("SHA256withRSA");
        sig.initSign(priv);
        sig.update(("tycoon-auth\n" + uuidNoDash + "\n" + ts).getBytes(StandardCharsets.UTF_8));

        JsonObject authBody = new JsonObject();
        authBody.addProperty("uuid", uuidNoDash);
        authBody.addProperty("name", name);
        authBody.addProperty("public_key", Base64.getEncoder().encodeToString(spki));
        authBody.addProperty("key_expires_at", Instant.parse(c.get("expiresAt").getAsString()).toEpochMilli());
        authBody.addProperty("mojang_sig", c.get("publicKeySignatureV2").getAsString());
        authBody.addProperty("ts", ts);
        authBody.addProperty("sig", Base64.getEncoder().encodeToString(sig.sign()));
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

    private static byte[] pemBody(String pem) {
        return Base64.getMimeDecoder().decode(pem.replaceAll("-----[^-]+-----", ""));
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

    private static Map<String, SocialData.Presence> parsePresence(JsonObject res) {
        Map<String, SocialData.Presence> out = new HashMap<>();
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
            String st = v.has("status") ? v.get("status").getAsString() : "online";
            out.put(e.getKey().toLowerCase(), new SocialData.Presence(names.getOrDefault(sid, sid),
                st.equals("away") ? "away" : "online"));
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
}
