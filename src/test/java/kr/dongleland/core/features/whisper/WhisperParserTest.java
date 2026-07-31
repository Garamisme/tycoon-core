package kr.dongleland.core.features.whisper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import kr.dongleland.core.features.whisper.WhisperParser.Ignored;
import kr.dongleland.core.features.whisper.WhisperParser.NameReveal;
import kr.dongleland.core.features.whisper.WhisperParser.Parsed;
import kr.dongleland.core.features.whisper.WhisperParser.SendFail;
import kr.dongleland.core.features.whisper.WhisperParser.Whisper;
import org.junit.jupiter.api.Test;

class WhisperParserTest {

    @Test
    void parsesIncomingWhisper() {
        Whisper w = assertInstanceOf(Whisper.class, WhisperParser.parse("가람 → 나 | 귓속말 테스트"));
        assertEquals("가람", w.partner());
        assertEquals(Direction.INCOMING, w.direction());
        assertEquals("귓속말 테스트", w.text());
    }

    @Test
    void parsesOutgoingEcho() {
        Whisper w = assertInstanceOf(Whisper.class, WhisperParser.parse("나 → 가람 | 안녕"));
        assertEquals("가람", w.partner());
        assertEquals(Direction.OUTGOING, w.direction());
        assertEquals("안녕", w.text());
    }

    @Test
    void parsesEnglishNickWhisper() {
        Whisper w = assertInstanceOf(Whisper.class, WhisperParser.parse("Garamisme → 나 | hello world"));
        assertEquals("Garamisme", w.partner());
        assertEquals(Direction.INCOMING, w.direction());
        assertEquals("hello world", w.text());
    }

    @Test
    void parsesEmptyBody() {
        Whisper w = assertInstanceOf(Whisper.class, WhisperParser.parse("나 → 가람 | "));
        assertEquals("", w.text());
    }

    @Test
    void parsesNameReveal() {
        NameReveal nr = assertInstanceOf(NameReveal.class, WhisperParser.parse("가람의 진짜 이름 Garamisme"));
        assertEquals("가람", nr.korean());
        assertEquals("Garamisme", nr.english());
    }

    @Test
    void parsesSendFail() {
        SendFail sf = assertInstanceOf(SendFail.class,
            WhisperParser.parse("Can't find player with this name! (Garamisme)"));
        assertEquals("Garamisme", sf.attemptedName());
    }

    @Test
    void ignoresPlainChat() {
        assertInstanceOf(Ignored.class, WhisperParser.parse("가람: 일반 채팅입니다"));
        assertInstanceOf(Ignored.class, WhisperParser.parse("서버 공지사항"));
    }

    @Test
    void ignoresThirdPartyWhisper() {
        // 나가 포함되지 않은 A → B 형식은 우리 대상 아님
        assertInstanceOf(Ignored.class, WhisperParser.parse("가람 → 별빛 | 남의 귓속말"));
    }

    @Test
    void ignoresNull() {
        Parsed p = WhisperParser.parse(null);
        assertInstanceOf(Ignored.class, p);
    }
}
