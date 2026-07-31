package kr.dongleland.core.features.hud;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** CPS 롤링 윈도우 — 누름만 세고, 1초가 지난 클릭은 빠진다. */
class CpsCounterTest {

    @Test
    void countsClicksPerButtonIndependently() {
        int left = CpsCounter.cps(0);
        int right = CpsCounter.cps(1);
        CpsCounter.onClick(0);
        CpsCounter.onClick(0);
        CpsCounter.onClick(1);
        assertEquals(left + 2, CpsCounter.cps(0));
        assertEquals(right + 1, CpsCounter.cps(1));   // 좌클릭이 우클릭에 섞이지 않는다
    }

    @Test
    void ignoresOtherButtons() {
        int before = CpsCounter.cps(0);
        CpsCounter.onClick(2);      // 휠클릭
        CpsCounter.onClick(-1);
        assertEquals(before, CpsCounter.cps(0));
    }

    @Test
    void clicksExpireAfterOneSecond() throws InterruptedException {
        CpsCounter.onClick(1);
        Thread.sleep(1050);
        assertEquals(0, CpsCounter.cps(1));
    }
}
