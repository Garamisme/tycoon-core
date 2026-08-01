package kr.dongleland.core.agent;

import java.lang.instrument.Instrumentation;
import kr.dongleland.core.CoreLog;

/**
 * {@code -javaagent} 진입점.
 *
 * <p>premain에서 예외가 새어 나가면 JVM이 기동 실패한다 — 따라서 <b>전체를 try-catch로 감싸고
 * 실패 시 로그만 남기고 return</b> 한다(게임은 순정으로 뜬다).
 */
public final class AgentMain {

    private AgentMain() {
    }

    public static void premain(String args, Instrumentation inst) {
        try {
            CoreLog.init();
            CoreLog.info("agent starting (TycoonClientCore 0.2.0, target MC 26.1)");
            // Config/Hooks/features 는 premain(app 로더)에서 건드리지 않는다 —
            // Fabric 환경에선 Knot 이 로드해야 net.minecraft 참조가 게임과 일치한다.
            inst.addTransformer(new CoreTransformer());
            // ⚠ 이 목록은 손으로 유지한다. 낡으면 진단할 때 "그 훅은 안 붙었네"로 오판하게
            // 된다(실제 주입 여부는 아래 'transformed ... [HN]' 로그가 진실이다).
            CoreLog.info("agent loaded - targets (H1~H13,H15; 실제 주입은 transformed 로그 참조)");
            scheduleBootReport();
        } catch (Throwable t) {
            // 게임은 순정으로 떠야 한다.
            try {
                CoreLog.error("premain failed; continuing vanilla", t);
            } catch (Throwable ignored) {
                // 무시
            }
            System.err.println("[TycoonClientCore] premain failed: " + t);
        }
    }

    /**
     * 훅 주입 요약을 <b>에이전트 쪽(앱 클래스로더)에서</b> 남긴다.
     *
     * <p>게임 코드(Hooks)에서 부르면 안 된다 — Fabric 에서는 우리 클래스가 앱 로더와 Knot 로더에
     * 각각 한 벌씩 올라가서, Knot 쪽 CoreTransformer 는 집계가 비어 있어 늘 {@code 0/0} 이 찍힌다.
     *
     * <p>클래스는 필요할 때 로드되므로 "다 붙었다" 시점이 따로 없다. 기동이 한바퀴 돌 만큼
     * 기다렸다가 한 번 찍는다(데몬 스레드라 게임 종료를 막지 않는다).
     */
    private static void scheduleBootReport() {
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(20_000L);
                CoreTransformer.logBootReport();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Throwable ignored) {
                // 보고 실패가 게임에 영향을 주면 안 된다
            }
        }, "core-boot-report");
        t.setDaemon(true);
        t.start();
    }
}
