package kr.tycoon.client.features.macro;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.KeyMods;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;

/**
 * 단축어(매크로) — 저장해 둔 <b>한 줄</b>을 눌러서 보낸다. 여러 줄 시퀀스는 없다.
 *
 * <p><b>ASM 훅을 새로 만들지 않는다.</b> 바닐라 {@code ChatScreen.handleChatInput} 이 하는 일
 * (다듬기 → 슬래시면 {@code sendCommand}, 아니면 {@code sendChat})을 그대로 부를 뿐이다.
 * 메시지 생성·서명 경로에는 개입하지 않는다(HOOKS.md 규칙 9). 귓속말이 이미 같은 공개 API를 쓴다.
 *
 * <p>연타 보호: 바닐라 서버의 채팅 스팸 임계는 메시지당 +20 / 상한 200 / 초당 20 회복이라
 * <b>연속 10회면 킥</b>(disconnect.spam)이다. 키를 누르고 있거나 버튼을 난타해도 그 선에
 * 닿지 않도록 전송 간 최소 간격을 둔다.
 */
public final class MacroController {

    /** 저장 상한. 허브 목록은 스크롤되므로 화면 크기와는 무관하다(유저 요청으로 10→30). */
    public static final int MAX = 30;
    /** 바닐라 {@code StringUtil.trimChatMessage} 와 같은 상한. */
    public static final int MAX_LEN = 256;
    /** 전송 간 최소 간격(ms). 스팸 킥까지 여유가 크게 남는 값. */
    private static final long COOLDOWN_MS = 500;

    private static long lastSend;

    private MacroController() {
    }

    public static List<Config.Macro.Entry> list() {
        return Config.get().macro.list;
    }

    /**
     * H1(키 누름)에서 호출. 지정 키가 일치하는 첫 단축어를 보내고 이벤트를 소비한다.
     * 같은 키를 여러 단축어에 지정했다면 목록에서 위에 있는 것이 이긴다.
     */
    public static boolean tryRun(KeyEvent event) {
        if (event == null) {
            return false;
        }
        for (Config.Macro.Entry e : list()) {
            if (matches(e, event)) {
                run(e);
                return true;
            }
        }
        return false;
    }

    /**
     * 이 단축어의 지정 키가 지금 눌린 키인가. 미지정·해석 불가는 항상 false.
     *
     * <p>조합키까지 <b>정확히</b> 일치해야 한다 — {@code Ctrl+G} 로 지정했으면 G 만 눌렀을 때는
     * 안 나가고, 조합 없이 지정했으면 Ctrl 을 누른 채로는 안 나간다. 그래야 같은 키에 여러
     * 단축어를 조합만 바꿔 걸 수 있다. (CapsLock·NumLock 은 {@code KeyMods} 가 걸러낸다.)
     */
    private static boolean matches(Config.Macro.Entry e, KeyEvent event) {
        InputConstants.Key k = parse(e.key);
        return k != null
            && k.getType() == McCompat.keyboardType()
            && k.getValue() == event.key()
            && KeyMods.matches(e.mods, event.modifiers());
    }

    /** 저장 문자열({@code key.keyboard.g}) → 키. 미지정·형식 오류는 null. */
    public static InputConstants.Key parse(String saved) {
        if (saved == null || saved.isBlank()) {
            return null;
        }
        try {
            InputConstants.Key k = InputConstants.getKey(saved);
            return k == null || k.equals(InputConstants.UNKNOWN) ? null : k;
        } catch (Throwable t) {
            return null;
        }
    }

    public static boolean run(Config.Macro.Entry e) {
        return e != null && send(e.text);
    }

    /**
     * 한 줄을 보낸다. 바닐라 채팅 입력과 같은 판정: 슬래시로 시작하면 명령, 아니면 채팅.
     *
     * @return 실제로 보냈으면 true (빈 줄·연타 차단·미접속이면 false)
     */
    public static boolean send(String raw) {
        String s = normalize(raw);
        if (s.isEmpty() || s.equals("/")) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return false;
        }
        ClientPacketListener conn = mc.player.connection;
        if (conn == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - lastSend < COOLDOWN_MS) {
            return false;
        }
        lastSend = now;
        try {
            if (s.charAt(0) == '/') {
                conn.sendCommand(s.substring(1));
            } else {
                conn.sendChat(s);
            }
            return true;
        } catch (Throwable t) {
            CoreLog.error("macro send failed", t);
            return false;
        }
    }

    /**
     * 서버가 받아 주는 형태로 다듬는다 — 공백 정리, 채팅에 못 쓰는 문자 제거(§·제어문자),
     * 256자 컷. 바닐라도 같은 순서로 다듬고, 걸러내지 않으면 서버가 연결을 끊는다.
     */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(raw.length());
        boolean space = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c)) {
                space = !sb.isEmpty(); // 앞쪽 공백은 버리고, 이어지는 공백은 하나로
                continue;              // 줄바꿈·탭도 여기서 공백 하나가 된다
            }
            if (c == '§' || c < ' ' || c == 127) {
                continue; // 서버가 거부하는 문자 (§ 서식 코드·제어문자)
            }
            if (space) {
                sb.append(' ');
                space = false;
            }
            sb.append(c);
        }
        if (sb.length() <= MAX_LEN) {
            return sb.toString();
        }
        // 서로게이트 쌍 한가운데를 자르면 깨진 문자가 실린다.
        int cut = Character.isHighSurrogate(sb.charAt(MAX_LEN - 1)) ? MAX_LEN - 1 : MAX_LEN;
        return sb.substring(0, cut);
    }
}
