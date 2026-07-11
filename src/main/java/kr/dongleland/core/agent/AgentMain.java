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
            CoreLog.info("agent starting (DonglelandCore 0.2.0, target MC 26.1)");
            // Config/Hooks/features 는 premain(app 로더)에서 건드리지 않는다 —
            // Fabric 환경에선 Knot 이 로드해야 net.minecraft 참조가 게임과 일치한다.
            inst.addTransformer(new CoreTransformer());
            CoreLog.info("agent loaded - targets (active: H1,H2,H3,H4,H5,H6,H7,H8,H9,H10)");
        } catch (Throwable t) {
            // 게임은 순정으로 떠야 한다.
            try {
                CoreLog.error("premain failed; continuing vanilla", t);
            } catch (Throwable ignored) {
                // 무시
            }
            System.err.println("[DonglelandCore] premain failed: " + t);
        }
    }
}
