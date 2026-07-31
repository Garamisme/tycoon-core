package kr.dongleland.core.features.whisper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import kr.dongleland.core.CoreLog;

/**
 * 한글 표시명 ↔ 영어 계정닉 매핑 (SPEC_WHISPER §4-1). 동일 인물이 여러 이름(한글/영어, 대소문자
 * 차이)으로 등장해도 <b>1명당 1개의 대화방</b>이 되게 한다.
 *
 * <p>핵심: 마인크래프트 계정닉은 대소문자 무시 유일값이므로 <b>영어 계정닉의 소문자형을 정체 키</b>로
 * 삼는다. 영어를 아직 모르는 한글 이름은 임시로 한글 자체를 키로 쓰다가, {@code /이름} 학습 시
 * 영어 키로 병합한다. 표시는 한글을 알면 한글, 아니면 서버가 보여준 케이스의 영어.
 */
public final class NameRegistry {

    private static final Type MAP_TYPE = new TypeToken<Map<String, String>>() {
    }.getType();

    private final Map<String, String> koreanToEnglish = new HashMap<>();      // 한글 → 영어(서버 케이스)
    private final Map<String, String> englishLowerToKorean = new HashMap<>(); // 영어(소문자) → 한글
    private final Map<String, String> englishLowerToDisplay = new HashMap<>();// 영어(소문자) → 보기 좋은 케이스

    /** 첫 글자가 한글 음절이면 한글 표시명으로 간주. */
    public static boolean isKorean(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        char c = s.charAt(0);
        return c >= '가' && c <= '힣';
    }

    /** 한글 ↔ 영어 매핑 등록. 새로 알게 됐으면 true(→ 저장 트리거). */
    public synchronized boolean register(String korean, String english) {
        if (korean == null || english == null || korean.isBlank() || english.isBlank()) {
            return false;
        }
        String prev = koreanToEnglish.put(korean, english);
        englishLowerToKorean.put(english.toLowerCase(Locale.ROOT), korean);
        noteEnglish(english);
        return prev == null || !prev.equals(english);
    }

    /** 영어 이름의 "보기 좋은 케이스"를 기록(대문자 포함형을 선호). */
    public synchronized void noteEnglish(String english) {
        if (english == null || english.isBlank() || isKorean(english)) {
            return;
        }
        String lo = english.toLowerCase(Locale.ROOT);
        String cur = englishLowerToDisplay.get(lo);
        if (cur == null || (hasUpper(english) && !hasUpper(cur))) {
            englishLowerToDisplay.put(lo, english);
        }
    }

    /**
     * 이름 → 정체 키. 영어를 알면 영어 소문자, 모르면 (한글 그대로 임시) 또는 (영어 소문자).
     * 영어 이름을 넘기면 케이스도 함께 기록한다.
     */
    public synchronized String identityKey(String name) {
        if (name == null || name.isBlank()) {
            return name;
        }
        if (isKorean(name)) {
            String eng = koreanToEnglish.get(name);
            return eng != null ? eng.toLowerCase(Locale.ROOT) : name;
        }
        noteEnglish(name);
        return name.toLowerCase(Locale.ROOT);
    }

    /** 정체 키 → 표시명. 한글을 알면 한글, 아니면 서버 케이스의 영어, 최후엔 키 그대로. */
    public synchronized String displayFor(String key) {
        if (key == null) {
            return null;
        }
        if (isKorean(key)) {
            return key;
        }
        String kor = englishLowerToKorean.get(key);
        if (kor != null) {
            return kor;
        }
        String disp = englishLowerToDisplay.get(key);
        return disp != null ? disp : key;
    }

    /** 이 정체 키에 대응하는 한글 표시명을 아는가. */
    public synchronized boolean hasKorean(String key) {
        return key != null && !isKorean(key) && englishLowerToKorean.containsKey(key);
    }

    /** 한글 표시명에 대응하는 영어 닉(모르면 null). */
    public synchronized String englishFor(String korean) {
        return koreanToEnglish.get(korean);
    }

    private static boolean hasUpper(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (Character.isUpperCase(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    public synchronized void load() {
        Path file = file();
        try {
            if (Files.exists(file)) {
                Map<String, String> loaded = new Gson().fromJson(Files.readString(file), MAP_TYPE);
                if (loaded != null) {
                    koreanToEnglish.clear();
                    englishLowerToKorean.clear();
                    englishLowerToDisplay.clear();
                    for (Map.Entry<String, String> e : loaded.entrySet()) {
                        if (e.getKey() != null && e.getValue() != null) {
                            koreanToEnglish.put(e.getKey(), e.getValue());
                            englishLowerToKorean.put(e.getValue().toLowerCase(Locale.ROOT), e.getKey());
                            noteEnglish(e.getValue());
                        }
                    }
                    CoreLog.info("whisper name map loaded (" + koreanToEnglish.size() + " entries)");
                }
            }
        } catch (Throwable t) {
            CoreLog.error("whisper name map load failed, using empty map", t);
        }
    }

    public synchronized void save() {
        Path file = file();
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(koreanToEnglish));
        } catch (Throwable t) {
            CoreLog.error("whisper name map save failed", t);
        }
    }

    private static Path file() {
        return CoreLog.baseDir().resolve("whisper_names.json");
    }
}
