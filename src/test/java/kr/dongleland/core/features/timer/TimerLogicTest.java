package kr.dongleland.core.features.timer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import kr.dongleland.core.Config;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/** 게임 의존 없는 타이머 로직 검증: 일시정지/재개, HUD 표시 토글, 매니저 4개 상한. */
class TimerLogicTest {

    private static final long ONE_MINUTE = 60_000_000_000L;

    @AfterEach
    void cleanup() {
        while (!TimerManager.timers().isEmpty()) {
            TimerManager.remove(TimerManager.timers().get(0));
        }
        Config.get().timer.recents.clear();
        Config.get().timer.hudEnabled = true;
    }

    @Test
    void pauseResumeCountdownKeepsRemaining() {
        Timer t = new Timer(true, ONE_MINUTE, "test", 0xFFFFFF);
        t.pause();
        assertEquals(Timer.State.PAUSED, t.state());
        long paused = t.displayNanos();
        t.resume();
        assertEquals(Timer.State.RUNNING, t.state());
        assertTrue(Math.abs(t.displayNanos() - paused) < 1_000_000_000L);
    }

    @Test
    void hudHiddenWhenNoTimers() {
        Config.get().timer.hudEnabled = true;
        assertFalse(TimerHud.shouldRender(), "타이머 없음 => 표시 안 함");
    }

    @Test
    void hudToggleOffThenOnBringsItBackWithTimer() {
        TimerManager.add(true, ONE_MINUTE, "a", 0xFFFFFF);
        Config.get().timer.hudEnabled = true;
        assertTrue(TimerHud.shouldRender(), "타이머 존재 + 켜짐 -> 표시");
        Config.get().timer.hudEnabled = false;
        assertFalse(TimerHud.shouldRender(), "꺼짐 -> 숨김");
        Config.get().timer.hudEnabled = true;
        assertTrue(TimerHud.shouldRender(), "재활성 -> 다시 표시");
    }

    @Test
    void managerCapsAtFour() {
        for (int i = 0; i < 6; i++) {
            TimerManager.add(true, ONE_MINUTE, "t" + i, 0xFFFFFF);
        }
        assertEquals(TimerManager.MAX, TimerManager.timers().size(), "최대 4개까지만 유지");
    }
}
