package kr.dongleland.core.agent;

import java.lang.instrument.Instrumentation;

/**
 * {@code -javaagent} 진입점.
 *
 * <p>Phase 0에서는 빌드 골격 검증을 위한 최소 구현만 둔다.
 * Phase 2에서 로그 초기화 / Config.load() / {@code inst.addTransformer(new CoreTransformer())}를
 * 추가하며, premain 전체를 try-catch로 감싸 실패 시에도 게임이 순정으로 뜨게 한다.
 */
public final class AgentMain {

    private AgentMain() {
    }

    public static void premain(String args, Instrumentation inst) {
        System.out.println("[DonglelandCore] premain (skeleton)");
    }
}
