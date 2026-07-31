package kr.dongleland.core.features.whisper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import kr.dongleland.core.features.whisper.WhisperStore.Conversation;
import org.junit.jupiter.api.Test;

class WhisperStoreTest {

    @Test
    void incomingIncrementsUnreadUnlessMuted() {
        WhisperStore s = new WhisperStore();
        s.add("가람", "가람", Direction.INCOMING, "a", 1000, false);
        s.add("가람", "가람", Direction.INCOMING, "b", 2000, true); // 보고 있는 방 → 억제
        assertEquals(1, s.get("가람").unread);
        assertEquals(2, s.get("가람").messages.size());
    }

    @Test
    void outgoingDoesNotAffectUnread() {
        WhisperStore s = new WhisperStore();
        s.add("가람", "가람", Direction.OUTGOING, "hi", 1000, false);
        assertEquals(0, s.get("가람").unread);
    }

    @Test
    void systemLineOnlyWhenRoomExists() {
        WhisperStore s = new WhisperStore();
        s.addSystem("없음", "실패", 1000);
        assertNull(s.get("없음"));
        s.add("가람", "가람", Direction.OUTGOING, "hi", 1000, false);
        s.addSystem("가람", "전송 실패", 2000);
        assertEquals(Direction.SYSTEM, s.get("가람").last().direction());
    }

    @Test
    void mergeCollapsesEnglishRoomIntoKorean() {
        WhisperStore s = new WhisperStore();
        // 영어 키로 먼저 방이 생김(수동 전송) → 이후 한글 에코로 병합
        s.add("Garamisme", "Garamisme", Direction.OUTGOING, "first", 1000, false);
        s.add("가람", "가람", Direction.INCOMING, "second", 3000, false);
        s.merge("Garamisme", "가람", "가람");

        assertNull(s.get("Garamisme"));
        Conversation c = s.get("가람");
        assertEquals("가람", c.displayName);
        // 시각순 병합: first(1000) < second(3000)
        assertEquals("first", c.messages.get(0).text());
        assertEquals("second", c.messages.get(1).text());
    }

    @Test
    void mergeRenamesWhenTargetAbsent() {
        WhisperStore s = new WhisperStore();
        s.add("Garamisme", "Garamisme", Direction.OUTGOING, "only", 1000, false);
        s.merge("Garamisme", "가람", "가람");
        assertNull(s.get("Garamisme"));
        assertEquals("only", s.get("가람").messages.get(0).text());
        assertEquals("가람", s.get("가람").key);
    }

    @Test
    void recentSortedByActivityDesc() {
        WhisperStore s = new WhisperStore();
        s.add("A", "A", Direction.INCOMING, "x", 1000, false);
        s.add("B", "B", Direction.INCOMING, "y", 3000, false);
        s.add("C", "C", Direction.INCOMING, "z", 2000, false);
        List<Conversation> r = s.recent();
        assertEquals("B", r.get(0).key);
        assertEquals("C", r.get(1).key);
        assertEquals("A", r.get(2).key);
    }

    @Test
    void roomCapEvictsOldest() {
        WhisperStore s = new WhisperStore();
        for (int i = 0; i < WhisperStore.MAX_ROOMS; i++) {
            s.add("u" + i, "u" + i, Direction.INCOMING, "m", i + 1, true); // lastActivity = i+1
        }
        assertEquals(WhisperStore.MAX_ROOMS, s.recent().size());

        s.add("new", "new", Direction.INCOMING, "m", 9_999_999, true); // 상한 초과
        assertEquals(WhisperStore.MAX_ROOMS, s.recent().size());
        assertNull(s.get("u0"), "가장 오래된 방이 제외되어야 함");
        assertNotNull(s.get("u1"), "그 외 방은 유지");
        assertNotNull(s.get("new"), "새 방은 유지");
    }

    @Test
    void trimKeepsMostRecent() {
        WhisperStore s = new WhisperStore();
        for (int i = 0; i < WhisperStore.MAX_MESSAGES + 10; i++) {
            s.add("가람", "가람", Direction.INCOMING, "m" + i, i, true);
        }
        Conversation c = s.get("가람");
        assertEquals(WhisperStore.MAX_MESSAGES, c.messages.size());
        assertEquals("m10", c.messages.get(0).text()); // 앞 10개 제거됨
        assertTrue(c.unread == 0); // 전부 muted
    }
}
