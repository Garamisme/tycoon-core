package kr.tycoon.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.function.BiConsumer;
import java.util.function.Function;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.locale.Language;
import net.minecraft.resources.Identifier;

/**
 * 타이쿤 클라이언트 기능 키를 바닐라 조작 설정에 <b>타이쿤 클라이언트 기능</b> 카테고리로 등록해 리바인딩 가능하게 한다.
 * 퀵메뉴만 기본 C, 나머지(계산기·타이머·귓속말·프리뷰 카메라)는 <b>기본 미지정</b>.
 *
 * <p>agent는 Options 로드(options.txt) 이후에야 게임 스레드에 진입하므로, 바닐라의 키 저장에
 * 의존하지 않고 <b>우리 mod_config.json 에 바인딩을 영속화</b>한다: 등록 시 config 값을 적용하고,
 * 매 틱 변경을 감지해 config에 반영한다.
 */
public final class KeyBindings {

    private static final Identifier CATEGORY_ID = Identifier.fromNamespaceAndPath("tycoon", "client");
    private static final String CATEGORY_LANG_KEY = CATEGORY_ID.toLanguageKey("key.category");
    private static final String CATEGORY_LABEL = "타이쿤 클라이언트 기능";
    private static final int UNBOUND = InputConstants.UNKNOWN.getValue();
    private static final int GLFW_KEY_C = 67;
    private static final int GLFW_KEY_RIGHT_SHIFT = 344;
    private static final int GLFW_KEY_Z = 90;
    private static final int GLFW_KEY_B = 66;

    /**
     * 하나의 리바인딩 가능 키. config 필드 read/write 를 람다로 들고 있어 저장을 공통화한다.
     * {@code id} 는 허브에서 찾을 이름 — <b>모듈 id 와 같게</b> 둔다(모듈 없는 키는 자체 이름).
     */
    private static final class Bind {
        final String id;
        final String label;
        final int defaultKey;
        final Function<Config, String> read;
        final BiConsumer<Config, String> write;
        KeyMapping mapping;
        String lastSave = "";

        Bind(String id, String label, int defaultKey,
             Function<Config, String> read, BiConsumer<Config, String> write) {
            this.id = id;
            this.label = label;
            this.defaultKey = defaultKey;
            this.read = read;
            this.write = write;
        }
    }

    private static final Bind QUICKMENU = new Bind("quickmenu", "퀵메뉴 열기", GLFW_KEY_C,
        c -> c.keys.quickmenu, (c, v) -> c.keys.quickmenu = v);
    private static final Bind SETTINGS = new Bind("settings", "클라이언트 허브", GLFW_KEY_RIGHT_SHIFT,
        c -> c.keys.settings, (c, v) -> c.keys.settings = v);
    private static final Bind CAMERA = new Bind("camera", "프리뷰 카메라", UNBOUND,
        c -> c.keys.photoToggle, (c, v) -> c.keys.photoToggle = v);
    private static final Bind CALC = new Bind("calc", "계산기 열기", UNBOUND,
        c -> c.keys.calc, (c, v) -> c.keys.calc = v);
    private static final Bind TIMER = new Bind("timer", "타이머 열기", UNBOUND,
        c -> c.keys.timer, (c, v) -> c.keys.timer = v);
    private static final Bind WHISPER = new Bind("whisper", "귓속말 열기", UNBOUND,
        c -> c.keys.whisper, (c, v) -> c.keys.whisper = v);
    private static final Bind MACRO = new Bind("macro", "단축어 열기", UNBOUND,
        c -> c.keys.macro, (c, v) -> c.keys.macro = v);
    // 타이머 모듈의 키(타이머 열기)와 별개 — 창을 열지 않고 마지막에 쓴 설정으로 바로 하나 더 건다.
    private static final Bind TIMER_RECENT = new Bind("timer_recent", "최근 타이머 시작", UNBOUND,
        c -> c.keys.timerRecent, (c, v) -> c.keys.timerRecent = v);
    private static final Bind AUTOSPRINT = new Bind("autosprint", "자동 달리기 토글", UNBOUND,
        c -> c.keys.autoSprint, (c, v) -> c.keys.autoSprint = v);
    private static final Bind ELYTRA_SWAP = new Bind("elytraswap", "겉날개 ↔ 흉갑 바꾸기", UNBOUND,
        c -> c.keys.elytraSwap, (c, v) -> c.keys.elytraSwap = v);
    // 이모트: E4 는 카탈로그 순서대로 하나씩 재생(임시). E5 에서 같은 키가 이모트 휠을 연다.
    private static final Bind EMOTE = new Bind("emote", "이모트", GLFW_KEY_B,
        c -> c.keys.emote, (c, v) -> c.keys.emote = v);
    private static final Bind BRIGHTNESS = new Bind("brightness", "밝기 조절 토글", UNBOUND,
        c -> c.keys.brightness, (c, v) -> c.keys.brightness = v);
    private static final Bind INV_HOLD = new Bind("inventory", "인벤토리 HUD (홀드)", UNBOUND,
        c -> c.keys.invHold, (c, v) -> c.keys.invHold = v);
    // 포토 모드에서 골든아워·야경을 빠르게 오가라고 둔 키(어디서든 동작).
    private static final Bind TIME_PRESET = new Bind("time", "시간 프리셋 순환", UNBOUND,
        c -> c.keys.timePreset, (c, v) -> c.keys.timePreset = v);
    // 줌은 '누르고 있는 동안' 동작한다(토글 아님). 바닐라 조작 설정에 노출해 리바인딩 가능.
    private static final Bind ZOOM = new Bind("zoom", "줌 (홀드)", GLFW_KEY_Z,
        c -> c.keys.zoom, (c, v) -> c.keys.zoom = v);
    private static final Bind[] ALL =
        {QUICKMENU, SETTINGS, CAMERA, CALC, TIMER, TIMER_RECENT, WHISPER, MACRO, AUTOSPRINT,
            ELYTRA_SWAP, EMOTE, BRIGHTNESS, INV_HOLD, TIME_PRESET, ZOOM};

