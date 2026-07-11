package kr.dongleland.core.features.timer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.dongleland.core.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 게임 의존 없는 타이머 로직 검증: 리셋 2단계(표시 0) + HUD 토글이 다시 켜지는지. */
class TimerLogicTest {

    private static final long ONE_MINUTE = 60_000_000_000L;

    @AfterEach
    void cleanup() {
        TimerService.zero();
        Config.get().timer.hudEnabled = true;
    }

    @Test
    void twoStageResetZeroesDisplay() {
        TimerService.startCountdown(5_000_000_000L);
        assertEquals(TimerService.State.RUNNING, TimerService.state());

        TimerService.reset(); // 1단계: 멈춤(IDLE), 표시는 설정값 유지
        assertEquals(TimerService.State.IDLE, TimerService.state());
        assertTrue(TimerService.displayNanos() > 0, "first reset keeps the set duration");

        TimerService.zero(); // 2단계: 표시까지 0
        assertEquals(0, TimerService.displayNanos(), "second reset zeroes the display");
    }

    @Test
    void hudHiddenWhenIdleEvenIfEnabled() {
        TimerService.zero();
        Config.get().timer.hudEnabled = true;
        assertFalse(TimerHud.shouldRender(), "IDLE => nothing to show");
    }

    @Test
    void hudToggleOffThenOnBringsItBackWhileRunning() {
        TimerService.startCountdown(ONE_MINUTE);
        Config.get().timer.hudEnabled = true;
        assertTrue(TimerHud.shouldRender(), "running + enabled -> visible");

        Config.get().timer.hudEnabled = false;
        assertFalse(TimerHud.shouldRender(), "disabled -> hidden");

        Config.get().timer.hudEnabled = true;
        assertTrue(TimerHud.shouldRender(), "re-enabled -> visible again (no stuck state)");
    }

    @Test
    void pauseResumeCountdownKeepsRemaining() {
        TimerService.startCountdown(ONE_MINUTE);
        TimerService.pause();
        assertEquals(TimerService.State.PAUSED, TimerService.state());
        long paused = TimerService.displayNanos();
        TimerService.resume();
        assertEquals(TimerService.State.RUNNING, TimerService.state());
        assertTrue(Math.abs(TimerService.displayNanos() - paused) < 1_000_000_000L);
    }
}
