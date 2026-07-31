package kr.dongleland.core;

import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/**
 * 우리 jar의 모든 클래스를 시작 시(첫 클라 틱) 한 번에 로딩한다. Fabric(Knot)은 클래스를 <b>지연
 * 로딩</b>하는데(처음 필요할 때 jar에서 읽음), 그 사이 jar 파일이 교체/수정되면 아직 안 읽은 클래스가
 * {@code ZipException: invalid LOC header} 로 로드 실패한다(예: 설정 화면을 뒤늦게 열 때).
 * 여기서 전부 미리 정의해 두면 이후 jar가 바뀌어도 지연 읽기가 없어 안전하다.
 *
 * <p>초기화(static init)는 하지 않는다({@code initialize=false}) — 바이트만 JVM에 읽어들이면
 * 충분하고, 이른 시점의 부작용/링크 오류를 피한다. 개별 클래스 실패는 무시(원래대로 지연 로딩 폴백).
 */
final class ClassPreloader {

    private static volatile boolean done = false;

    private ClassPreloader() {
    }

    static void ensurePreloaded() {
        if (done) {
            return;
        }
        done = true;
        try {
            ClassLoader loader = ClassPreloader.class.getClassLoader();
            URL loc = ClassPreloader.class.getProtectionDomain().getCodeSource().getLocation();
            if (loc == null) {
                return;
            }
            Path jar = Path.of(loc.toURI());
            if (!Files.isRegularFile(jar)) {
                return; // 디렉터리(개발 클래스패스)면 지연 로딩 위험이 없음 → 스킵
            }
            int ok = 0;
            int skipped = 0;
            try (JarFile jf = new JarFile(jar.toFile())) {
                Enumeration<JarEntry> entries = jf.entries();
                while (entries.hasMoreElements()) {
                    String name = entries.nextElement().getName();
                    if (!name.startsWith("kr/dongleland/") || !name.endsWith(".class")) {
                        continue;
                    }
                    if (name.endsWith("module-info.class") || name.endsWith("package-info.class")) {
                        continue;
                    }
                    String className = name.substring(0, name.length() - 6).replace('/', '.');
                    try {
                        Class.forName(className, false, loader);
                        ok++;
                    } catch (Throwable t) {
                        skipped++; // 지금 못 읽으면 원래대로 지연 로딩 (최선 노력)
                    }
                }
            }
            CoreLog.info("class preload complete: " + ok + " loaded, " + skipped + " skipped");
        } catch (Throwable t) {
            CoreLog.error("class preload failed (falling back to lazy loading)", t);
        }
    }
}
