package kr.dongleland.core.features.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 타임스탬프 앞머리 제거 — 귓속말 파서가 원문을 보게 하는 부분이라, 여기서 어긋나면
 * 채팅창에 시각을 켠 순간 귓속말 인식이 조용히 멈춘다.
 */
class ChatStampTest {

    @Test
    void stripsOurOwnStampInEveryFormat() {
        assertEquals("Steve님이 귓속말: 안녕",
            ChatStamp.strip("[14:59] Steve님이 귓속말: 안녕"));
        assertEquals("Steve님이 귓속말: 안녕",
            ChatStamp.strip("[14:59:30] Steve님이 귓속말: 안녕"));
        assertEquals("Steve님이 귓속말: 안녕",
            ChatStamp.strip("[오후 2:59] Steve님이 귓속말: 안녕"));
    }

    @Test
    void leavesOtherBracketedPrefixesAlone() {
        // 서버가 붙이는 태그는 우리 것이 아니다 — 건드리면 파서가 볼 원문이 달라진다.
        assertEquals("[서버] 공지사항", ChatStamp.strip("[서버] 공지사항"));
        assertEquals("[Lv.30] Steve: 안녕", ChatStamp.strip("[Lv.30] Steve: 안녕"));
        assertEquals("평범한 한 줄", ChatStamp.strip("평범한 한 줄"));
    }

    @Test
    void stripsOnlyTheFirstStamp() {
        assertEquals("[14:59] 두 번째는 남는다",
            ChatStamp.strip("[14:59] [14:59] 두 번째는 남는다"));
    }

    @Test
    void prefixMatchesWhatStripRemoves() {
        // 붙이는 쪽과 떼는 쪽이 어긋나면 아무도 모르게 원문이 오염된다.
        for (int format = 0; format <= 2; format++) {
            String line = ChatStamp.prefix(format) + "본문";
            assertEquals("본문", ChatStamp.strip(line), "format=" + format);
        }
    }
}
