package kr.dongleland.core.features.whisper;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 상대별 대화 저장소 (세션 메모리, 게임 의존 없음 → 단위 테스트 대상). SPEC_WHISPER §4.
 * key = 정규 키(§4-1: 영어 닉을 알면 한글 표시명, 모르면 등장한 이름 그대로). 렌더 스레드에서만
 * 접근되지만 방어적으로 모든 접근을 synchronized 처리한다.
 */
public final class WhisperStore {

    public static final int MAX_MESSAGES = 200;
    /** 대화방 개수 상한. 초과 시 가장 오래된(활동 시각 최소) 방을 제외 — 무제한 증가로 인한 클라 DoS 차단. */
    public static final int MAX_ROOMS = 100;

    /** 한 상대와의 대화방. */
    public static final class Conversation {
        public String key;
        public String displayName;
        public final List<WhisperMessage> messages = new ArrayList<>();
        public int unread;
        public long lastActivity;

        Conversation(String key, String displayName) {
            this.key = key;
            this.displayName = displayName;
        }

        public WhisperMessage last() {
            return messages.isEmpty() ? null : messages.get(messages.size() - 1);
        }
    }

    private final Map<String, Conversation> rooms = new LinkedHashMap<>();

    public synchronized Conversation getOrCreate(String key, String displayName) {
        Conversation c = rooms.get(key);
        if (c == null) {
            c = new Conversation(key, displayName != null ? displayName : key);
            rooms.put(key, c);
            evictIfOverCap(key);
        } else if (displayName != null) {
            c.displayName = displayName;
        }
        return c;
    }

    /** 상한 초과 시 방금 만든 방(keepKey)을 제외하고 가장 오래된 방 하나를 제거한다. */
    private void evictIfOverCap(String keepKey) {
        if (rooms.size() <= MAX_ROOMS) {
            return;
        }
        String oldest = null;
        long oldestTime = Long.MAX_VALUE;
        for (Conversation c : rooms.values()) {
            if (c.key.equals(keepKey)) {
                continue;
            }
            if (c.lastActivity < oldestTime) {
                oldestTime = c.lastActivity;
                oldest = c.key;
            }
        }
        if (oldest != null) {
            rooms.remove(oldest);
        }
    }

    public synchronized Conversation get(String key) {
        return rooms.get(key);
    }

    /** 수신/발신 라인 추가. muted = 지금 이 방을 보고 있어 안읽음을 올리지 않는 경우. */
    public synchronized void add(String key, String displayName, Direction dir, String text, long now, boolean muted) {
        Conversation c = getOrCreate(key, displayName);
        c.messages.add(new WhisperMessage(dir, text, now));
        trim(c);
        c.lastActivity = now;
        if (dir == Direction.INCOMING && !muted) {
            c.unread++;
        }
    }

    /** 방이 이미 있을 때만 시스템 안내 라인 추가(없으면 no-op). */
    public synchronized void addSystem(String key, String text, long now) {
        Conversation c = rooms.get(key);
        if (c == null) {
            return;
        }
        c.messages.add(new WhisperMessage(Direction.SYSTEM, text, now));
        trim(c);
        c.lastActivity = now;
    }

    /** fromKey 대화방을 toKey 로 합친다(§4-1). 메시지는 시각순 병합, unread 합산. */
    public synchronized void merge(String fromKey, String toKey, String toDisplay) {
        if (fromKey.equals(toKey)) {
            if (toDisplay != null) {
                Conversation c = rooms.get(toKey);
                if (c != null) {
                    c.displayName = toDisplay;
                }
            }
            return;
        }
        Conversation from = rooms.remove(fromKey);
        Conversation to = rooms.get(toKey);
        if (from == null) {
            if (to != null && toDisplay != null) {
                to.displayName = toDisplay;
            }
            return;
        }
        if (to == null) {
            from.key = toKey;
            if (toDisplay != null) {
                from.displayName = toDisplay;
            }
            rooms.put(toKey, from);
            return;
        }
        to.messages.addAll(from.messages);
        to.messages.sort(Comparator.comparingLong(WhisperMessage::timeMillis));
        trim(to);
        to.unread += from.unread;
        to.lastActivity = Math.max(to.lastActivity, from.lastActivity);
        if (toDisplay != null) {
            to.displayName = toDisplay;
        }
    }

    /** 최근 활동 내림차순. */
    public synchronized List<Conversation> recent() {
        List<Conversation> list = new ArrayList<>(rooms.values());
        list.sort(Comparator.comparingLong((Conversation c) -> c.lastActivity).reversed());
        return list;
    }

    public synchronized int totalUnread() {
        int t = 0;
        for (Conversation c : rooms.values()) {
            t += c.unread;
        }
        return t;
    }

    public synchronized void clearUnread(String key) {
        Conversation c = rooms.get(key);
        if (c != null) {
            c.unread = 0;
        }
    }

    private void trim(Conversation c) {
        while (c.messages.size() > MAX_MESSAGES) {
            c.messages.remove(0);
        }
    }
}
