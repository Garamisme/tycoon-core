package kr.dongleland.core.features.timer;

/**
 * 타이머 상태머신 (IDLE/RUNNING/PAUSED/FINISHED). 시간 기준은 {@link System#nanoTime()} —
 * 현실 시간이다(SPEC §6: 틱 기준 금지, 서버렉에 밀리면 안 됨). 게임 틱은 표시 갱신·FINISHED
 * 전이 판정 트리거로만 쓴다. Screen과 독립적으로 백그라운드 생존한다.
 */
public final class TimerService {

    public enum State { IDLE, RUNNING, PAUSED, FINISHED }

    private static final long BLINK_NANOS = 5_000_000_000L;   // 종료 후 점멸·알림 지속 시간
    private static final long BLINK_PERIOD = 250_000_000L;
    private static final long SOUND_REPEAT = 1_000_000_000L;  // 알림음 반복 간격

    private static State state = State.IDLE;
    private static boolean countdown = true;

    private static long endNanos;         // countdown RUNNING: 절대 종료 시각
    private static long remainingAtPause; // countdown PAUSED: 남은 나노초
    private static long lastDuration;      // countdown 기준 지속시간 (IDLE 표시용)
    private static long startNanos;        // stopwatch RUNNING: 시작 시각
    private static long elapsedAtPause;    // stopwatch PAUSED: 경과 나노초
    private static long finishedAtNanos;   // FINISHED 전이 시각 (점멸 기준)
    private static long lastSoundNanos;    // 마지막 알림음 시각 (5초간 1초 간격 반복)

    private TimerService() {
    }

    public static synchronized void startCountdown(long durationNanos) {
        countdown = true;
        lastDuration = durationNanos;
        endNanos = System.nanoTime() + durationNanos;
        state = State.RUNNING;
    }

    public static synchronized void startStopwatch() {
        countdown = false;
        startNanos = System.nanoTime();
        state = State.RUNNING;
    }

    public static synchronized void pause() {
        if (state != State.RUNNING) {
            return;
        }
        long now = System.nanoTime();
        if (countdown) {
            remainingAtPause = Math.max(0, endNanos - now);
        } else {
            elapsedAtPause = now - startNanos;
        }
        state = State.PAUSED;
    }

    public static synchronized void resume() {
        if (state != State.PAUSED) {
            return;
        }
        long now = System.nanoTime();
        if (countdown) {
            endNanos = now + remainingAtPause;
        } else {
            startNanos = now - elapsedAtPause;
        }
        state = State.RUNNING;
    }

    public static synchronized void reset() {
        state = State.IDLE;
    }

    /** 완전 초기화: IDLE + 표시 시간 0 (리셋 2단계의 두 번째). */
    public static synchronized void zero() {
        state = State.IDLE;
        lastDuration = 0;
    }

    /**
     * H2에서 매 틱 호출. FINISHED 전이 후 5초간 알림음을 1초 간격으로 반복하고 HUD를 점멸시키며,
     * 5초가 지나면 자동으로 IDLE로 정리해 HUD가 계속 남지 않게 한다.
     */
    public static synchronized void update() {
        long now = System.nanoTime();
        if (state == State.RUNNING && countdown && now >= endNanos) {
            state = State.FINISHED;
            finishedAtNanos = now;
            lastSoundNanos = now;
            TimerSound.playFinish();
        } else if (state == State.FINISHED) {
            if (now - finishedAtNanos > BLINK_NANOS) {
                state = State.IDLE; // 알림 종료 후 HUD 자동 제거
                lastDuration = 0;
            } else if (now - lastSoundNanos >= SOUND_REPEAT) {
                lastSoundNanos = now;
                TimerSound.playFinish(); // 5초간 1초 간격 반복
            }
        }
    }

    public static synchronized State state() {
        return state;
    }

    public static synchronized boolean isCountdown() {
        return countdown;
    }

    /** 표시용 남은/경과 나노초. */
    public static synchronized long displayNanos() {
        long now = System.nanoTime();
        return switch (state) {
            case IDLE -> countdown ? lastDuration : 0;
            case RUNNING -> countdown ? Math.max(0, endNanos - now) : (now - startNanos);
            case PAUSED -> countdown ? remainingAtPause : elapsedAtPause;
            case FINISHED -> 0;
        };
    }

    /** HUD 표시 대상 여부(IDLE이면 숨김). */
    public static synchronized boolean visibleOnHud() {
        return state != State.IDLE;
    }

    /** FINISHED 후 3초 점멸에서 이번 프레임을 숨길지. 3초 이후엔 계속 표시(false). */
    public static synchronized boolean blinkHidden() {
        if (state != State.FINISHED) {
            return false;
        }
        long since = System.nanoTime() - finishedAtNanos;
        if (since > BLINK_NANOS) {
            return false;
        }
        return ((since / BLINK_PERIOD) % 2L) == 1L;
    }
}
