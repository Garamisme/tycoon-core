package kr.tycoon.client.features.whisper;

import kr.tycoon.client.I18n;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import kr.tycoon.client.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * 귓속말 기능의 두뇌 (SPEC_WHISPER §4~5). H11이 넘긴 채팅 라인을 파싱해 저장소·매핑에 반영하고,
 * 화면이 요청한 전송을 대신 실행한다. 모든 진입점은 {@code static synchronized} — 렌더 스레드 단일
 * 접근을 가정하되 방어적으로 직렬화한다. 실패는 전부 로그 후 삼킨다(바닐라가 이긴다).
 */
public final class WhisperService {

    private static final long PENDING_WINDOW_MS = 5000;
    private static final String FAIL_LINE = "전송 실패 — 상대가 접속 중이 아님";
    private static final String UNSAFE_LINE = "전송 불가 — 대상 이름에 공백/특수문자가 있음";

    // 자동 /이름 조회 레이트 리밋(자가 스팸 → 서버 킥 방지).
    private static final int LOOKUP_MAX_PER_WINDOW = 10;
    private static final long LOOKUP_WINDOW_MS = 60_000;

    private static final WhisperStore STORE = new WhisperStore();
    private static final NameRegistry NAMES = new NameRegistry();
    private static final Deque<Pending> PENDING = new ArrayDeque<>();
    private static final Set<String> NAME_LOOKUPS = new HashSet<>();
    private static final Deque<Long> LOOKUP_TIMES = new ArrayDeque<>();

    private static volatile String openKey; // 지금 화면 B로 보고 있는 방(안읽음 억제/추적)
    private static boolean loaded = false;

    private record Pending(String roomKey, String sentName, long time) {
    }

    private WhisperService() {
    }

    public static WhisperStore store() {
        return STORE;
    }

    public static NameRegistry names() {
        return NAMES;
    }

    private static synchronized void ensureLoaded() {
        if (!loaded) {
            loaded = true;
            NAMES.load();
        }
    }

    /** 화면 B 진입/이탈 시 호출 — 열려 있는 방의 안읽음을 억제·리셋한다. */
    public static synchronized void setOpen(String key) {
        openKey = key;
        if (key != null) {
            STORE.clearUnread(key);
        }
    }

    public static synchronized void clearOpen(String key) {
        if (Objects.equals(openKey, key)) {
            openKey = null;
        }
    }

    /** H11 진입점. */
    public static synchronized void onChatLine(String raw) {
        ensureLoaded();
        long now = System.currentTimeMillis();
        switch (WhisperParser.parse(raw)) {
            case WhisperParser.Whisper w -> handleWhisper(w, now);
            case WhisperParser.NameReveal nr -> handleNameReveal(nr);
            case WhisperParser.SendFail sf -> handleSendFail(sf, now);
            case WhisperParser.Ignored ignored -> {
            }
        }
    }

    private static void handleWhisper(WhisperParser.Whisper w, long now) {
        String partner = w.partner();
        if (w.direction() == Direction.OUTGOING) {
            reconcileEcho(partner); // 발신 이름과 에코 이름이 다르면 동일 인물 학습·통합
        }
        String key = NAMES.identityKey(partner);
        boolean muted = Objects.equals(openKey, key);
        STORE.add(key, NAMES.displayFor(key), w.direction(), w.text(), now, muted);

        // 미지의 한글 상대 → 영어 닉 자동 학습(세션당 1회). 이후 영어 라인이 이 방으로 합쳐진다.
        if (NameRegistry.isKorean(partner) && NAMES.englishFor(partner) == null) {
            dispatchNameLookup(partner);
        }
    }

    private static void handleNameReveal(WhisperParser.NameReveal nr) {
        boolean isNew = NAMES.register(nr.korean(), nr.english());
        String key = NAMES.identityKey(nr.korean()); // 이제 영어 소문자
        // 한글 임시 방 + 영어 방을 정체 키로 통합, 표시는 한글로.
        STORE.merge(nr.korean(), key, NAMES.displayFor(key));
        if (Objects.equals(openKey, nr.korean()) || Objects.equals(openKey, key)) {
            openKey = key;
        }
        if (isNew) {
            NAMES.save();
        }
    }

    private static void handleSendFail(WhisperParser.SendFail sf, long now) {
        Pending pd = latestPending(now);
        if (pd != null) {
            STORE.addSystem(pd.roomKey(), FAIL_LINE, now);
        }
    }

