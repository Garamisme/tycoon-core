package kr.tycoon.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * 조합키 비교. 여기가 틀리면 "CapsLock 켜니까 단축키가 안 먹는다" 같은,
 * 재현 조건을 듣기 전엔 절대 못 찾는 버그가 된다.
 */
class KeyModsTest {

    private static final int CAPS = 0x0010;
    private static final int NUM = 0x0020;

    @Test
    @DisplayName("CapsLock·NumLock 은 비교에서 무시된다")
    void locksAreIgnored() {
        assertTrue(KeyMods.matches(KeyMods.CTRL, KeyMods.CTRL | CAPS));
        assertTrue(KeyMods.matches(KeyMods.CTRL, KeyMods.CTRL | NUM));
        assertTrue(KeyMods.matches(0, CAPS | NUM));
    }

    @Test
    @DisplayName("조합키는 정확히 일치해야 한다 — 더 눌러도 덜 눌러도 아니다")
    void exactMatch() {
        assertTrue(KeyMods.matches(KeyMods.CTRL | KeyMods.SHIFT, KeyMods.CTRL | KeyMods.SHIFT));
        assertFalse(KeyMods.matches(KeyMods.CTRL, KeyMods.CTRL | KeyMods.SHIFT));
        assertFalse(KeyMods.matches(KeyMods.CTRL | KeyMods.SHIFT, KeyMods.CTRL));
        assertFalse(KeyMods.matches(0, KeyMods.ALT));   // 조합 없이 지정한 키는 Alt 눌린 채로는 안 먹는다
    }

    @Test
    void modifierKeyCodes() {
        assertTrue(KeyMods.isModifierKey(340));   // LEFT_SHIFT
        assertTrue(KeyMods.isModifierKey(344));   // RIGHT_SHIFT — 허브 기본키
        assertTrue(KeyMods.isModifierKey(347));   // RIGHT_SUPER
        assertFalse(KeyMods.isModifierKey(339));
        assertFalse(KeyMods.isModifierKey(348));
        assertFalse(KeyMods.isModifierKey(67));   // C
    }

    @Test
    void labelPrefix() {
        assertEquals("", KeyMods.prefix(CAPS));
        assertEquals("Ctrl + ", KeyMods.prefix(KeyMods.CTRL));
        assertEquals("Ctrl + Shift + ", KeyMods.prefix(KeyMods.CTRL | KeyMods.SHIFT | NUM));
    }
}
