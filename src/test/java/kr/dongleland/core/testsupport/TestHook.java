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

    /** 반환값 변조(H4)/인자 재작성(H5) 테스트용: 값을 2배로. */
    public static float transformFloat(float x) {
        return x * 2.0f;
    }

    public static volatile boolean selfSeen = false;

    /**
     * head-intercept-with-self(H6) 테스트용: self 전달 확인 + consume 반환.
     * self 타입은 Object로 둔다 — 테스트가 자식 로더에서 재정의한 대상 인스턴스를 넘겨도
     * 로더 제약(LinkageError) 없이 받기 위함(운영에선 단일 로더라 정확한 타입 사용).
     */
    public static boolean selfHook(Object self, long window, int action, Object event) {
        selfSeen = (self != null);
        return consume;
    }

    public static volatile boolean tailSelfSeen = false;

    /** tail-with-self(H8) 테스트용. self는 Object로(로더 제약 회피). */
    public static void tailSelfHook(Object self, long window, int action, Object event) {
        tailSelfSeen = (self != null);
    }
}
