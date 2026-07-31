package kr.dongleland.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * {@code mod_config.json} (SPEC §8). 파일이 없거나 훼손되면 기본값으로 폴백한다 —
 * 설정 문제로 게임이 못 뜨는 상황을 원천 차단한다. Gson은 런타임에 Minecraft가 제공한다.
 *
 * <p>알 수 없는 키는 무시되고(Gson 기본 동작), 빠진 키는 필드 기본값이 유지된다.
 */
public final class Config {

    public int version = 1;
    public Keys keys = new Keys();
    public Timer timer = new Timer();
    public Calc calc = new Calc();
    public Photo photo = new Photo();
    public Modules modules = new Modules();
    public Brightness brightness = new Brightness();
    public Hud hud = new Hud();
    public Fishing fishing = new Fishing();

    public static final class Keys {
        public String quickmenu = "key.keyboard.c";
        public String settings = "key.keyboard.right.shift"; // 클라이언트 허브(RShift)
        public String photoToggle = "key.keyboard.unknown"; // 셀프 카메라: 기본 미지정
        public String calc = "key.keyboard.unknown";
        public String timer = "key.keyboard.unknown";
        public String whisper = "key.keyboard.unknown";
        public String zoom = "key.keyboard.z";
        public String gridlines = "key.keyboard.g";
        public String autoSprint = "key.keyboard.unknown"; // 자동 달리기 토글: 기본 미지정
        public String brightness = "key.keyboard.unknown"; // 밝기 조절 토글: 기본 미지정
        public String invHold = "key.keyboard.unknown";    // 인벤토리 HUD 홀드: 기본 미지정
    }

    /** 모듈 활성화 + C 퀵메뉴 표시 멤버십. RShift 클라이언트 허브에서 토글. */
    public static final class Modules {
        public boolean calc = true;
        public boolean timer = true;
        public boolean whisper = true;
        public boolean camera = true;
        public boolean zoom = true;
        public boolean autoSprint = true;
        public boolean brightness = true;
        public boolean fishing = true;
        // C 퀵메뉴에 표시할지 (zoom 은 홀드 키라 퀵메뉴 항목 아님)
        public boolean quickCalc = true;
        public boolean quickTimer = true;
        public boolean quickWhisper = true;
        public boolean quickCamera = true;
    }

    public static final class Timer {
        public String hudCorner = "TOP_RIGHT"; // 레거시(하위호환), 위치는 hudX/hudY 사용
        public boolean sound = true;
        public String soundId = "block.note_block.bell";
        public boolean hudEnabled = true;
        public double hudOpacity = 1.0; // 0.1 ~ 1.0
        public double hudScale = 1.0; // 0.5 ~ 3.0 (HUD 글자 크기 배율)
        public double hudX = 1.0; // 0=좌, 1=우 (기본 우)
        public double hudY = 0.0; // 0=상, 1=하 (기본 상)
        public List<Recent> recents = new ArrayList<>(); // 최근 사용 타이머(재사용용)

        /** 최근 사용 타이머 프리셋. */
        public static final class Recent {
            public String name = "";
            public long seconds = 0;    // 0 = 스톱워치
            public int color = 0xFFFFFF;
            public boolean countdown = true;
        }
    }

    public static final class Calc {
        public boolean thousandsSeparator = true;
        public boolean kmbNotation = true;
    }

    public static final class Photo {
        public double zoomFov = 30.0;
        public boolean smoothFollow = true;
        public boolean hideHud = true;
        public boolean gridlinesDefault = false;
        public boolean shutterSound = true;
    }

    /** 밝기 조절 모듈 설정. */
    public static final class Brightness {
        public double level = 300.0; // -150(어둡게) ~ +1000(밝게). 활성 시 감마 = 1 + level/100
    }

    /** 낚시 조절 모듈 설정. 각 값은 배율 0.0~1.0 (1.0 = 바닐라 그대로, 조절 없음). */
    public static final class Fishing {
        public double othersBiteVolume = 1.0; // 타인 입질음(첨벙) 볼륨 배율 — 내 입질은 유지

        void normalize() {
            othersBiteVolume = clamp01(othersBiteVolume);
        }

