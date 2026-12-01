package kr.tycoon.client.features.macro;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 다듬기 규칙만 잠근다 — 전송 자체는 게임 연결이 필요해 오프라인에서 못 본다.
 * 여기가 깨지면 서버가 채팅을 거부하거나(§·제어문자) 연결을 끊는다(길이 초과).
 */
class MacroControllerTest {

    @Test
    void trimsAndCollapsesWhitespace() {
        assertEquals("안녕 하세요", MacroController.normalize("  안녕   \t 하세요  "));
    }

    @Test
    void dropsCharactersServerRejects() {
        assertEquals("ab", MacroController.normalize("a§b"));   // § 서식 코드
        assertEquals("ab", MacroController.normalize("a\u0001b"));   // 제어문자
        assertEquals("a b", MacroController.normalize("a\nb"));      // 줄바꿈은 공백 하나로
    }

    @Test
    void keepsLeadingSlashForCommands() {
        assertEquals("/w 동글 안녕", MacroController.normalize("  /w  동글   안녕 "));
    }

    @Test
    void cutsAtVanillaLimit() {
        assertEquals(MacroController.MAX_LEN,
            MacroController.normalize("x".repeat(300)).length());
    }

    @Test
    void doesNotSplitSurrogatePair() {
        // 255자 + 서로게이트 쌍 → 쌍 한가운데가 아니라 그 앞에서 잘려야 한다.
        String s = MacroController.normalize("x".repeat(255) + "😀");
        assertEquals(255, s.length());
        assertTrue(s.chars().noneMatch(c -> Character.isSurrogate((char) c)));
    }

    @Test
    void emptyStaysEmpty() {
        assertEquals("", MacroController.normalize("   \n  "));
        assertEquals("", MacroController.normalize(null));
    }
}
