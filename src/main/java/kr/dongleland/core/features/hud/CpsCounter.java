package kr.dongleland.core.features.hud;

/**
 * 초당 클릭수. H9({@code MouseHandler.onButton})에서 <b>누름만</b> 기록하므로 홀드는 1회로 센다.
 * 1초 롤링 윈도우 = "최근 1초 안에 찍힌 시각의 개수".
 */
public final class CpsCounter {

    private static final long WINDOW_NANOS = 1_000_000_000L;
    /** 사람이 낼 수 있는 CPS 상한을 넉넉히 넘는 크기. 넘치면 가장 오래된 것을 덮어쓴다. */
    private static final int CAP = 64;

    private static final long[][] TIMES = {new long[CAP], new long[CAP]};
    private static final int[] NEXT = new int[2];

    private CpsCounter() {
    }

    /** button: 0 = 좌클릭, 1 = 우클릭. 그 외는 무시. */
    public static void onClick(int button) {
        if (button < 0 || button > 1) {
            return;
        }
        TIMES[button][NEXT[button]] = System.nanoTime();
        NEXT[button] = (NEXT[button] + 1) % CAP;
    }

    public static int cps(int button) {
        if (button < 0 || button > 1) {
            return 0;
        }
        long cutoff = System.nanoTime() - WINDOW_NANOS;
        int n = 0;
        for (long t : TIMES[button]) {
            if (t > cutoff) {
                n++;
            }
        }
        return n;
    }
}
