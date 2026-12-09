package kr.tycoon.client.features;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import org.junit.jupiter.api.Test;

class FeaturesTest {

    /**
     * 순서가 틱·HUD 실행 순서와 허브 카테고리 안 카드 순서를 동시에 정한다.
     * 지켜야 할 것: HUD 는 hud → camera(구도선이 위), 편의 카드는 emote → fishing,
     * 틱은 timer → hud → camera → control (M1 이전 Hooks 순서). 바꿀 거면 이 테스트도 같이.
     */
    @Test
    void order() {
        String[] ids = Arrays.stream(Features.ALL).map(Feature::id).toArray(String[]::new);
        assertArrayEquals(new String[] {
            "calc", "timer", "hud", "whisper", "chat", "camera", "control",
            "emote", "visual", "fishing", "account"}, ids);
    }

    @Test
    void idsUniqueAndLabelsPrebuilt() {
        assertEquals(Features.ALL.length,
            Arrays.stream(Features.ALL).map(Feature::id).distinct().count());
        assertEquals("tick.timer", Features.TICK_LABELS[1]);
        assertEquals("H3.hud", Features.HUD_LABELS[2]);
    }
}
