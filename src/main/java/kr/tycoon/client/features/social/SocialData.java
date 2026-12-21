package kr.tycoon.client.features.social;

import java.util.List;
import java.util.Map;

/**
 * 소셜 탭 상태(스레드 안전). HTTP 는 백그라운드에서 갱신하고, 렌더 스레드는 volatile
 * 스냅샷을 통째로 읽는다(부분 갱신으로 인한 불일치 방지). 액션 중 안내는 toast 로.
 */
public final class SocialData {

    public enum State { IDLE, LOADING, OK, ERROR }

    /** 친구/요청 항목. profileId(하이픈 있는 UUID 문자열) + 표시 이름. */
    public record Friend(String profileId, String name) {}

    /** 불변 스냅샷 — 한 번에 통째로 교체된다. */
    public static final class Snapshot {
        public final State state;
        public final List<Friend> friends;
        public final List<Friend> incoming;
        public final List<Friend> outgoing;
        public final boolean friendsEnabled;
        public final boolean acceptInvites;
        public final boolean prefsKnown;
        public final String message;

        public Snapshot(State state, List<Friend> friends, List<Friend> incoming,
                        List<Friend> outgoing, boolean friendsEnabled, boolean acceptInvites,
                        boolean prefsKnown, String message) {
            this.state = state;
            this.friends = friends;
            this.incoming = incoming;
            this.outgoing = outgoing;
            this.friendsEnabled = friendsEnabled;
            this.acceptInvites = acceptInvites;
            this.prefsKnown = prefsKnown;
            this.message = message;
        }

        static Snapshot empty(State s, String msg) {
            return new Snapshot(s, List.of(), List.of(), List.of(), false, false, false, msg);
        }
    }

    private volatile Snapshot snap = Snapshot.empty(State.IDLE, "");
    private volatile boolean busy;
    private volatile String toast = "";
    private volatile long toastUntil;
    private volatile long lastLoadMs;
    /** 친구 상태: 접속 중인 서버 표시명 + "online" | "away". */
    public record Presence(String server, String status) {}

    // 친구 프레즌스: 정규화된 uuid(하이픈 없는 소문자) → 상태. 없으면 오프라인.
    private volatile Map<String, Presence> presence = Map.of();

    public Snapshot get() {
        return snap;
    }

    public boolean busy() {
        return busy;
    }

    public long lastLoadMs() {
        return lastLoadMs;
    }

    public String toast() {
        return System.currentTimeMillis() < toastUntil ? toast : "";
    }

    void set(Snapshot s) {
        snap = s;
        if (s.state == State.OK) {
            lastLoadMs = System.currentTimeMillis();
        }
    }

    void setBusy(boolean b) {
        busy = b;
    }

    void setToast(String msg) {
        toast = msg == null ? "" : msg;
        toastUntil = System.currentTimeMillis() + 4000;
    }

    /** 친구 상태(오프라인이면 null). profileId 는 하이픈 유무 무관. */
    public Presence presenceOf(String profileId) {
        if (profileId == null) {
            return null;
        }
        return presence.get(profileId.replace("-", "").toLowerCase());
    }

    void setPresence(Map<String, Presence> p) {
        presence = p == null ? Map.of() : p;
    }
}
