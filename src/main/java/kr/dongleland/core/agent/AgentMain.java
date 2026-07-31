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
}