    /** 발신 이름과 에코 이름이 다르면(한/영) 동일 인물로 등록하고 방을 정체 키로 통합. */
    private static void reconcileEcho(String echoPartner) {
        Pending pd = latestPending(System.currentTimeMillis());
        if (pd == null || pd.sentName().equalsIgnoreCase(echoPartner)) {
            return; // 같은 이름(대소문자 무시) → 통합 불필요
        }
        boolean learned = false;
        if (NameRegistry.isKorean(echoPartner) && !NameRegistry.isKorean(pd.sentName())) {
            learned = NAMES.register(echoPartner, pd.sentName()); // 영어로 보냈는데 한글 에코
        } else if (NameRegistry.isKorean(pd.sentName()) && !NameRegistry.isKorean(echoPartner)) {
            learned = NAMES.register(pd.sentName(), echoPartner); // 한글로 보냈는데 영어 에코
        }
        String key = NAMES.identityKey(echoPartner);
        if (!pd.roomKey().equals(key)) {
            STORE.merge(pd.roomKey(), key, NAMES.displayFor(key));
            if (Objects.equals(openKey, pd.roomKey())) {
                openKey = key;
            }
        }
        if (learned) {
            NAMES.save();
        }
    }

    /**
     * 화면 B의 전송. roomKey = 대화방 키(표시명). {@code /w} 는 한글·영어 모두 받으므로 키를 그대로 보낸다.
     * 화면 반영은 서버 에코 도착 시(낙관적 추가 안 함).
     */
    public static synchronized void send(String roomKey, String text) {
        if (text == null) {
            return;
        }
        String msg = text.strip();
        if (msg.isEmpty()) {
            return;
        }
        // 대상 이름에 공백/특수문자가 있으면 /w 가 첫 토큰까지만 대상으로 잘라 오배송된다 → 차단(보안).
        if (unsafeName(roomKey)) {
            STORE.addSystem(roomKey, UNSAFE_LINE, System.currentTimeMillis());
            return;
        }
        ClientPacketListener conn = connection();
        if (conn == null) {
            CoreLog.error("whisper send skipped: no connection", null);
            return;
        }
        try {
            conn.sendCommand("w " + roomKey + " " + msg);
        } catch (Throwable t) {
            CoreLog.error("whisper send failed", t);
            return;
        }
        long now = System.currentTimeMillis();
        prune(now);
        PENDING.addLast(new Pending(roomKey, roomKey, now));
    }

    /** 대상으로 안전하게 {@code /w} 에 넘길 수 있는 이름인지(공백·구분자·제어문자 없음). */
    public static boolean sendable(String name) {
        return !unsafeName(name);
    }

    private static boolean unsafeName(String s) {
        if (s == null || s.isEmpty()) {
            return true;
        }
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (Character.isWhitespace(c) || c == '|' || c == '→' || c < 0x20) {
                return true;
            }
        }
        return false;
    }

    /**
     * 새 대화방을 열 때의 정체 키. 이미 아는 매핑이 있으면 기존 방으로 접힌다.
     * 한글 표시명을 아직 모르면 {@code /이름}을 조회해 영어 방과 통합되게 한다(한글/영어 입력 모두).
     */
    public static synchronized String canonicalKey(String enteredName) {
        ensureLoaded();
        String key = NAMES.identityKey(enteredName);
        if (!NameRegistry.isKorean(NAMES.displayFor(key))) {
            dispatchNameLookup(enteredName); // 한글 표시명을 아직 모름 → 학습 시도
        }
        WhisperStore.Conversation c = STORE.get(key);
        if (c != null) {
            c.displayName = NAMES.displayFor(key); // 기존 방을 열면 표시명 최신화
        }
        return key;
    }

    /** 조회를 트리거하지 않는 정체 키 해석(렌더 루프의 병합 추적용). */
    public static synchronized String resolveKey(String name) {
        return NAMES.identityKey(name);
    }

    private static void dispatchNameLookup(String name) {
        if (unsafeName(name) || NAME_LOOKUPS.contains(name)) {
            return; // 이름이 안전하지 않거나 이미 조회함(세션당 1회)
        }
        long now = System.currentTimeMillis();
        pruneLookups(now);
        if (LOOKUP_TIMES.size() >= LOOKUP_MAX_PER_WINDOW) {
            return; // 레이트 리밋: 다수 이름 귓속말 폭주로 인한 자가 명령 스팸 차단
        }
        ClientPacketListener conn = connection();
        if (conn == null) {
            return;
        }
        try {
            conn.sendCommand("이름 " + name);   // 서버 명령 — 번역 금지
            NAME_LOOKUPS.add(name);
            LOOKUP_TIMES.addLast(now);
        } catch (Throwable t) {
            CoreLog.error("name lookup dispatch failed", t);
        }
    }

    private static Pending latestPending(long now) {
        prune(now);
        return PENDING.peekLast();
    }

    private static void prune(long now) {
        while (!PENDING.isEmpty() && now - PENDING.peekFirst().time() > PENDING_WINDOW_MS) {
            PENDING.pollFirst();
        }
    }

    private static void pruneLookups(long now) {
        while (!LOOKUP_TIMES.isEmpty() && now - LOOKUP_TIMES.peekFirst() > LOOKUP_WINDOW_MS) {
            LOOKUP_TIMES.pollFirst();
        }
    }

    private static ClientPacketListener connection() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return null;
        }
        return mc.player.connection;
    }
}
