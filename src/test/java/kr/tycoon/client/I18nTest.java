package kr.tycoon.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * 화면에 나가는 한국어 문자열마다 모든 언어 표에 번역이 있는지. 새 문구를 넣고 표를 안 고치면 여기서 깨진다.
 * 번역하면 안 되는 것(서버가 보내는 문장 패턴·서버 명령·로그)은 아래 제외 규칙으로 뺀다.
 */
class I18nTest {

    static final String[] LANGS = {"en", "ja", "de", "es", "pt"};
    /** 서버 문장 파싱·서버 명령·개발자용 예외 — 번역 대상 아님. */
    static final Set<String> SKIP_FILES = Set.of("WhisperParser.java", "ChatStamp.java", "I18n.java",
        "AgentMain.java", "CoreTransformer.java", "EmoteAnim.java", "WhisperService.java");
    static final Pattern LIT = Pattern.compile("\"((?:[^\"\\\\\\n]|\\\\.)*[가-힣](?:[^\"\\\\\\n]|\\\\.)*)\"");
    static final Pattern SKIP_LINE = Pattern.compile("^\\s*(//|\\*|/\\*)|CoreLog\\.|Pattern\\.compile");

    static Set<String> sourceKeys() throws Exception {
        Set<String> keys = new TreeSet<>();
        List<Path> files = new ArrayList<>();
        try (Stream<Path> s = Files.walk(Path.of("src/main/java"))) {
            s.filter(p -> p.toString().endsWith(".java"))
                .filter(p -> !SKIP_FILES.contains(p.getFileName().toString())).forEach(files::add);
        }
        for (Path p : files) {
            for (String line : Files.readAllLines(p)) {
                if (SKIP_LINE.matcher(line).find()) {
                    continue;
                }
                Matcher c = Pattern.compile("\\s//\\s").matcher(line);
                if (c.find() && line.substring(0, c.start()).chars().filter(ch -> ch == '"').count() % 2 == 0) {
                    line = line.substring(0, c.start());
                }
                Matcher m = LIT.matcher(line);
                while (m.find()) {
                    keys.add(JsonParser.parseString("\"" + m.group(1) + "\"").getAsString());
                }
            }
        }
        return keys;
    }

    @Test
    void everyKoreanStringHasEveryTranslation() throws Exception {
        Set<String> keys = sourceKeys();
        assertTrue(keys.size() > 100, "소스 스캔이 비었다: " + keys.size());
        for (String lang : LANGS) {
            Set<String> missing = new TreeSet<>(keys);
            missing.removeAll(I18n.table(lang).keySet());
            assertTrue(missing.isEmpty(), lang + ".json 에 없는 문구: " + missing);
            Set<String> stale = new TreeSet<>(I18n.table(lang).keySet());
            stale.removeAll(keys);
            assertTrue(stale.isEmpty(), lang + ".json 에 소스에 없는 문구: " + stale);
        }
    }

    @Test
    void formatPlaceholdersSurviveTranslation() {
        Pattern ph = Pattern.compile("%[0-9.]*[sdf]");
        for (String lang : LANGS) {
            I18n.table(lang).forEach((ko, tr) -> {
                List<String> a = ph.matcher(ko).results().map(r -> r.group()).toList();
                List<String> b = ph.matcher(tr).results().map(r -> r.group()).toList();
                assertEquals(a, b, lang + ": " + ko);
            });
        }
    }

    @Test
    void languageMapping() {
        assertEquals("ko", I18n.langOf("ko_kr"));
        assertEquals("ja", I18n.langOf("ja_jp"));
        assertEquals("de", I18n.langOf("de_at"));
        assertEquals("es", I18n.langOf("es_mx"));
        assertEquals("pt", I18n.langOf("pt_br"));
        assertEquals("en", I18n.langOf("en_gb"));
        assertEquals("en", I18n.langOf("fr_fr"));   // 지원 안 하는 언어 → 영어
        assertEquals("en", I18n.langOf(null));
        assertEquals("새로고침", I18n.tr("ko", "새로고침"));
        assertEquals("Refresh", I18n.tr("en", "새로고침"));
        assertEquals("更新", I18n.tr("ja", "새로고침"));
        assertEquals("없는 키", I18n.tr("de", "없는 키"));   // 표에 없으면 원문
    }
}
