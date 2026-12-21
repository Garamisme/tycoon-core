package kr.tycoon.client.features.social;

import kr.tycoon.client.I18n;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.features.social.SocialData.Friend;
import kr.tycoon.client.features.social.SocialData.Snapshot;
import kr.tycoon.client.features.social.SocialData.State;
import net.minecraft.client.Minecraft;

/**
 * 마인크래프트 공식 친구 API 클라이언트(계정 레벨 REST, 게임 버전 무관).
 * 인게임 액세스 토큰(Minecraft.getUser().getAccessToken())으로 직접 호출한다 —
 * 런처 social.py 와 같은 계약(GET/PUT /friends, GET/POST /player/attributes).
 *
 * <p>모든 HTTP 는 데몬 스레드에서 돈다. 마인크래프트 상태는 절대 백그라운드에서 건드리지
 * 않고, 결과는 {@link SocialData} 의 volatile 스냅샷으로만 넘긴다(렌더는 읽기만).
 */
public final class SocialClient {

    private static final String BASE = "https://api.minecraftservices.com";
    // Mojang API 는 Cloudflare 뒤라 기본 Java UA(Java-http-client/…) 요청을 막아 401 로
    // 응답한다 → 실제 UA 를 반드시 넣는다(런처 social.py·PresenceClient 와 동일 방침).
    private static final String UA = "MinecraftClient-Social/1.0";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();
    private static final ExecutorService POOL = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "core-social");
        t.setDaemon(true);
        return t;
    });

    private SocialClient() {
    }

    private static String token() {
        try {
            return Minecraft.getInstance().getUser().getAccessToken();
        } catch (Exception e) {
            return null;
        }
    }

    // ── 공개 API (전부 비동기, 결과는 data 로) ────────────────────────────────
    public static void loadAll(SocialData data) {
        String token = token();
        // 진단(#12): 실토큰(긴 JWT, 점 2개)인지 dev/오프라인 더미(짧고 점 0개)인지 구분.
        // 토큰 값 자체는 절대 남기지 않는다(길이·점 개수만).
        CoreLog.info("social loadAll: token " + (token == null ? "NULL"
                : ("len=" + token.length() + " dots=" + token.chars().filter(c -> c == '.').count())));
        data.set(Snapshot.empty(State.LOADING, ""));
        if (token == null || token.isEmpty()) {
            data.set(Snapshot.empty(State.ERROR, I18n.tr("로그인 정보를 찾을 수 없어요.")));
            return;
        }
        POOL.submit(() -> {
            try {
                Snapshot base = parseFriends(getJson(token, "/friends"));
                boolean fe = false;
                boolean ai = false;
                boolean pk = false;
                try {
                    JsonObject at = getJson(token, "/player/attributes");
                    JsonObject fp = obj(at, "friendsPreferences");
                    if (fp != null) {
                        fe = "ENABLED".equals(str(fp, "friends"));
                        ai = "ENABLED".equals(str(fp, "acceptInvites"));
                        pk = true;
                    }
                } catch (Exception ignore) {
                    // 친구 설정 조회 실패는 치명적이지 않다 — 목록만 보여준다.
                }
                data.set(new Snapshot(State.OK, base.friends, base.incoming, base.outgoing,
                        fe, ai, pk, ""));
            } catch (SocialException e) {
                data.set(Snapshot.empty(State.ERROR, e.getMessage()));
            } catch (Exception e) {
                data.set(Snapshot.empty(State.ERROR, I18n.tr("친구 정보를 불러오지 못했어요.")));
            }
        });
    }

    public static void sendRequest(SocialData data, String name) {
        JsonObject body = new JsonObject();
        body.addProperty("updateType", "ADD");
        body.addProperty("name", name);
        action(data, "PUT", "/friends", body, I18n.tr("친구 요청을 보냈어요"));
    }

    public static void accept(SocialData data, String profileId) {
        JsonObject body = new JsonObject();
        body.addProperty("updateType", "ADD");
        body.addProperty("profileId", profileId);
        action(data, "PUT", "/friends", body, I18n.tr("친구가 됐어요!"));
    }

    public static void remove(SocialData data, String profileId) {
        JsonObject body = new JsonObject();
        body.addProperty("updateType", "REMOVE");
        body.addProperty("profileId", profileId);
        action(data, "PUT", "/friends", body, null);
    }

    public static void enableFriends(SocialData data) {
        JsonObject fp = new JsonObject();
        fp.addProperty("friends", "ENABLED");
        fp.addProperty("acceptInvites", "ENABLED");
        JsonObject body = new JsonObject();
        body.add("friendsPreferences", fp);
        String token = token();
        if (token == null || token.isEmpty()) {
            return;
        }
        data.setBusy(true);
        POOL.submit(() -> {
            try {
                request(token, "POST", "/player/attributes", body);
                data.setToast(I18n.tr("친구 기능을 켰어요"));
                data.setBusy(false);
                loadAll(data);   // 갱신된 설정으로 다시 로드
            } catch (SocialException e) {
                data.setToast(e.getMessage());
                data.setBusy(false);
            } catch (Exception e) {
                data.setToast(I18n.tr("친구 기능을 켜지 못했어요."));
                data.setBusy(false);
            }
        });
    }

    /** /friends 를 바꾸는 액션(요청/수락/삭제) 공용 — 응답은 갱신된 목록이다. */
    private static void action(SocialData data, String method, String path,
                              JsonObject body, String okToast) {
        String token = token();
        if (token == null || token.isEmpty()) {
            data.setToast(I18n.tr("로그인 정보를 찾을 수 없어요."));
            return;
        }
        data.setBusy(true);
        POOL.submit(() -> {
            try {
                JsonObject res = request(token, method, path, body);
                Snapshot cur = data.get();
                Snapshot base = parseFriends(res);
                data.set(new Snapshot(State.OK, base.friends, base.incoming, base.outgoing,
                        cur.friendsEnabled, cur.acceptInvites, cur.prefsKnown, ""));
                if (okToast != null) {
                    data.setToast(okToast);
                }
                data.setBusy(false);
            } catch (SocialException e) {
                data.setToast(e.getMessage());
                data.setBusy(false);
            } catch (Exception e) {
                data.setToast(I18n.tr("요청에 실패했어요."));
                data.setBusy(false);
            }
        });
    }

    // ── HTTP ──────────────────────────────────────────────────────────────────
    private static JsonObject getJson(String token, String path) throws Exception {
        return request(token, "GET", path, null);
    }

    private static JsonObject request(String token, String method, String path, JsonObject body)
            throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder()
                .uri(URI.create(BASE + path))
                .timeout(Duration.ofSeconds(15))
                .header("Authorization", "Bearer " + token)
                .header("User-Agent", UA)
                .header("Accept", "application/json");
        if (body != null) {
            b.header("Content-Type", "application/json");
            b.method(method, HttpRequest.BodyPublishers.ofString(body.toString()));
        } else {
            b.method(method, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofString());
        int sc = r.statusCode();
        if (sc == 200 || sc == 204) {
            String s = r.body();
            if (s == null || s.isBlank()) {
                return new JsonObject();
            }
            JsonElement el = JsonParser.parseString(s);
            return el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
        }
        // 진단(#12): 실패 시 실제 상태코드·응답 본문(축약)을 남긴다 — 401 사유 확인용.
        String respBody = r.body() == null ? "" : r.body();
        CoreLog.info("social " + method + " " + path + " -> HTTP " + sc
                + " body=" + respBody.substring(0, Math.min(300, respBody.length())));
        throw new SocialException(explain(sc, respBody));
    }

    // ── 파싱 ────────────────────────────────────────────────────────────────
    private static Snapshot parseFriends(JsonObject o) {
        return new Snapshot(State.OK, people(o, "friends"), people(o, "incomingRequests"),
                people(o, "outgoingRequests"), false, false, false, "");
    }

    private static List<Friend> people(JsonObject o, String key) {
        List<Friend> out = new ArrayList<>();
        JsonArray arr = o != null && o.has(key) && o.get(key).isJsonArray()
                ? o.getAsJsonArray(key) : null;
        if (arr == null) {
            return out;
        }
        for (JsonElement e : arr) {
            if (!e.isJsonObject()) {
                continue;
            }
            JsonObject p = e.getAsJsonObject();
            String pid = str(p, "profileId");
            if (pid != null && !pid.isEmpty()) {
                String name = str(p, "name");
                out.add(new Friend(pid, name == null ? "" : name));
            }
        }
        return out;
    }

    private static String explain(int status, String body) {
        // Mojang 응답 본문에서 정확한 사유를 뽑는다(있으면).
        try {
            JsonObject o = JsonParser.parseString(body).getAsJsonObject();
            JsonObject details = obj(o, "details");
            String st = details != null ? str(details, "status") : null;
            if ("INVITE_REJECTED".equals(st)) {
                return I18n.tr("상대가 친구 기능을 켜지 않았거나 초대를 받지 않도록 설정했어요.");
            }
        } catch (Exception ignore) {
            // 본문이 JSON 이 아니면 상태코드 기본 안내로.
        }
        return switch (status) {
            case 400 -> I18n.tr("이름 또는 프로필이 존재하지 않아요.");
            case 401 -> I18n.tr("로그인이 만료됐어요. 게임을 재시작해 주세요.");
            case 403 -> I18n.tr("이 계정으로는 친구 기능을 사용할 수 없어요.");
            case 429 -> I18n.tr("요청이 너무 잦아요. 잠시 후 다시 시도해 주세요.");
            default -> I18n.tr("친구 서비스 오류 (HTTP %s)", status);
        };
    }

    private static JsonObject obj(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonObject() ? o.getAsJsonObject(key) : null;
    }

    private static String str(JsonObject o, String key) {
        return o != null && o.has(key) && o.get(key).isJsonPrimitive() ? o.get(key).getAsString() : null;
    }

    private static final class SocialException extends Exception {
        SocialException(String msg) {
            super(msg);
        }
    }
}
