package kr.tycoon.client.features.timer;

import kr.tycoon.client.Config;

/**
 * 하나의 타이머 인스턴스. 상태머신(RUNNING/PAUSED/FINISHED)은 {@link System#nanoTime()} 기준
 * 현실 시간이다(서버렉 무관). 이름·색을 갖고 HUD에 표시된다. FINISHED 후 알림 시간(설정, 기본 5초) 동안
 * 점멸·반복음 후 제거 대상.
 */
public final class Timer {

    public enum State { RUNNING, PAUSED, FINISHED }

    private static final long BLINK_PERIOD = 250_000_000L;
    private static final long SOUND_REPEAT = 1_000_000_000L;

    private final boolean countdown;
    private final long duration;
    private String name;
    private int color;
    private State state = State.RUNNING;

    private long endNanos;
    private long remainingAtPause;
    private long startNanos;
    private long elapsedAtPause;
    private long finishedAtNanos;
    private long lastSoundNanos;

    public Timer(boolean countdown, long durationNanos, String name, int color) {
        this.countdown = countdown;
        this.duration = durationNanos;
        this.name = name == null ? "" : name;
        this.color = color;
        long now = System.nanoTime();
        if (countdown) {
            endNanos = now + durationNanos;
        } else {
            startNanos = now;
        }
    }

    public synchronized void pause() {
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

    public synchronized void resume() {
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

    /** 원래 설정 시간으로 되돌리고 일시정지(리셋 1단계). */
    public synchronized void resetToFullPaused() {
        if (countdown) {
            remainingAtPause = duration;
        } else {
            elapsedAtPause = 0;
        }
        state = State.PAUSED;
    }

    public synchronized void togglePause() {
        if (state == State.RUNNING) {
            pause();
        } else if (state == State.PAUSED) {
            resume();
        }
    }

    /** {@link TimerManager#update()}에서 매 틱 호출. @return true면 이 타이머를 목록에서 제거해야 함. */
    synchronized boolean update(long now) {
        if (state == State.RUNNING && countdown && now >= endNanos) {
            state = State.FINISHED;
            finishedAtNanos = now;
            lastSoundNanos = now;
            TimerSound.playFinish();
        } else if (state == State.FINISHED) {
            if (now - finishedAtNanos > alarmNanos()) {
                return true; // 알림 종료 → 제거
            }
            if (now - lastSoundNanos >= SOUND_REPEAT) {
                lastSoundNanos = now;
                TimerSound.playFinish();
            }
        }
        return false;
    }

    public synchronized State state() {
        return state;
    }

    public boolean isCountdown() {
        return countdown;
    }

    public long durationNanos() {
        return duration;
    }

    public synchronized String name() {
        return name;
    }

    public synchronized void setName(String n) {
        name = n == null ? "" : n;
    }

    public synchronized int color() {
        return color;
    }

    public synchronized void setColor(int c) {
        color = c;
    }

    /** 표시용 남은/경과 나노초. */
    public synchronized long displayNanos() {
        long now = System.nanoTime();
        return switch (state) {
            case RUNNING -> countdown ? Math.max(0, endNanos - now) : (now - startNanos);
            case PAUSED -> countdown ? remainingAtPause : elapsedAtPause;
            case FINISHED -> 0;
        };
    }

    private static long alarmNanos() {
        return Math.max(1, Math.min(60, Config.get().timer.alarmSeconds)) * 1_000_000_000L;
    }

    /** FINISHED 점멸에서 이번 프레임을 숨길지. */
    public synchronized boolean blinkHidden() {
        if (state != State.FINISHED) {
            return false;
        }
        long since = System.nanoTime() - finishedAtNanos;
        if (since > alarmNanos()) {
            return false;
        }
        return ((since / BLINK_PERIOD) % 2L) == 1L;
    }
}
