package kr.dongleland.core.features.hud;

/** HUD 공통 배치 계산 — 가장자리 여백·앵커·값 클램프. 타이머 HUD와 정보 HUD가 공유한다. */
public final class HudUtil {

    /** 화면 가장자리 여백(px, gui 스케일 기준). 코너에 딱 붙지 않게. */
    public static final int MARGIN = 6;

    /** HUD 기본 글자 축소 배율(사용자 크기 100% 기준을 조금 작게). */
    public static final float BASE_SCALE = 0.8f;

    private HudUtil() {
    }

    /** x(0..1) → 화면상 좌표. 좌우 MARGIN 만큼 안쪽으로. */
    public static int anchorX(int screenW, int contentW, double x) {
        return MARGIN + (int) Math.round(clamp01(x) * span(screenW, contentW));
    }

    public static int anchorY(int screenH, int contentH, double y) {
        return MARGIN + (int) Math.round(clamp01(y) * span(screenH, contentH));
    }

    /** 이동 가능 범위(양쪽 MARGIN 제외). */
    public static int span(int screen, int content) {
        return Math.max(0, screen - content - 2 * MARGIN);
    }

    public static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    /** 9앵커(가로 3 × 세로 3) 비율값. 위치를 비율로 저장하므로 값 자체가 앵커다. */
    private static final double[] ANCHORS = {0.0, 0.5, 1.0};

    /** 앵커 흡착 거리(px). */
    public static final int SNAP_PX = 8;

    /**
     * 비율 좌표를 가장 가까운 앵커(0·0.5·1)에 흡착한다. 임계값은 <b>화면상 픽셀</b> 기준이라
     * (span = 이동 가능 픽셀 범위) 창 크기가 달라도 흡착 감각이 같다.
     */
    public static double snapToAnchor(double v, int span) {
        if (span > 0) {
            for (double a : ANCHORS) {
                if (Math.abs(v - a) * span <= SNAP_PX) {
                    return a;
                }
            }
        }
        return clamp01(v);
    }

    public static double clampOpacity(double v) {
        return Math.max(0.1, Math.min(1.0, v));
    }

    public static double clampScale(double v) {
        return Math.max(0.5, Math.min(3.0, v));
    }
}
