package kr.dongleland.core;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/**
 * 모드 전용 로그. 게임 로그와 분리된 파일({@code <base>/dongleland-core.log})에 쓰고
 * stdout에도 접두어와 함께 미러링한다. 로깅 자체가 실패해도 조용히 삼킨다.
 *
 * <p>base 디렉터리: 시스템 프로퍼티 {@code dongleland.dir} → {@code ./run}(있으면) → {@code .}.
 */
public final class CoreLog {

    private static final Object LOCK = new Object();
    private static Path logFile;
    private static volatile boolean initAttempted = false;

    private CoreLog() {
    }

    public static void init() {
        initAttempted = true;
        try {
            Path base = baseDir();
            Files.createDirectories(base);
            logFile = base.resolve("dongleland-core.log");
            write("==== TycoonClientCore session " + Instant.now() + " ====");
        } catch (Throwable t) {
            System.err.println("[TycoonClientCore] log init failed: " + t);
        }
    }

    /** 로그/설정 파일의 기준 디렉터리. */
    public static Path baseDir() {
        String prop = System.getProperty("dongleland.dir");
        if (prop != null && !prop.isBlank()) {
            return Path.of(prop);
        }
        Path run = Path.of("run");
        if (Files.isDirectory(run)) {
            return run;
        }
        return Path.of(".");
    }

    public static void info(String message) {
        write("[INFO] " + message);
    }

    public static void error(String message, Throwable t) {
        String trace = "";
        if (t != null) {
            StringWriter sw = new StringWriter();
            t.printStackTrace(new PrintWriter(sw));
            trace = System.lineSeparator() + sw;
        }
        write("[ERROR] " + message + trace);
    }

    private static void write(String line) {
        System.out.println("[TycoonClientCore] " + line);
        // Fabric(Knot) 로더에 복제 로드된 사본은 premain 의 init() 을 못 받으므로 첫 기록 때 자체 초기화.
        if (logFile == null && !initAttempted) {
            init();
        }
        synchronized (LOCK) {
            if (logFile == null) {
                return;
            }
            try {
                Files.writeString(logFile, line + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            } catch (Throwable ignored) {
                // 로그 실패는 게임에 영향을 주지 않는다.
            }
        }
    }
}