    private static KeyMapping.Category category;
    private static boolean registered = false;

    private KeyBindings() {
    }

    /** H2(클라 틱)에서 매 틱 호출: 최초 1회 등록 + 리바인드 변경 감지·저장. */
    /** 화면이 닫혀 있을 때 리바인드/언어 검사 주기(플레이 중 매 틱 도는 비용 제거). */
    private static final long POLL_NANOS = 2_000_000_000L;
    private static long lastPoll;

    public static void tick(Minecraft mc) {
        try {
            if (!registered) {
                register(mc);
                return;
            }
            // ★ 아래 두 검사는 매 틱 돌 이유가 없다(리바인드는 설정 화면에서만 일어나고,
            // 언어 교체는 리소스팩 재로드 때뿐). 플레이 중에는 바인드마다 saveString()
            // 문자열을 만들어 버리는 비용만 남으므로, 화면이 열려 있을 때 + 2초마다만 본다.
            boolean screenOpen = McCompat.screen(mc) != null;
            long now = System.nanoTime();
            if (!screenOpen && now - lastPoll < POLL_NANOS) {
                return;
            }
            lastPoll = now;

            // 리소스팩 재로드로 언어가 갈아끼워지면 카테고리 라벨 번역이 사라진다 → 자가복구 재주입.
            if (!Language.getInstance().has(CATEGORY_LANG_KEY)) {
                injectCategoryLabel();
            }
            // 설정 화면에서 리바인드되면 config에 반영 (재기동 후에도 유지)
            for (Bind b : ALL) {
                if (b.mapping == null) {
                    continue;
                }
                String s = b.mapping.saveString();
                if (!s.equals(b.lastSave)) {
                    b.lastSave = s;
                    Config c = Config.get();
                    b.write.accept(c, s);
                    c.save();
                    // ⚠ Hooks 는 키 코드를 1회 해석해 캐시한다 — 무효화하지 않으면
                    // 리바인딩이 게임 재시작 전까지 반영되지 않는다.
                    Hooks.invalidateKeyCaches();
                }
            }
        } catch (Throwable t) {
            CoreLog.error("KeyBindings.tick failed", t);
        }
    }

    private static void register(Minecraft mc) {
        registered = true; // 실패해도 재시도 폭주 방지 (폴백: config 키 직접 비교)
        try {
            KeyMapping.Category cat = ensureCategory();
            for (Bind b : ALL) {
                b.mapping = new KeyMapping(b.label, b.defaultKey, cat);
                applySaved(b.mapping, b.read.apply(Config.get()));
                b.lastSave = b.mapping.saveString();
            }

            // Options.keyMappings(final 인스턴스 필드) 배열을 확장 배열로 교체 → 설정 화면에 노출
            Field field = mc.options.getClass().getField("keyMappings");
            field.setAccessible(true);
            KeyMapping[] current = (KeyMapping[]) field.get(mc.options);
            KeyMapping[] extended = Arrays.copyOf(current, current.length + ALL.length);
            for (int i = 0; i < ALL.length; i++) {
                extended[current.length + i] = ALL[i].mapping;
            }
            field.set(mc.options, extended);
            CoreLog.info("key bindings registered in vanilla controls (" + ALL.length + " binds)");
        } catch (Throwable t) {
            for (Bind b : ALL) {
                b.mapping = null;
            }
            CoreLog.error("key binding registration failed; falling back to config keys", t);
        }
    }