        private static double clamp01(double v) {
            return v < 0.0 ? 0.0 : v > 1.0 ? 1.0 : v;
        }
    }

    /** 정보 HUD 요소들. 각 요소가 독립 모듈이라 위치·투명도·크기를 따로 갖는다. */
    public static final class Hud {
        public Elem fps = new Elem(0.0, 0.00);
        public Elem clock = new Elem(0.0, 0.06);
        // 수치형 HUD의 실제 기본 위치는 켜는 순간 InfoHud.autoPlace 가 정한다
        // (왼쪽 위, 이미 있는 HUD 아래) — 아래 값은 자리표시 폴백.
        public Elem gameTime = new Elem(0.0, 0.12);
        public Elem ping = new Elem(0.0, 0.18);
        public Elem armor = new Elem(0.0, 1.0);     // 갑옷 내구도: 왼쪽 아래 고정
        public Elem tool = new Elem(1.0, 1.0);      // 도구 내구도: 오른쪽 아래 고정
        public Elem system = new Elem(0.0, 0.24);
        public Elem potion = new Elem(0.0, 0.30);
        public Speed speed = new Speed(0.0, 0.36);
        // 인벤토리 모듈(27칸·장비·도구·물약·남은 슬롯)은 하위 요소마다 독립 위젯이라 배치도 따로 갖는다.
        public Elem inventory = new Elem(1.0, 0.35);
        public Elem slots = new Elem(0.0, 0.42);
        /** 인벤토리 묶음을 홀드 키 누르는 동안만 표시. 키는 바닐라 조작 설정에서 지정. */
        public boolean invHoldOnly = false;
        public Held heldCount = new Held(0.5, 0.55);   // 조준선 아래
        public Keystrokes keystrokes = new Keystrokes(0.02, 0.72);

        /** 속도 HUD 전용 설정. */
        public static final class Speed extends Elem {
            public int unit;              // 0 = 블록/초, 1 = km/h
            public int decimals = 1;      // 0 ~ 2
            public boolean showUnit = true;

            public Speed() {
            }

            Speed(double x, double y) {
                super(x, y);
            }
        }

        /** 손에 든 아이템 개수 HUD 전용 설정. */
        public static final class Held extends Elem {
            public boolean showDelta = true;   // 수량 변동 시 +64 / -32 를 잠시 표시
            public int preset = 1;             // 0 = 자유 배치, 1 = 조준선 아래, 2 = 핫바 위

            public Held() {
            }

            Held(double x, double y) {
                super(x, y);
            }
        }

        /** 키입력 HUD 전용 설정. 색은 Opt.PALETTE 중 하나(ARGB). */
        public static final class Keystrokes extends Elem {
            public boolean wasd = true;
            public boolean mouse = true;
            public boolean cps = true;
            public boolean space = true;
            public boolean sneak = true;
            public boolean sprint = true;
            public int bgColor = 0xFF000000;
            public int pressColor = 0xFFFFFFFF;
            public int textColor = 0xFFFFFFFF;

            public Keystrokes() {
            }

            Keystrokes(double x, double y) {
                super(x, y);
            }
        }

        /** HUD 요소 하나의 표시 여부·배치. 모듈 고유 설정이 있는 위젯은 이걸 상속해 필드를 더한다. */
        public static class Elem {
            public boolean enabled = false;
            public double x = 0.0;         // 0=좌, 1=우
            public double y = 0.0;         // 0=상, 1=하
            public double opacity = 1.0;   // 0.1 ~ 1.0
            public double scale = 1.0;     // 0.5 ~ 3.0
            public boolean horizontal = false; // 아이콘 목록형(갑옷/도구) 전용: 가로 배치

            public Elem() {
            }

            Elem(double x, double y) {
                this.x = x;
                this.y = y;
            }

            /** 손상된 설정값(0 등)으로 HUD가 안 보이는 사고 방지. */
            void normalize() {
                x = Math.max(0.0, Math.min(1.0, x));
                y = Math.max(0.0, Math.min(1.0, y));
                if (!(opacity >= 0.1 && opacity <= 1.0)) {
                    opacity = 1.0;
                }
                if (!(scale >= 0.5 && scale <= 3.0)) {
                    scale = 1.0;
                }
            }
        }

