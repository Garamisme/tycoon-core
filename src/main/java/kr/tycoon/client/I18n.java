package kr.tycoon.client;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;

/**
 * 게임 언어를 따르는 번역. <b>한국어 원문이 곧 키</b>다: {@code tr("새로고침")} → 일본어면 ja.json["새로고침"].
 * 지원: 한국어(원문)·영어·일본어·독일어·스페인어·포르투갈어. 그 밖의 언어는 영어.
 * 표는 jar 의 {@code /tycoon-lang/<코드>.json}. 번역이 빠진 키는 영어 → 원문 순으로 떨어진다
 * ({@code I18nTest} 가 모든 한국어 문자열에 표마다 항목이 있는지 검사한다).
 *
 * <p>매 호출마다 게임 언어를 본다 — 옵션에서 언어를 바꾸면 다음 프레임부터 바로 바뀐다.
 * 그래서 화면은 문자열을 미리 번역해 두지 말고 그릴 때 {@code tr} 을 부른다.
 */
public final class I18n {

    private static final Map<String, Map<String, String>> TABLES = new HashMap<>();
    private static String lastMc = null;
    private static String lang = "en";

    private I18n() {
    }

    /** 마인크래프트 언어 코드(ko_kr, pt_br …) → 우리 표 코드. 모르는 언어는 영어. */
    public static String langOf(String mcCode) {
        if (mcCode == null) {
            return "en";
        }
        String p = mcCode.toLowerCase();
        int u = p.indexOf('_');
        p = u < 0 ? p : p.substring(0, u);
        return switch (p) {
            case "ko", "ja", "de", "es", "pt" -> p;
            default -> "en";
        };
    }

    /** 지금 게임 언어의 표 코드. 게임이 아직 안 떴으면(테스트 등) 영어. */
    public static String lang() {
        String mc = null;
        try {
            Minecraft m = Minecraft.getInstance();
            if (m != null && m.getLanguageManager() != null) {
                mc = m.getLanguageManager().getSelected();
            }
        } catch (Throwable ignore) {
            // 게임 밖(단위 테스트) — 기본값
        }
        if (mc != null && !mc.equals(lastMc)) {
            lastMc = mc;
            lang = langOf(mc);
        }
        return lang;
    }

    public static String tr(String ko) {
        return tr(lang(), ko);
    }

    /** {@code String.format} 틀 번역: {@code tr("%s명", n)}. */
    public static String tr(String ko, Object... args) {
        return String.format(tr(ko), args);
    }

    static String tr(String lang, String ko) {
        if (ko == null || lang.equals("ko")) {
            return ko;
        }
        String v = table(lang).get(ko);
        if (v == null && !lang.equals("en")) {
            v = table("en").get(ko);
        }
        return v == null ? ko : v;
    }

    static synchronized Map<String, String> table(String lang) {
        return TABLES.computeIfAbsent(lang, I18n::load);
    }

    private static Map<String, String> load(String lang) {
        try (InputStream in = I18n.class.getResourceAsStream("/tycoon-lang/" + lang + ".json")) {
            if (in == null) {
                return Map.of();
            }
            Map<String, String> m = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                new TypeToken<Map<String, String>>() { }.getType());
            return m == null ? Map.of() : m;
        } catch (Exception e) {
            CoreLog.error("lang table load failed: " + lang, e);
            return Map.of();
        }
    }
}
