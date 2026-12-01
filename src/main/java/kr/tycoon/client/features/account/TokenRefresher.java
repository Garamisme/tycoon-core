package kr.tycoon.client.features.account;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.YggdrasilAuthenticationService;
import java.io.InputStream;
import java.net.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import kr.tycoon.client.CoreLog;
import net.minecraft.client.Minecraft;

/**
 * 장시간 실행용 액세스 토큰 갱신 (H28·H29).
 *
 * <p>게임은 런처가 실행 때 준 토큰(24시간)을 끝까지 쓴다. 그 토큰이 죽으면 바닐라의 1시간 주기
 * 프로필 공개키 재발급이 조용히 실패하다가 키가 만료되는 순간 채팅이 막히고, 서버 재접속도 안 된다
 * (재시작만이 해결). 만료 직전에 런처를 창 없이 {@code --mc-token} 으로 불러 새 토큰을 받아,
 * 키 재발급({@link #profileKeyApi})과 서버 접속({@link #accessToken})에만 갈아 끼운다.
 * 바닐라 타이밍은 건드리지 않는다. 토큰은 로그에 남기지 않는다.
 */
public final class TokenRefresher {

    /** 런처는 남은 시간이 300초 미만일 때만 진짜로 갱신한다 → 그보다 짧게 잡아야 새 토큰이 나온다. */
    private static final long MARGIN_SEC = 240;
    private static final long CHECK_MS = 60_000L;
    private static final long RETRY_MS = 5 * 60_000L;
    private static final Pattern EXP = Pattern.compile("\"exp\"\\s*:\\s*(\\d+)");

    private static volatile String token;        // null = 아직 갱신 안 함 → 바닐라 값 그대로
    private static volatile UserApiService api;
    private static volatile long expiresAt = -1;  // epoch 초. -1 = 아직 모름, 0 = 알 수 없는 토큰
    private static volatile long nextCheckMs;
    private static volatile boolean running;

    private TokenRefresher() {
    }

    /** H2 에서 매 틱. 1분에 한 번만 실제로 본다. */
    public static void tick(Minecraft mc) {
        long now = System.currentTimeMillis();
        if (running || now < nextCheckMs) {
            return;
        }
        nextCheckMs = now + CHECK_MS;
        String exe = System.getProperty("tycoon.launcherExe");
        if (exe == null) {
            return; // 런처 밖에서 실행됨 — 받을 곳이 없다
        }
        if (expiresAt < 0) {
            expiresAt = jwtExp(mc.getUser().getAccessToken());
        }
        if (expiresAt == 0 || now / 1000 < expiresAt - MARGIN_SEC) {
            return;
        }
        running = true;
        UUID id = mc.getUser().getProfileId();
        Thread t = new Thread(() -> refresh(exe, id), "tycoon-token");
        t.setDaemon(true);
        t.start();
    }

    private static void refresh(String exe, UUID id) {
        try {
            List<String> cmd = new ArrayList<>();
            cmd.add(exe);
            String script = System.getProperty("tycoon.launcherScript");
            if (script != null) {
                cmd.add(script);
            }
            cmd.add("--mc-token");
            cmd.add(id.toString());
            Process p = new ProcessBuilder(cmd)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
                .start();
            if (!p.waitFor(120, TimeUnit.SECONDS)) { // 출력은 한 줄이라 파이프가 찰 일은 없다
                p.destroyForcibly();
                fail("launcher timed out");
                return;
            }
            String out;
            try (InputStream in = p.getInputStream()) {
                out = new String(in.readAllBytes(), StandardCharsets.US_ASCII).trim();
            }
            long exp = jwtExp(out);
            if (p.exitValue() != 0 || exp <= expiresAt) {
                fail("launcher exit=" + p.exitValue() + (exp <= expiresAt ? " (no newer token)" : ""));
                return;
            }
            api = new YggdrasilAuthenticationService(Proxy.NO_PROXY).createUserApiService(out);
            token = out;
            expiresAt = exp;
            CoreLog.info("access token refreshed, valid for "
                + (exp - System.currentTimeMillis() / 1000) / 3600 + "h");
        } catch (Throwable t) {
            CoreLog.error("access token refresh failed", t);
            nextCheckMs = System.currentTimeMillis() + RETRY_MS;
        } finally {
            running = false;
        }
    }

    private static void fail(String why) {
        CoreLog.error("access token refresh failed: " + why, null);
        nextCheckMs = System.currentTimeMillis() + RETRY_MS;
    }

    /** H29 — {@code User.getAccessToken} RETURN. */
    public static String accessToken(String original) {
        String t = token;
        return t != null ? t : original;
    }

    /** H28 — {@code AccountProfileKeyPairManager.fetchProfileKeyPair} 의 인자. */
    public static UserApiService profileKeyApi(UserApiService original) {
        UserApiService a = api;
        return a != null ? a : original;
    }

    /** MC 액세스 토큰(JWT)의 exp(epoch 초). 읽을 수 없으면 0. */
    static long jwtExp(String jwt) {
        if (jwt == null) {
            return 0;
        }
        String[] parts = jwt.trim().split("\\.");
        if (parts.length < 2) {
            return 0;
        }
        try {
            Matcher m = EXP.matcher(new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8));
            return m.find() ? Long.parseLong(m.group(1)) : 0;
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }
}