        void normalize() {
            if (fps == null) {
                fps = new Elem(0.0, 0.00);
            }
            if (clock == null) {
                clock = new Elem(0.0, 0.06);
            }
            if (gameTime == null) {
                gameTime = new Elem(0.0, 0.12);
            }
            if (ping == null) {
                ping = new Elem(0.0, 0.18);
            }
            if (armor == null) {
                armor = new Elem(0.0, 1.0);
            }
            if (tool == null) {
                tool = new Elem(1.0, 1.0);
            }
            if (system == null) {
                system = new Elem(0.0, 0.24);
            }
            if (potion == null) {
                potion = new Elem(0.0, 0.30);
            }
            if (speed == null) {
                speed = new Speed(0.0, 0.36);
            }
            if (inventory == null) {
                inventory = new Elem(1.0, 0.35);
            }
            if (slots == null) {
                slots = new Elem(0.0, 0.42);
            }
            if (heldCount == null) {
                heldCount = new Held(0.5, 0.55);
            }
            if (keystrokes == null) {
                keystrokes = new Keystrokes(0.02, 0.72);
            }
            // 2026-07-17 기본 위치 개편(갑옷=왼쪽 아래, 도구=오른쪽 아래):
            // 옛 기본값에서 한 번도 안 옮긴 설정만 새 기본 위치로 이동.
            if (armor.x == 0.0 && armor.y == 0.24) {
                armor.y = 1.0;
            }
            if (tool.x == 0.0 && tool.y == 0.50) {
                tool.x = 1.0;
                tool.y = 1.0;
            }
            fps.normalize();
            clock.normalize();
            gameTime.normalize();
            ping.normalize();
            armor.normalize();
            tool.normalize();
            system.normalize();
            potion.normalize();
            inventory.normalize();
            slots.normalize();
            speed.normalize();
            speed.decimals = Math.max(0, Math.min(2, speed.decimals));
            speed.unit = Math.max(0, Math.min(1, speed.unit));
            heldCount.normalize();
            heldCount.preset = Math.max(0, Math.min(2, heldCount.preset));
            keystrokes.normalize();
        }
    }

    private static volatile Config instance;

    /** 최초 호출 시 파일에서 로드(실패 시 기본값), 이후 캐시. */
    public static Config get() {
        Config c = instance;
        if (c == null) {
            synchronized (Config.class) {
                c = instance;
                if (c == null) {
                    c = load();
                    instance = c;
                }
            }
        }
        return c;
    }

    static Config load() {
        Path file = CoreLog.baseDir().resolve("mod_config.json");
        try {
            if (Files.exists(file)) {
                Config c = new Gson().fromJson(Files.readString(file), Config.class);
                if (c != null) {
                    c.normalize();
                    CoreLog.info("config loaded from " + file);
                    return c;
                }
            }
        } catch (Throwable t) {
            CoreLog.error("config load failed, falling back to defaults", t);
        }
        CoreLog.info("config defaults in use");
        return new Config();
    }

    /** 부분적으로 비어 있는 JSON에서 sub-object가 null로 들어오는 경우 방어. */
    private void normalize() {
        if (keys == null) {
            keys = new Keys();
        }
        if (timer == null) {
            timer = new Timer();
        }
        if (calc == null) {
            calc = new Calc();
        }
        if (photo == null) {
            photo = new Photo();
        }
        if (modules == null) {
            modules = new Modules();
        }
        if (brightness == null) {
            brightness = new Brightness();
        }
        if (hud == null) {
            hud = new Hud();
        }
        if (fishing == null) {
            fishing = new Fishing();
        }
        fishing.normalize();
        hud.normalize();
    }

    public void save() {
        Path file = CoreLog.baseDir().resolve("mod_config.json");
        try {
            Path parent = file.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.writeString(file, new GsonBuilder().setPrettyPrinting().create().toJson(this));
        } catch (Throwable t) {
            CoreLog.error("config save failed", t);
        }
    }

    /** 모든 설정을 기본값으로 되돌린다 (싱글턴 교체 + 저장). */
    public static void reset() {
        synchronized (Config.class) {
            instance = new Config();
            instance.save();
        }
    }
}
