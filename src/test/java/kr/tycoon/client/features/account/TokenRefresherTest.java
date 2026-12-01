package kr.tycoon.client.features.account;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import org.junit.jupiter.api.Test;

/** 토큰 만료 시각 판독 — 이게 틀리면 갱신을 아예 안 하거나 1분마다 런처를 띄운다. */
class TokenRefresherTest {

    private static String jwt(String payload) {
        Base64.Encoder e = Base64.getUrlEncoder().withoutPadding();
        return e.encodeToString("{\"alg\":\"HS256\"}".getBytes(StandardCharsets.UTF_8)) + "."
            + e.encodeToString(payload.getBytes(StandardCharsets.UTF_8)) + ".sig";
    }

    @Test
    void readsExpFromJwt() {
        assertEquals(1760000000L, TokenRefresher.jwtExp(jwt("{\"xuid\":\"1\",\"exp\":1760000000,\"iat\":1}")));
    }

    @Test
    void unreadableTokensAreZero() {
        assertEquals(0, TokenRefresher.jwtExp(null));
        assertEquals(0, TokenRefresher.jwtExp("0"));            // 오프라인/개발 실행 토큰
        assertEquals(0, TokenRefresher.jwtExp("a.%%%.b"));      // 깨진 base64
        assertEquals(0, TokenRefresher.jwtExp(jwt("{\"iat\":1}")));
    }
}
