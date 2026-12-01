package kr.tycoon.client.features.camera;

import kr.tycoon.client.Config;

/**
 * 줌(Z 홀드) 상태. 목표 FOV로 200ms ease 보간하며, 스크롤로 목표 FOV(=배율)를 10~50 사이에서 조절한다.
 * FOV 계산은 게임 렌더 스레드(H4)에서만 호출되므로 락 없이 단순 필드로 둔다.
 * (감도 보정은 SPEC/핸드오프에 따라 Phase 6에서 H6와 함께 구현.)
 */
public final class ZoomController {

    private static final double MIN_FOV = 10.0;
    private static final double MAX_FOV = 50.0;
    private static final double SCROLL_STEP = 2.0;
    private static final long EASE_NANOS = 200_000_000L;

    private static volatile boolean zoomActive = false;
    private static double targetFov = 30.0; // 스크롤로 조절되는 목표 FOV
    private static double factor = 0.0;      // 0..1, 현재 줌 진행도(eased 전 선형값)
    private static long lastNanos = 0L;
    private static boolean initialized = false;

    private ZoomController() {
    }

    public static void setZoomActive(boolean active) {
        if (!initialized) {
            targetFov = clampFov(Config.get().photo.zoomFov);
            initialized = true;
        }
        // 모듈을 끄면 키를 눌러도 확대되지 않는다(해제는 언제나 통과).
        zoomActive = active && Config.get().modules.zoom;
    }

    public static boolean isZoomActive() {
        return zoomActive;
    }

    /** H7: 줌 중 스크롤 = 목표 FOV(배율) 조절, 이벤트 소비(핫바 스크롤 차단). */
    public static boolean onScroll(double yScroll) {
        if (!zoomActive) {
            return false;
        }
        targetFov = clampFov(targetFov - yScroll * SCROLL_STEP); // 위로 스크롤 → 더 확대(FOV↓)
        return true;
    }

    /** H4: Camera.calculateFov 반환값 후처리. 목표 FOV로 200ms ease lerp. */
    public static float modifyFov(float vanillaFov) {
        long now = System.nanoTime();
        if (lastNanos == 0L) {
            lastNanos = now;
        }
        double step = Math.min(1.0, (now - lastNanos) / (double) EASE_NANOS);
        lastNanos = now;

        double target = zoomActive ? 1.0 : 0.0;
        factor = moveToward(factor, target, step);

        if (factor <= 1e-4 && !zoomActive) {
            return vanillaFov; // 완전 해제 상태: 바닐라 그대로
        }
        double eased = smoothstep(factor);
        return (float) (vanillaFov + (clampFov(targetFov) - vanillaFov) * eased);
    }

    private static double moveToward(double from, double to, double maxDelta) {
        double d = to - from;
        if (Math.abs(d) <= maxDelta) {
            return to;
        }
        return from + Math.copySign(maxDelta, d);
    }

    private static double smoothstep(double t) {
        double c = Math.max(0.0, Math.min(1.0, t));
        return c * c * (3.0 - 2.0 * c);
    }

    private static double clampFov(double v) {
        return Math.max(MIN_FOV, Math.min(MAX_FOV, v));
    }
}
