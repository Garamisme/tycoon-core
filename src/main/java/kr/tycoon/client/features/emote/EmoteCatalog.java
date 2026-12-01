package kr.tycoon.client.features.emote;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import kr.tycoon.client.CoreLog;

/**
 * 이모트 카탈로그 — content.tycoonclient.com/cosmetics.json + 각 애니 파일.
 *
 * <p>첫 요청 때 데몬 스레드에서 한 번 받는다. 애니 파일은 카탈로그의 sha256 과 맞아야 쓴다(규약 3: 자동으로
 * 받는 파일은 해시 검증). 실패는 조용히 — 이모트만 안 되고 게임은 그대로("바닐라가 이긴다").
 * ponytail: 게임을 켜 둔 동안 카탈로그가 바뀌어도 다시 받지 않는다. 새 이모트는 재시작 후. 필요하면 TTL 추가.
 */
public final class EmoteCatalog {

    private static final String CONTENT = "https://content.tycoonclient.com";
    // Cloudflare 는 UA 없는 요청을 막을 수 있다 — 우리 도메인 요청엔 반드시 UA.
    private static final String UA = "MinecraftClient-Emote/1.0";
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10)).build();

    public record Entry(String id, String name, EmoteAnim anim) {
    }

    private static volatile Map<String, Entry> entries = Map.of();
    private static volatile boolean requested;

    private EmoteCatalog() {
    }

    /** 아직 안 받았으면 백그라운드로 받기 시작한다. 여러 번 불러도 한 번만. */
    public static void ensureLoaded() {
        if (requested) {
            return;
        }
        requested = true;
        Thread t = new Thread(EmoteCatalog::load, "core-emote-catalog");
        t.setDaemon(true);
        t.start();
    }

    /** 카탈로그 순서대로의 이모트들(아직 못 받았으면 빈 목록). */
    public static List<Entry> all() {
        return List.copyOf(entries.values());
    }

    public static Entry get(String id) {
        return entries.get(id);
    }

    private static void load() {
        try {
            JsonObject cat = JsonParser.parseString(fetch("/cosmetics.json")).getAsJsonObject();
            Map<String, Entry> out = new LinkedHashMap<>();
            for (JsonElement el : cat.getAsJsonArray("items")) {
                JsonObject it = el.getAsJsonObject();
                String id = it.get("id").getAsString();
                if (!"emote".equals(it.get("type").getAsString())) {
                    continue;
                }
                try {
                    byte[] body = fetchBytes("/" + it.get("anim").getAsString());
                    String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
                    if (!digest.equals(it.get("sha256").getAsString())) {
                        CoreLog.info("emote " + id + ": sha256 불일치 — 건너뜀");
                        continue;
                    }
                    out.put(id, new Entry(id, it.get("name").getAsString(),
                            EmoteAnim.parse(new String(body, StandardCharsets.UTF_8))));
                } catch (Exception e) {
                    CoreLog.info("emote " + id + " 불러오기 실패: " + e);
                }
            }
            entries = out;
            CoreLog.info("emote catalog: " + out.size() + "개 " + out.keySet());
        } catch (Exception e) {
            requested = false;   // 다음에 다시 시도
            CoreLog.info("emote catalog 불러오기 실패: " + e);
        }
    }

    private static String fetch(String path) throws Exception {
        return new String(fetchBytes(path), StandardCharsets.UTF_8);
    }

    private static byte[] fetchBytes(String path) throws Exception {
        HttpResponse<byte[]> r = HTTP.send(HttpRequest.newBuilder()
                .uri(URI.create(CONTENT + path)).timeout(Duration.ofSeconds(15))
                .header("User-Agent", UA).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        if (r.statusCode() != 200) {
            throw new IllegalStateException(path + " " + r.statusCode());
        }
        return r.body();
    }
}