    /** 타이쿤 클라이언트 전용 키 카테고리를 1회 등록하고 라벨 번역을 주입한다. 실패 시 바닐라 MISC 폴백. */
    private static KeyMapping.Category ensureCategory() {
        if (category != null) {
            return category;
        }
        try {
            category = KeyMapping.Category.register(CATEGORY_ID);
            injectCategoryLabel();
        } catch (Throwable t) {
            CoreLog.error("custom key category registration failed, falling back to MISC", t);
            category = KeyMapping.Category.MISC;
        }
        return category;
    }

    /** 카테고리 라벨 번역키를 현재 언어에 주입(래핑). */
    private static void injectCategoryLabel() {
        try {
            Language current = Language.getInstance();
            if (current instanceof InjectedLanguage) {
                return; // 이미 우리 래퍼
            }
            Language.inject(new InjectedLanguage(current, CATEGORY_LANG_KEY, CATEGORY_LABEL));
        } catch (Throwable t) {
            CoreLog.error("category label injection failed", t);
        }
    }

    private static void applySaved(KeyMapping mapping, String saved) {
        try {
            if (saved != null && !saved.isBlank()) {
                mapping.setKey(InputConstants.getKey(saved));
            }
        } catch (Throwable ignored) {
            // 형식이 다르면 기본 키 유지
        }
    }

    // H1에서 사용: 등록됐으면 바닐라 매핑으로, 아니면 폴백. 미지정 매핑은 어떤 실제 키에도 매칭되지 않는다.

    public static boolean matchesQuickmenu(KeyEvent event) {
        return QUICKMENU.mapping != null ? QUICKMENU.mapping.matches(event)
            : event.key() == Hooks.quickmenuGlfwKey();
    }

    public static boolean matchesSettings(KeyEvent event) {
        if (SETTINGS.mapping != null) {
            return SETTINGS.mapping.matches(event);
        }
        try {
            return event.key() == InputConstants.getKey(Config.get().keys.settings).getValue();
        } catch (Throwable t) {
            return event.key() == GLFW_KEY_RIGHT_SHIFT;
        }
    }

    public static boolean matchesPhotoToggle(KeyEvent event) {
        return CAMERA.mapping != null && CAMERA.mapping.matches(event);
    }

    public static boolean matchesCalc(KeyEvent event) {
        return CALC.mapping != null && CALC.mapping.matches(event);
    }

    public static boolean matchesTimer(KeyEvent event) {
        return TIMER.mapping != null && TIMER.mapping.matches(event);
    }

    public static boolean matchesWhisper(KeyEvent event) {
        return WHISPER.mapping != null && WHISPER.mapping.matches(event);
    }

    public static boolean matchesTimerRecent(KeyEvent event) {
        return TIMER_RECENT.mapping != null && TIMER_RECENT.mapping.matches(event);
    }

    public static boolean matchesMacro(KeyEvent event) {
        return MACRO.mapping != null && MACRO.mapping.matches(event);
    }

    public static boolean matchesAutoSprint(KeyEvent event) {
        return AUTOSPRINT.mapping != null && AUTOSPRINT.mapping.matches(event);
    }

    public static boolean matchesElytraSwap(KeyEvent event) {
        return ELYTRA_SWAP.mapping != null && ELYTRA_SWAP.mapping.matches(event);
    }

    public static boolean matchesEmote(KeyEvent event) {
        return EMOTE.mapping != null && EMOTE.mapping.matches(event);
    }

    public static boolean matchesBrightness(KeyEvent event) {
        return BRIGHTNESS.mapping != null && BRIGHTNESS.mapping.matches(event);
    }

    public static boolean matchesTimePreset(KeyEvent event) {
        return TIME_PRESET.mapping != null && TIME_PRESET.mapping.matches(event);
    }

    /**
     * 인벤토리 HUD 홀드 키가 지금 눌려 있는가. <b>키를 지정하지 않았으면 항상 true</b> —
     * 홀드 모드만 켜고 키를 안 정한 사람에게 HUD가 영영 안 보이는 사고를 막는다.
     */
    public static boolean invHoldActive() {
        KeyMapping m = INV_HOLD.mapping;
        if (m == null || m.isUnbound()) {
            return true;
        }
        return m.isDown();
    }

    // ── 허브에서 키 지정 ────────────────────────────────────────────────────
    // 바닐라 조작 설정과 같은 매핑을 건드리므로, 허브에서 바꾼 키가 거기에도 그대로 보인다.

    private static Bind find(String id) {
        for (Bind b : ALL) {
            if (b.id.equals(id)) {
                return b;
            }
        }
        return null;
    }

