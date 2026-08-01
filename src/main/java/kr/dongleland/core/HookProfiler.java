package kr.dongleland.core;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 훅별 소요시간 측정기 — "어느 훅이 프레임을 잡아먹는가"를 재현 없이 숫자로 답하기 위한 도구.
 *
 * <p>기본은 <b>꺼짐</b>. {@code -Ddongleland.profile=true} 로만 켜진다({@code ON} 이
 * {@code static final} 이라 꺼져 있으면 JIT 가 호출을 통째로 지운다 — 상시 오버헤드 0).
 *
 * <p>사용: {@code long t0 = HookProfiler.start(); try { ... } finally { HookProfiler.end("H3", t0); }}
 * 5초마다 호출수·평균·최대(µs)를 {@code dongleland-core.log} 에 한 줄로 남긴다.
 * 프레임 스톨의 범인은 보통 <b>평균이 아니라 최대값</b>에서 드러난다.
 */
public final class HookProfiler {

    /**
     * 켜짐 여부는 <b>한 번만</b> 정해 상수로 굳힌다 — {@code static final} 이라 꺼져 있으면
     * JIT 가 측정 호출을 통째로 지운다(평소 오버헤드 0). 대신 바꾸려면 재시작해야 한다.
     *
     * <p>시스템 프로퍼티({@code -Ddongleland.profile=true}, 개발 실행용)와 설정 파일
     * ({@code debug.profile}, 런처로 띄운 멀티플레이용) 중 하나라도 켜져 있으면 켠다.
     */
    public static final boolean ON = resolveEnabled();

    private static boolean resolveEnabled() {
        if (Boolean.getBoolean("dongleland.profile")) {
            return true;
        }
        try {
            return Config.get().debug.profile;
        } catch (Throwable t) {
            return false;   // 설정을 못 읽으면 그냥 끈다
        }
    }

    private static final long REPORT_NANOS = 5_000_000_000L;

    private static final class Stat {
        long calls;
        long total;
        long max;
    }

    private static final Map<String, Stat> STATS = new ConcurrentHashMap<>();
    private static volatile boolean reporterStarted;

    private HookProfiler() {
    }

    public static long start() {
        return ON ? System.nanoTime() : 0L;
    }

    public static void end(String name, long t0) {
        if (!ON || t0 == 0L) {
            return;
        }
        long dt = System.nanoTime() - t0;
        Stat s = STATS.computeIfAbsent(name, k -> new Stat());
        // 클라 메인 스레드 전용이라 락 없이 누적한다(다른 스레드에서 불릴 일 없음).
        s.calls++;
        s.total += dt;
        if (dt > s.max) {
            s.max = dt;
        }
        ensureReporter();
    }

    /**
     * 보고는 <b>별도 데몬 스레드</b>에서 한다.
     *
     * <p>예전엔 5초가 지나면 {@code end()} 안에서 바로 찍었는데, 그러면 <b>보고의 파일 쓰기가
     * 그때 측정 중이던 구간에 얹혀</b> 1.5~2ms 짜리 가짜 스파이크로 잡혔다(실제로 widgetTick 의
     * max 가 매 5초마다 그 값이었다 — 없는 범인을 쫓게 만드는 종류의 오염이다).
     */
    private static synchronized void ensureReporter() {
        if (reporterStarted) {
            return;
        }
        reporterStarted = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(REPORT_NANOS / 1_000_000L);
                    report();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable ignored) {
                    // 진단이 게임을 방해하면 안 된다
                }
            }
        }, "core-profiler");
        t.setDaemon(true);
        t.start();
    }

    private static void report() {
        StringBuilder sb = new StringBuilder("profile(5s):");
        STATS.entrySet().stream()
            .sorted((a, b) -> Long.compare(b.getValue().max, a.getValue().max))
            .forEach(e -> {
                Stat s = e.getValue();
                if (s.calls == 0) {
                    return;
                }
                sb.append(String.format(" %s[n=%d avg=%.0fus max=%.0fus]",
                    e.getKey(), s.calls, s.total / 1000.0 / s.calls, s.max / 1000.0));
                s.calls = 0;
                s.total = 0;
                s.max = 0;
            });
        CoreLog.info(sb.toString());
    }
}
