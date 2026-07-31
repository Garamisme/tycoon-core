package kr.dongleland.core.features.visual;

import kr.dongleland.core.Config;

/**
 * 밝기 조절(추가 밝기). 토글로 켜면 라이트맵 밝기를 사용자 설정 세기로 덮어쓴다 —
 * 실제 적용은 H12 훅({@code Hooks.onLightmapExtract})이 매 프레임 {@code LightmapRenderState.brightness}
 * 를 {@link #targetBrightness()} 로 교체한다. (바닐라 gamma 는 [0,1] 클램프라 우회.)
 */
public final class BrightnessController {
    private static boolean active;

    private BrightnessController() {
    }

    public static boolean isActive() {
        return active;
    }

    /** 토글 키/버튼 눌림 시. */
    public static void toggle() {
        active = !active;
    }

    /** 라이트맵에 적용할 밝기 값. level(-150~+1000) → 1 + level/100 (= -0.5 어둡게 ~ 11 풀브라이트). */
    public static float targetBrightness() {
        return (float) (1.0 + Config.get().brightness.level / 100.0);
    }
}
