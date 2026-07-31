package kr.dongleland.core.features.chat;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Pattern;

/**
 * 채팅 타임스탬프 앞머리 — 만들기와 되떼기. <b>마인크래프트 클래스를 참조하지 않는다</b>:
 * 귓속말 파서가 원문을 보게 하는 부분이라 게임 없이 단위 테스트로 잠가둔다.
 */
final class ChatStamp {

    private static final DateTimeFormatter[] FORMATS = {
        DateTimeFormatter.ofPattern("HH:mm"),
        DateTimeFormatter.ofPattern("HH:mm:ss"),
        DateTimeFormatter.ofPattern("a h:mm"),
    };

    /** 우리가 붙이는 형태만 되떤다 — 서버가 붙인 {@code [서버]} 같은 태그는 건드리지 않는다. */
    private static final Pattern STAMP =
        Pattern.compile("^\\[(?:오전 |오후 |AM |PM )?\\d{1,2}:\\d{2}(?::\\d{2})?\\] ");

    private ChatStamp() {
    }

    /** "[14:59] " 같은 앞머리. format 은 0~2. */
    static String prefix(int format) {
        return "[" + LocalTime.now().format(FORMATS[Math.max(0, Math.min(2, format))]) + "] ";
    }

    /** 앞머리 하나만 제거(순수 함수). */
    static String strip(String text) {
        return text == null ? null : STAMP.matcher(text).replaceFirst("");
    }
}
