package kr.dongleland.core.features.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 배치 계산 — 앵커 흡착과 비율↔픽셀 환산. HUD 위치가 창 크기에 안 흔들리는지의 근거. */
class HudUtilTest {

    @Test
    void snapsToNearestAnchorWithinThreshold() {
        int span = 400;   // 1.0 비율 = 400px
        // 8px 이내면 흡착
        assertEquals(0.0, HudUtil.snapToAnchor(0.01, span), 1e-9);   // 4px
        assertEquals(0.5, HudUtil.snapToAnchor(0.49, span), 1e-9);   // 4px
        assertEquals(1.0, HudUtil.snapToAnchor(0.99, span), 1e-9);
        // 임계값 밖이면 그대로
        assertEquals(0.3, HudUtil.snapToAnchor(0.3, span), 1e-9);
    }

    @Test
    void snapThresholdIsInPixelsNotFraction() {
        // 좁은 화면(span 40)에서 0.1 은 4px → 흡착. 넓은 화면(span 4000)에서 0.1 은 400px → 유지.
        assertEquals(0.0, HudUtil.snapToAnchor(0.1, 40), 1e-9);
        assertEquals(0.1, HudUtil.snapToAnchor(0.1, 4000), 1e-9);
    }

    @Test
    void anchorKeepsCornersAtCornersAcrossResolutions() {
        int contentW = 60;
        // x=1(우측 앵커)은 어떤 창 크기에서도 오른쪽 여백에 붙는다.
        assertEquals(854 - contentW - HudUtil.MARGIN, HudUtil.anchorX(854, contentW, 1.0));
        assertEquals(1920 - contentW - HudUtil.MARGIN, HudUtil.anchorX(1920, contentW, 1.0));
        // x=0(좌측 앵커)은 항상 왼쪽 여백.
        assertEquals(HudUtil.MARGIN, HudUtil.anchorX(854, contentW, 0.0));
        assertEquals(HudUtil.MARGIN, HudUtil.anchorX(1920, contentW, 0.0));
    }

    @Test
    void contentWiderThanScreenStaysOnScreen() {
        // 내용이 화면보다 크면 이동 범위가 0 → 항상 여백 위치(화면 밖으로 밀리지 않는다).
        assertEquals(0, HudUtil.span(100, 200));
        assertEquals(HudUtil.MARGIN, HudUtil.anchorX(100, 200, 1.0));
    }
}
