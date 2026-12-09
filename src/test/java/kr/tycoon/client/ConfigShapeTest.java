package kr.tycoon.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.GsonBuilder;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/**
 * {@code mod_config.json} 의 모양(키 이름·순서·기본값)을 잠근다. 섹션 클래스를 다른 패키지로
 * 옮기거나 이름을 바꿔도 이 파일이 그대로여야 사용자 설정이 기본값으로 초기화되지 않는다.
 *
 * <p>기본값을 <b>일부러</b> 바꿨다면 {@code config-defaults.json} 도 같이 고쳐라.
 * 키를 지우거나 이름을 바꿨다면 먼저 {@link Config#migrate()} 에 옮기는 규칙이 있어야 한다.
 */
class ConfigShapeTest {

    @Test
    void defaultsMatchGoldenFile() throws Exception {
        String golden;
        try (InputStream in = getClass().getResourceAsStream("/config-defaults.json")) {
            golden = new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "").strip();
        }
        String actual = new GsonBuilder().setPrettyPrinting().create().toJson(new Config()).strip();
        assertEquals(golden, actual);
    }
}
