package kr.dongleland.core.features.hud;

import java.lang.management.ManagementFactory;
import java.lang.management.OperatingSystemMXBean;
import kr.dongleland.core.Config;

/**
 * 시스템 HUD 표본(메모리·CPU).
 *
 * <p><b>★ 측정으로 확정된 함정(2026-07-29)</b>: {@code getProcessCpuLoad()} 는 Windows 에서
 * <b>한 번에 80~100ms</b> 씩 걸린다(프로파일러 실측: avg 8ms/틱, max 102ms). 이걸 H2(클라
 * 메인 스레드)에서 부르면 0.5초마다 100ms 프리즈 = 눈에 보이는 "뚝뚝 끊김"이 된다.
 * 그래서 CPU 는 <b>데몬 스레드</b>에서만 재고, 메인 스레드는 volatile 값을 읽기만 한다.
 * (메모리는 {@code Runtime} 필드 조회라 나노초 — 메인에서 그대로 읽어도 된다.)
 *
 * <p>또한 시스템 HUD 가 꺼져 있으면 <b>아무것도 재지 않는다</b> — 예전엔 HUD 를 안 켜도
 * 매 틱 CPU 를 재고 있었다.
 */
public final class SystemStats {

    private static final long SAMPLE_MS = 1000;   // CPU 표본 주기(데몬 스레드)
    private static final double SMOOTH = 0.3;     // 이동평균 가중치

    private static volatile double cpuAvg = -1.0; // -1 = 표본 없음/미지원
    private static volatile long usedMb;
    private static volatile long maxMb;

    private static volatile boolean workerWanted;
    private static Thread worker;

    private SystemStats() {
    }

    /** H2 매 틱 호출 — 메인 스레드에서는 값싼 것만 한다. */
    public static void tick() {
        if (!Config.get().hud.system.enabled) {
            workerWanted = false;   // 꺼져 있으면 표본 자체를 뜨지 않는다
            return;
        }
        Runtime rt = Runtime.getRuntime();
        maxMb = rt.maxMemory() / 1048576L;
        usedMb = (rt.totalMemory() - rt.freeMemory()) / 1048576L;
        ensureWorker();
    }

    /** CPU 측정 전용 데몬 스레드. 게임 스레드를 절대 막지 않는다. */
    private static synchronized void ensureWorker() {
        workerWanted = true;
        if (worker != null && worker.isAlive()) {
            return;
        }
        worker = new Thread(() -> {
            while (workerWanted) {
                double load = readCpu();
                if (load >= 0.0) {
                    double cur = cpuAvg;
                    cpuAvg = (cur < 0.0) ? load : cur + (load - cur) * SMOOTH;
                }
                try {
                    Thread.sleep(SAMPLE_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }, "core-sysstats");
        worker.setDaemon(true);
        worker.start();
    }

    /** 프로세스 CPU 부하 0..1. 지원 안 하면 음수. <b>느리다 — 데몬 스레드에서만 호출할 것.</b> */
    private static double readCpu() {
        try {
            OperatingSystemMXBean bean = ManagementFactory.getOperatingSystemMXBean();
            if (bean instanceof com.sun.management.OperatingSystemMXBean sun) {
                return sun.getProcessCpuLoad();
            }
        } catch (Throwable ignored) {
            // JDK 구현이 아니면 CPU 는 포기 (메모리만 표시)
        }
        return -1.0;
    }

    public static long usedMb() {
        return usedMb;
    }

    public static long maxMb() {
        return maxMb;
    }

    /** 0..100 (%), 표본이 없으면 -1. */
    public static int cpuPercent() {
        double v = cpuAvg;
        return v < 0.0 ? -1 : (int) Math.round(v * 100.0);
    }
}
