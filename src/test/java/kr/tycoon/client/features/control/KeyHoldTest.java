package kr.tycoon.client.features.control;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 바닐라 키 두 종류(일반 / 전환형)를 흉내 내 네 조합을 전부 확인한다.
 * 전환형이 틀리면 "달리기가 됐다가 안 됐다가" — 실제로 그 신고를 받았고, 그 원인이 이것이다.
 */
class KeyHoldTest {

    /** {@code KeyMapping} — setDown 이 값을 그대로 넣는다. */
    private static final class Plain {
        boolean down;
        int writes;

        void set(boolean v) {
            down = v;
            writes++;
        }
    }

    /** {@code ToggleKeyMapping} + '전환' 옵션 ON — setDown(true)=반전, setDown(false)=무시. */
    private static final class Toggle {
        boolean down;
        int writes;

        void set(boolean v) {
            writes++;
            if (v) {
                down = !down;
            }
        }
    }

    @Test
    void plainKeyOnAndOff() {
        Plain k = new Plain();
        KeyHold.hold(() -> k.down, k::set, true);
        assertTrue(k.down);
        KeyHold.hold(() -> k.down, k::set, false);
        assertEquals(false, k.down);
    }

    @Test
    void toggleKeyOnAndOff() {
        Toggle k = new Toggle();
        KeyHold.hold(() -> k.down, k::set, true);
        assertTrue(k.down);
        KeyHold.hold(() -> k.down, k::set, false);
        assertEquals(false, k.down);
    }

    @Test
    void repeatedCallsDoNotFlipToggle() {
        Toggle k = new Toggle();
        KeyHold.hold(() -> k.down, k::set, true);
        int afterFirst = k.writes;
        for (int i = 0; i < 20; i++) {          // 매 틱 호출을 흉내
            KeyHold.hold(() -> k.down, k::set, true);
        }
        assertTrue(k.down);                     // 계속 켜져 있어야 한다
        assertEquals(afterFirst, k.writes);     // 이미 원하는 상태면 아예 안 건드린다
    }

    @Test
    void reapplyAfterSomethingElseReleasedIt() {
        Plain k = new Plain();
        KeyHold.hold(() -> k.down, k::set, true);
        k.down = false;                         // 화면을 열었다 닫는 등 외부에서 풀림
        KeyHold.hold(() -> k.down, k::set, true);
        assertTrue(k.down);                     // 스스로 복구한다
    }
}
