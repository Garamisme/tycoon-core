package kr.tycoon.client.features.macro;

import java.util.ArrayList;
import java.util.List;

/**
 * 단축어(매크로). 항목 하나 = <b>한 줄</b>이고, 지정 키를 누르거나 목록에서 누르면 그 줄을
 * 바닐라 채팅 전송 경로로 그대로 보낸다(슬래시로 시작하면 명령). 여러 줄 시퀀스는 없다.
 *
 * <p>모드가 아니라 허브 사이드바의 한 섹션이다 — 켜고 끄는 대상이 아니라 저장해 둔 목록이라서.
 */
public final class MacroConfig {
    /** 최대 {@code MacroController.MAX} 개. */
    public List<Entry> list = new ArrayList<>();

    /** 단축어 하나. {@code key} 는 {@code key.keyboard.g} 형식(미지정이면 빈 문자열). */
    public static final class Entry {
        public String name = "";
        public String text = "";
        public String key = "";
        /**
         * 조합키(GLFW 수식키 비트). 0 = 조합 없음.
         *
         * <p>단축어는 <b>바닐라 조작 설정에 등록되지 않는</b> 우리 전용 기능이라 조합키를
         * 둘 수 있다. 모듈 키들은 바닐라 매핑을 공유하므로 단일 키만 받는다.
         */
        public int mods = 0;
    }

    public void normalize() {
        if (list == null) {
            list = new ArrayList<>();
            return;
        }
        // 손상된 항목(내용 없음)은 목록에서 뺀다 — 누르면 아무 일도 안 하는 줄이 남지 않게.
        list.removeIf(e -> e == null || e.text == null || e.text.isBlank());
        for (Entry e : list) {
            if (e.name == null) {
                e.name = "";
            }
            if (e.key == null) {
                e.key = "";
            }
        }
    }
}