    /**
     * 마우스 버튼 입력이 이 바인드와 맞는가.
     *
     * <p>바닐라 매핑은 마우스 키도 담을 수 있지만({@code key.mouse.right} 등) 그걸 비교해 줄
     * {@code matchesMouse} 는 {@code MouseButtonEvent} 를 받는다. H9 가 넘겨주는 건
     * {@code MouseButtonInfo} 라 이름 문자열로 비교한다. 수식키는 보지 않는다(바닐라와 같은 동작).
     */
    public static boolean matchesMouse(String id, net.minecraft.client.input.MouseButtonInfo info) {
        Bind b = find(id);
        if (b == null || b.mapping == null || info == null) {
            return false;
        }
        String want = b.mapping.saveString();
        if (want == null || !want.startsWith("key.mouse.")) {
            return false;   // 키보드에 걸린 바인드는 마우스로 안 걸린다
        }
        return want.equals(InputConstants.Type.MOUSE.getOrCreate(info.button()).getName());
    }

    /** 표시용 이름 — "마우스 우클릭" 처럼. */
    public static String displayOf(String id) {
        Bind b = find(id);
        return b == null ? "" : keyName(b.read.apply(Config.get()));
    }

    /** config 문자열 → 사람이 읽는 키 이름. 표기가 갈리지 않게 여기 한 곳만 쓴다. */
    public static String keyName(String cfg) {
        if (cfg == null || cfg.contains("unknown")) {
            return "미지정";
        }
        if (cfg.startsWith("key.mouse.")) {
            String b = cfg.substring("key.mouse.".length());
            return switch (b) {
                case "left" -> "마우스 좌클릭";
                case "right" -> "마우스 우클릭";
                case "middle" -> "마우스 휠클릭";
                default -> "마우스 " + b;   // 사이드 버튼: key.mouse.4 → "마우스 4"
            };
        }
        return cfg.replace("key.keyboard.", "").replace('.', ' ').toUpperCase();
    }

    /** 이 id 로 키를 지정할 수 있는가(등록 실패 환경에서는 false). */
    public static boolean assignable(String id) {
        Bind b = find(id);
        return b != null && b.mapping != null;
    }

    /**
     * 키를 지정한다. <b>매핑 → config → 캐시 무효화</b> 순서를 반드시 지킨다.
     *
     * <p>⚠ config 만 바꾸면 안 된다 — {@link #tick} 의 동기화는 <b>바닐라 → config 단방향</b>이라
     * 매핑을 안 바꾸면 2초 뒤 옛 키로 되돌아간다. 그리고 {@code KeyMapping.resetMapping()} 을
     * 불러야 바닐라의 키→매핑 역인덱스가 새 키로 다시 만들어진다(안 부르면 눌러도 반응이 없다).
     */
    public static boolean assign(String id, InputConstants.Key key) {
        Bind b = find(id);
        if (b == null || b.mapping == null || key == null) {
            return false;
        }
        try {
            b.mapping.setKey(key);
            KeyMapping.resetMapping();
            String saved = b.mapping.saveString();
            Config c = Config.get();
            b.write.accept(c, saved);
            b.lastSave = saved;
            c.save();
            Hooks.invalidateKeyCaches();
            CoreLog.info("key assigned: " + b.id + " -> " + saved);
            return true;
        } catch (Throwable t) {
            CoreLog.error("key assign failed: " + id, t);
            return false;
        }
    }

    /** 지정 해제(미지정으로). */
    public static boolean unbind(String id) {
        return assign(id, InputConstants.UNKNOWN);
    }

    /** 기본 키로 되돌리기. */
    public static boolean resetToDefault(String id) {
        Bind b = find(id);
        return b != null && b.mapping != null && assign(id, b.mapping.getDefaultKey());
    }

    /**
     * 같은 키를 이미 쓰는 다른 조작의 이름(없으면 null). 바닐라 키까지 함께 본다 —
     * 겹치면 둘 다 반응해 버리므로 사용자에게 알려 줘야 한다.
     */
    public static String conflictLabel(String id, InputConstants.Key key) {
        if (key == null || key.equals(InputConstants.UNKNOWN)) {
            return null;
        }
        Bind self = find(id);
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null) {
            return null;
        }
        try {
            for (KeyMapping m : mc.options.keyMappings) {
                if (m == null || (self != null && m == self.mapping)) {
                    continue;
                }
                if (key.getName().equals(m.saveString())) {
                    return Language.getInstance().getOrDefault(m.getName());
                }
            }
        } catch (Throwable ignored) {
            // 충돌 표시는 편의 기능 — 실패해도 지정 자체는 되게 둔다
        }
        return null;
    }

    /** config 값을 라이브 매핑에 다시 적용한다 (설정 초기화 후 호출). */
    public static void reapply() {
        for (Bind b : ALL) {
            if (b.mapping != null) {
                applySaved(b.mapping, b.read.apply(Config.get()));
                b.lastSave = b.mapping.saveString();
            }
        }
    }
}
