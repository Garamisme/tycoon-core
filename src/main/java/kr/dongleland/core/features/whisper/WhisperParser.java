package kr.dongleland.core.features.whisper;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 채팅 라인 → 귓속말 도메인 이벤트 순수 변환기 (게임 의존 없음 → 단위 테스트 대상).
 * SPEC_WHISPER §3. 3종 라인을 인식하고 그 외는 {@link Ignored} 로 흘려보낸다.
 *
 * <ul>
 *   <li>귓속말: {@code 가람 → 나 | 내용} / {@code 나 → 가람 | 내용}</li>
 *   <li>이름 조회 응답: {@code 가람의 진짜 이름 Garamisme}</li>
 *   <li>전송 실패: {@code Can't find player with this name! (Garamisme)}</li>
 * </ul>
 */
public final class WhisperParser {

    private static final String SELF = "나";
    private static final char ARROW = '→'; // →

    private static final Pattern WHISPER = Pattern.compile("^(.+?) → (.+?) \\| (.*)$");
    private static final Pattern NAME_REVEAL = Pattern.compile("^(.+?)의 진짜 이름 (\\S+)$");
    private static final Pattern SEND_FAIL = Pattern.compile("^Can't find player with this name! \\((.+)\\)$");

    private WhisperParser() {
    }

    public sealed interface Parsed permits Whisper, NameReveal, SendFail, Ignored {
    }

    /** 귓속말 한 줄. partner = 상대 표시명, direction = 내 관점(수신/발신). */
    public record Whisper(String partner, Direction direction, String text) implements Parsed {
    }

    /** {@code /이름} 응답으로 학습한 한글 표시명 ↔ 영어 계정닉. */
    public record NameReveal(String korean, String english) implements Parsed {
    }

    /** 오프라인 상대 전송 실패. attemptedName = 서버가 보여준 이름(대조엔 미사용, 기록용). */
    public record SendFail(String attemptedName) implements Parsed {
    }

    /** 우리 관심 밖 라인. */
    public enum Ignored implements Parsed {
        INSTANCE
    }

    public static Parsed parse(String raw) {
        if (raw == null) {
            return Ignored.INSTANCE;
        }
        // 앞쪽 공백만 제거한다. 빈 본문 귓속말("나 → 가람 | ")의 구분자 뒤 공백은 보존해야 매칭된다.
        String s = raw.stripLeading();

        if (s.indexOf(ARROW) >= 0) {
            Matcher m = WHISPER.matcher(s);
            if (m.matches()) {
                String from = m.group(1);
                String to = m.group(2);
                String text = m.group(3);
                if (SELF.equals(to)) {
                    return new Whisper(from, Direction.INCOMING, text);
                }
                if (SELF.equals(from)) {
                    return new Whisper(to, Direction.OUTGOING, text);
                }
                return Ignored.INSTANCE; // 제3자 형식 — 정상 플레이에선 안 옴
            }
        }

        if (s.contains("의 진짜 이름 ")) {
            Matcher m = NAME_REVEAL.matcher(s);
            if (m.matches()) {
                return new NameReveal(m.group(1), m.group(2));
            }
        }

        if (s.startsWith("Can't find player")) {
            Matcher m = SEND_FAIL.matcher(s);
            if (m.matches()) {
                return new SendFail(m.group(1));
            }
        }

        return Ignored.INSTANCE;
    }
}
