package kr.dongleland.core.agent;

import java.nio.file.Path;
import kr.dongleland.core.CoreLog;

/**
 * Fabric 로더 환경 대응. -javaagent 로 붙은 우리 jar 는 시스템('app') 클래스로더에 있어,
 * Knot 로 로드된 게임 클래스가 삽입된 {@code Hooks} 호출을 실행할 때 클래스로더 제약 위반이
 * 난다(app 사본과 knot 사본의 net.minecraft 가 다름). 이를 해결하려고 <b>우리 jar 를 Knot
 * 클래스패스에 추가</b>해 Knot 이 우리 클래스를 직접 로드하도록 한다.
 *
 * <p>{@code FabricLauncherBase.getLauncher().addToClassPath(jar)} — Fabric 공식 API.
 * 모드 등록(mods 폴더/fabric.mod.json)이 아니므로 <b>모드 목록에는 노출되지 않는다.</b>
 * Fabric 이 없는(바닐라) 환경에서는 아무 것도 하지 않는다.
 */
final class KnotExposure {

    private static volatile boolean done = false;

    private KnotExposure() {
    }

    static void ensureExposed(ClassLoader loader) {
        if (done || loader == null) {
            return;
        }
        if (!loader.getClass().getName().toLowerCase().contains("knot")) {
            return; // 바닐라(로더 없음) — 시스템 클래스패스로 이미 동작
        }
        done = true; // 1회만 시도 (성공/실패 무관, 폭주 방지)
        try {
            Path jar = Path.of(KnotExposure.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
            Class<?> base = Class.forName(
                "net.fabricmc.loader.impl.launch.FabricLauncherBase", false, loader);
            Object launcher = base.getMethod("getLauncher").invoke(null);
            launcher.getClass()
                .getMethod("addToClassPath", Path.class, String[].class)
                .invoke(launcher, jar, new String[0]);
            CoreLog.info("exposed core jar to Knot classpath: " + jar);
        } catch (Throwable t) {
            CoreLog.error("failed to expose core jar to Knot (Fabric)", t);
        }
    }
}
