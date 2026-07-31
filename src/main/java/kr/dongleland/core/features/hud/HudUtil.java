package kr.dongleland.core.features.hud;

import kr.dongleland.core.Config;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** HUD 공통 배치·그리기 — 가장자리 여백·앵커·값 클램프·배경 판. 모든 위젯이 공유한다. */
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

    /** 위젯 배경 판이 내용 바깥으로 나가는 여백(px). */
    public static final int BG_PAD = 3;

    /** 모서리 깎기 단계 — 안쪽으로 들어가는 픽셀 수. 위에서부터 2px, 1px. */
    private static final int[] CORNER = {2, 1};

    /**
     * 모서리를 살짝 깎은 사각형. 픽셀 UI라 진짜 곡선 대신 코너를 계단으로 들여 그린다
     * (바닐라 GUI와 같은 방식). 너무 작으면 그냥 사각형.
     */
    public static void roundedRect(GuiGraphicsExtractor g, int x, int y, int w, int h, int argb) {
        int r = CORNER.length;
        if (w <= 2 * r || h <= 2 * r) {
            g.fill(x, y, x + w, y + h, argb);
            return;
        }
        g.fill(x, y + r, x + w, y + h - r, argb);
        for (int i = 0; i < r; i++) {
            int in = CORNER[i];
            g.fill(x + in, y + i, x + w - in, y + i + 1, argb);
            g.fill(x + in, y + h - 1 - i, x + w - in, y + h - i, argb);
        }
    }

    /** 내용 상자 뒤에 깔리는 반투명 판. bgEnabled 가 꺼져 있으면 아무것도 안 그린다. */
    public static void background(GuiGraphicsExtractor g, Config.Hud.Elem cfg, int x, int y, int w, int h) {
        if (!cfg.bgEnabled || cfg.bgOpacity <= 0.0) {
            return;
        }
        int a = (int) Math.round(Math.max(0.0, Math.min(1.0, cfg.bgOpacity)) * 255.0);
        roundedRect(g, x - BG_PAD, y - BG_PAD, w + 2 * BG_PAD, h + 2 * BG_PAD, (a << 24));
    }
}
