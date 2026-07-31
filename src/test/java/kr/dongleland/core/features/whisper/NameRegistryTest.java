package kr.dongleland.core.features.whisper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class NameRegistryTest {

    @Test
    void identityKeyLowercasesEnglish() {
        NameRegistry r = new NameRegistry();
        // 대소문자만 다른 영어닉은 같은 정체 키 (버그2)
        assertEquals("maximus358", r.identityKey("Maximus358"));
        assertEquals("maximus358", r.identityKey("maximus358"));
        assertEquals("maximus358", r.identityKey("MAXIMUS358"));
    }

    @Test
    void identityKeyResolvesKoreanToEnglish() {
        NameRegistry r = new NameRegistry();
        r.register("가람", "Garamisme");
        // 한글/영어(대소문자 무관) 모두 하나의 정체 키로 (버그1)
        assertEquals("garamisme", r.identityKey("가람"));
        assertEquals("garamisme", r.identityKey("Garamisme"));
        assertEquals("garamisme", r.identityKey("garamisme"));
    }

    @Test
    void unknownKoreanKeepsKoreanTempKey() {
        NameRegistry r = new NameRegistry();
        assertEquals("가람", r.identityKey("가람")); // 영어 미상 → 한글 임시 키
    }

    @Test
    void displayPrefersKoreanThenServerCasing() {
        NameRegistry r = new NameRegistry();
        r.noteEnglish("Maximus358");                       // 서버가 보여준 케이스 기록
        assertEquals("Maximus358", r.displayFor("maximus358")); // 소문자 키여도 표시는 서버 케이스
        r.register("맥시무스", "Maximus358");
        assertEquals("맥시무스", r.displayFor("maximus358"));    // 한글 알면 한글 우선
    }

    @Test
    void hasKoreanReflectsMapping() {
        NameRegistry r = new NameRegistry();
        assertFalse(r.hasKorean("maximus358"));
        r.register("맥시무스", "Maximus358");
        assertTrue(r.hasKorean("maximus358"));
    }

    @Test
    void registerReportsNewness() {
        NameRegistry r = new NameRegistry();
        assertTrue(r.register("가람", "Garamisme"));
        assertFalse(r.register("가람", "Garamisme"));
        assertTrue(r.register("가람", "GaramNew"));
    }

    @Test
    void englishForReturnsMappingOrNull() {
        NameRegistry r = new NameRegistry();
        r.register("가람", "Garamisme");
        assertEquals("Garamisme", r.englishFor("가람"));
        assertNull(r.englishFor("별빛"));
    }

    @Test
    void isKoreanDetectsFirstChar() {
        assertTrue(NameRegistry.isKorean("가람"));
        assertFalse(NameRegistry.isKorean("Garamisme"));
        assertFalse(NameRegistry.isKorean(""));
        assertFalse(NameRegistry.isKorean(null));
    }

    @Test
    void ignoresBlankRegistration() {
        NameRegistry r = new NameRegistry();
        assertFalse(r.register("", "x"));
        assertFalse(r.register("가람", " "));
        assertFalse(r.register(null, "x"));
    }
}
