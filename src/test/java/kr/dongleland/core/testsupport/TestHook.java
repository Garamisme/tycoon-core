package kr.dongleland.core.testsupport;

/** 합성 테스트용 가로채기 훅. 삽입된 바이트코드가 이 정적 메서드를 호출한다. */
public final class TestHook {

    public static volatile boolean consume = false;
    public static volatile int lastAction = -999;
    public static volatile int tailCount = 0;

    private TestHook() {
    }

    public static boolean hook(long window, int action, Object event) {
        lastAction = action;
        return consume;
    }

    public static void tailHook() {
        tailCount++;
    }

    /** 반환값 변조(H4) 테스트용: 값을 2배로. */
    public static float transformFloat(float x) {
        return x * 2.0f;
    }
}
