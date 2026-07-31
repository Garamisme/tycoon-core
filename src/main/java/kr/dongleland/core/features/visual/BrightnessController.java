package kr.dongleland.core.features.visual;

import kr.dongleland.core.Config;
import kr.dongleland.core.CoreLog;
import net.minecraft.client.Minecraft;

/**
 * 밝기 조절(추가 밝기).
 *
 * <p><b>바닐라 경로</b>: H12({@code Hooks.onLightmapExtract})가 매 프레임
 * {@code LightmapRenderState.brightness} 를 {@link #targetBrightness()} 로 덮어쓴다.
 * (바닐라 gamma 는 [0,1] 클램프라 우회한 것.)
 *
 * <p><b>셰이더팩 경로</b>: 셰이더팩은 조명을 자체 계산하는 경우가 많아 라이트맵 덮어쓰기가
 * 화면에 안 나타난다 — 팩마다 다르므로 "어떤 팩은 되고 어떤 팩은 안 된다"로 보인다.
 * 셰이더팩이 적용 중일 때는 팩이 실제로 읽는 값인 <b>gamma(=screenBrightness 유니폼)</b>도
 * 함께 올리고, 끌 때 원래 값으로 되돌린다. gamma 는 바닐라가 [0,1]로 제한하므로
 * 셰이더 상태에서의 밝기 폭은 바닐라 경로보다 좁다.
 */
public final class BrightnessController {

    private static boolean active;
    /** 셰이더 경로에서 gamma 를 건드리기 전 사용자 값. null = 건드린 적 없음. */
    private static Double savedGamma;

    private BrightnessController() {
    }

    public static boolean isActive() {
        return active;
    }

    /** 토글 키/버튼 눌림 시. */
    public static void toggle() {
        active = !active;
        boolean shaders = ShaderState.shaderPackInUse();
        CoreLog.info("brightness toggle: active=" + active + " level=" + Config.get().brightness.level
            + " shaderPack=" + shaders + " iris=" + ShaderState.irisPresent());
        if (active && shaders) {
            applyGamma();
        } else {
            restoreGamma();
        }
    }

    /** 라이트맵에 적용할 밝기 값. level(-150~+1000) → 1 + level/100 (= -0.5 어둡게 ~ 11 풀브라이트). */
    public static float targetBrightness() {
        return (float) (1.0 + Config.get().brightness.level / 100.0);
    }

    /** 셰이더팩이 읽는 유일한 밝기 값. level 을 0~1 범위로 눌러 넣는다. */
    private static void applyGamma() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.options == null) {
                return;
            }
            if (savedGamma == null) {
                savedGamma = mc.options.gamma().get();
            }
            double level = Config.get().brightness.level;
            double t = Math.max(0.0, Math.min(1.0, level / 1000.0));
            mc.options.gamma().set(Math.max(savedGamma, t));
        } catch (Throwable t) {
            CoreLog.error("gamma apply failed", t);
        }
    }

    /** 우리가 올린 gamma 를 사용자 값으로 되돌린다(꺼질 때마다). */
    private static void restoreGamma() {
        try {
            if (savedGamma == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.options != null) {
                mc.options.gamma().set(savedGamma);
            }
        } catch (Throwable t) {
            CoreLog.error("gamma restore failed", t);
        } finally {
            savedGamma = null;
        }
    }
}
