package kr.dongleland.core.features.visual;

import java.lang.reflect.Method;
import kr.dongleland.core.CoreLog;

/**
 * 셰이더팩(Iris)이 지금 켜져 있는지. Iris 공개 API(v0)를 <b>리플렉션</b>으로만 만진다 —
 * Iris 없이도 컴파일·기동돼야 하고(바닐라 프로필), 없으면 그냥 false 다.
 */
public final class ShaderState {

    private static Method getInstance;
    private static Method isInUse;
    private static boolean resolved;
    private static boolean irisPresent;

    private ShaderState() {
    }

    /** 셰이더팩이 적용된 상태인가. Iris 미설치·API 변경 시 false. */
    public static boolean shaderPackInUse() {
        try {
            if (!resolve()) {
                return false;
            }
            Object api = getInstance.invoke(null);
            return api != null && (Boolean) isInUse.invoke(api);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Iris 가 설치돼 있는가(팩 적용 여부와 별개). */
    public static boolean irisPresent() {
        resolve();
        return irisPresent;
    }

    private static synchronized boolean resolve() {
        if (resolved) {
            return isInUse != null;
        }
        resolved = true;
        try {
            // 우리 클래스는 Knot 이 로드하므로(KnotExposure) 같은 로더에서 Iris 가 보인다.
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi",
                false, ShaderState.class.getClassLoader());
            getInstance = api.getMethod("getInstance");
            isInUse = api.getMethod("isShaderPackInUse");
            irisPresent = true;
            CoreLog.info("Iris detected — shader-aware brightness enabled");
        } catch (Throwable t) {
            CoreLog.info("Iris not present (vanilla lightmap path only)");
        }
        return isInUse != null;
    }
}
