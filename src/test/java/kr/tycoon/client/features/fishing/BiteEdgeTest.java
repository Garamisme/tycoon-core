package kr.tycoon.client.features.fishing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 입질 모서리 판정. 여기가 틀리면 입질음이 <b>틱마다 연타</b>되거나(상태를 모서리로 안 보면)
 * 두 번째 입질부터 <b>영영 안 울린다</b>(찌를 감을 때 상태를 안 지우면). 둘 다 인게임에서만
 * 드러나는 종류라 여기서 잡는다.
 */
class BiteEdgeTest {

    @Test
    void firesOnceWhileBitingStaysTrue() {
        BiteEdge e = new BiteEdge();
        assertFalse(e.shouldPlay(true, false));  // 던졌고 아직 안 뭄
        assertTrue(e.shouldPlay(true, true));    // 무는 순간 — 1회
        assertFalse(e.shouldPlay(true, true));   // 계속 물고 있음 — 연타 금지
        assertFalse(e.shouldPlay(true, true));
    }

    @Test
    void firesAgainAfterBiteEnds() {
        BiteEdge e = new BiteEdge();
        assertTrue(e.shouldPlay(true, true));
        assertFalse(e.shouldPlay(true, false));  // 놓침
        assertTrue(e.shouldPlay(true, true));    // 다시 뭄 — 울려야 한다
    }

    @Test
    void reelingInResetsState() {
        BiteEdge e = new BiteEdge();
        assertTrue(e.shouldPlay(true, true));
        assertFalse(e.shouldPlay(false, true));  // 찌를 감음(hook 없음) — 소리 없음 + 상태 리셋
        assertTrue(e.shouldPlay(true, true));    // 다시 던져 물면 울린다
    }
}
