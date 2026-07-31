package kr.dongleland.core.features.visual;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.dongleland.core.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 시각 계산 — 날짜 보존(달 위상)과 구간 밖 무개입이 핵심. */
class CustomTimeControllerTest {

    @AfterEach
    void reset() {
        // 전역 설정을 만졌으니 되돌린다(다른 테스트에 새지 않게).
        Config.get().time.enabled = false;
        CustomTimeController.clearFlag();
    }

    @Test
    void doesNothingOutsideSkyExtract() {
        Config.get().time.enabled = true;
        Config.get().time.mode = 0;
        Config.get().time.fixed = 6000;
        CustomTimeController.clearFlag();
        // 하늘 렌더 구간이 아니면 서버 시간 그대로 — 광원·스폰·농사가 영향받지 않는 근거.
        assertEquals(123_456L, CustomTimeController.clockTime(123_456L));
    }

    @Test
    void doesNothingWhenModuleOff() {
        Config.get().time.enabled = false;
        CustomTimeController.beginTimedRender();
        assertEquals(123_456L, CustomTimeController.clockTime(123_456L));
    }

    @Test
    void keepsDayNumberAndReplacesOnlyTimeOfDay() {
        Config.get().time.enabled = true;
        Config.get().time.mode = 0;
        Config.get().time.fixed = 18000;      // 자정
        CustomTimeController.beginTimedRender();

        long day7 = 7L * CustomTimeController.DAY + 3000L;   // 7일째 아침
        long result = CustomTimeController.clockTime(day7);

        // 날짜는 그대로여야 달 위상이 튀지 않는다.
        assertEquals(7L, result / CustomTimeController.DAY);
        assertEquals(18000L, result % CustomTimeController.DAY);
    }

    @Test
    void realWorldTicksStayInOneDay() {
        int t = CustomTimeController.realWorldTicks();
        assertTrue(t >= 0 && t < CustomTimeController.DAY, "하루 범위를 벗어남: " + t);
    }

    @Test
    void presetIndexMatchesPresetTicks() {
        Config.get().time.fixed = CustomTimeController.PRESET_TICKS[2];   // 일몰
        assertEquals(2, CustomTimeController.presetIndex());
        Config.get().time.fixed = 1234;   // 프리셋에 없는 값
        assertEquals(-1, CustomTimeController.presetIndex());
    }
}
