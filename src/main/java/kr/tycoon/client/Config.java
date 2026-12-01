package kr.tycoon.client;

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

    /** 설정 스키마 버전. 올릴 때는 반드시 {@link #migrate()} 에 옮기는 규칙을 같이 적는다. */
    public static final int CURRENT_VERSION = 3;

    public int version = CURRENT_VERSION;

    /** 이번 로드에서 마이그레이션이 일어났는가(그러면 곧바로 저장해 다음 실행에 반복되지 않게). */
    private transient boolean migrated;
    public Keys keys = new Keys();
    public Timer timer = new Timer();
    public Calc calc = new Calc();
    public Photo photo = new Photo();
    public Modules modules = new Modules();
    public Brightness brightness = new Brightness();
    public Font font = new Font();
    public Hud hud = new Hud();
    public Fishing fishing = new Fishing();
    public Chat chat = new Chat();
    public Macro macro = new Macro();
    public Time time = new Time();
    public Beam beam = new Beam();
    public HealthTag healthTag = new HealthTag();
    public Visual visual = new Visual();
    public Debug debug = new Debug();

    /** 진단용. 평소엔 전부 꺼져 있고, 켜도 게임 동작은 그대로다. */
    public static final class Debug {
        /**
         * 훅·모듈별 소요시간을 5초마다 로그에 남긴다. <b>런처로 띄운 멀티플레이에서도 켤 수
         * 있도록</b> 시스템 프로퍼티가 아니라 설정으로 뒀다(런처는 JVM 인자를 우리가 못 준다).
         * 바꾼 뒤에는 재시작해야 한다 — 켜짐 여부를 상수로 굳혀야 평소 오버헤드가 0 이 된다.
         */
        public boolean profile = false;
    }

    /** 떨어진 아이템 광선. 바닐라 파티클로만 그린다(셰이더팩 호환). */
    public static final class Visual {
        public boolean noDarkness = false;     // 어둠(Darkness) 효과의 맥동·안개 제거
        public boolean enchantColors = false;  // 인챈트 이름: 만렙 노랑 / 그 외 초록
        public boolean advancementDetails = true; // 발전과제 화면: 조건별 완료/남음 목록 (표시 전용)
    }

    public static final class HealthTag {
        public boolean enabled = false;
        public int target = 0;     // 0 = 몹, 1 = 플레이어, 2 = 둘 다
        public int distance = 16;  // 블록
    }

    public static final class Beam {
        public boolean enabled = false;
        public int style = 0;             // 0 = 신호기 빔(바닐라 에셋), 1 = 파티클
        public double height = 1.7;       // 광선 높이(블록) 0.5~10
        public double thickness = 0.03;   // 반지름(블록) 0.01~0.5
        public double density = 1.0;      // 틱당 파티클 수 0.2~4
        public int distance = 32;         // 거리 컷오프(블록)
        public int maxItems = 64;         // 개수 상한 — 대량 드롭 상황 대비
        public int colorMode = 0;         // 0 = 아이템 등급 자동, 1 = 지정 색
        public int color = 0xFFFFFF55;
        public int filterMode = 0;        // 0 = 전체, 1 = 화이트리스트, 2 = 블랙리스트
        public String filter = "";        // 쉼표로 구분한 아이템 id (diamond, netherite_ingot)

        void normalize() {
            style = Math.max(0, Math.min(1, style));
            height = clamp(height, 0.5, 10.0);
            thickness = clamp(thickness, 0.01, 0.5);
            density = clamp(density, 0.2, 4.0);
            distance = Math.max(4, Math.min(96, distance));
            maxItems = Math.max(4, Math.min(256, maxItems));
            colorMode = Math.max(0, Math.min(1, colorMode));
            filterMode = Math.max(0, Math.min(2, filterMode));
            if (filter == null) {
                filter = "";
            }
        }

        private static double clamp(double v, double lo, double hi) {
            return v < lo ? lo : v > hi ? hi : v;
        }
    }

    /**
     * 사용자 지정 시간 — <b>하늘 렌더 전용</b>. 서버가 보낸 시간 값은 건드리지 않고,
     * 하늘을 그리는 동안에만 다른 시각인 척한다(광원 레벨은 그대로).
     */
    public static final class Time {
        public boolean enabled = false;
        public int mode = 0;          // 0 = 고정 시각, 1 = 실시간 연동
        public int fixed = 6000;      // 0 ~ 23999 (0 = 일출, 6000 = 정오, 12000 = 일몰, 18000 = 자정)

        void normalize() {
            mode = Math.max(0, Math.min(1, mode));
            fixed = Math.floorMod(fixed, 24000);
        }
    }

    /**
     * 사용자 지정 채팅창 — <b>표시 계층 전용</b>. 크기 값은 바닐라 계산값에 곱하는 배율이라
     * 모듈을 끄면 곱이 사라져 바닐라와 완전히 같아진다(해상도·GUI 스케일과도 무관).
     */
    public static final class Chat {
        public boolean enabled = false;
        public double width = 1.0;            // 폭 배율
        public double heightFocused = 1.0;    // 열림(채팅 입력 중) 높이 배율
        public double heightUnfocused = 1.0;  // 닫힘 높이 배율
        public double scale = 1.0;            // 글자 크기 배율
        public boolean timestamp = false;
        public int timeFormat = 0;            // 0 = 14:59, 1 = 14:59:30, 2 = 오후 2:59

        void normalize() {
            width = clampFactor(width);
            heightFocused = clampFactor(heightFocused);
            heightUnfocused = clampFactor(heightUnfocused);
            scale = clampFactor(scale);
            timeFormat = Math.max(0, Math.min(2, timeFormat));
        }

        private static double clampFactor(double v) {
            return v >= 0.3 && v <= 2.0 ? v : 1.0;
        }
    }

    /**
     * 단축어(매크로). 항목 하나 = <b>한 줄</b>이고, 지정 키를 누르거나 목록에서 누르면 그 줄을
     * 바닐라 채팅 전송 경로로 그대로 보낸다(슬래시로 시작하면 명령). 여러 줄 시퀀스는 없다.
     *
     * <p>모드가 아니라 허브 사이드바의 한 섹션이다 — 켜고 끄는 대상이 아니라 저장해 둔 목록이라서.
     */
    public static final class Macro {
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

        void normalize() {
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

    public static final class Keys {
        public String quickmenu = "key.keyboard.c";
        public String settings = "key.keyboard.right.shift"; // 클라이언트 허브(RShift)
        public String photoToggle = "key.keyboard.unknown"; // 프리뷰 카메라: 기본 미지정
        public String calc = "key.keyboard.unknown";
        public String timer = "key.keyboard.unknown";
        public String whisper = "key.keyboard.unknown";
        public String zoom = "key.keyboard.z";
        public String gridlines = "key.keyboard.g";
        public String autoSprint = "key.keyboard.unknown"; // 자동 달리기 토글: 기본 미지정
        public String elytraSwap = "key.keyboard.unknown"; // 겉날개 ↔ 흉갑: 기본 미지정
        public String emote = "key.keyboard.b";            // 이모트 (E5 부터 휠)
        public String brightness = "key.keyboard.unknown"; // 밝기 조절 토글: 기본 미지정
        public String invHold = "key.keyboard.unknown";    // 인벤토리 HUD 홀드: 기본 미지정
        public String timePreset = "key.keyboard.unknown"; // 시간 프리셋 순환: 기본 미지정
        public String macro = "key.keyboard.unknown";       // 단축어 목록 열기: 기본 미지정
        public String timerRecent = "key.keyboard.unknown"; // 최근 타이머 시작: 기본 미지정
    }

    /**
     * 모듈 활성화 + C 퀵메뉴 표시 멤버십. RShift 클라이언트 허브에서 토글.
     *
     * <p>여기 남는 건 <b>실제로 무언가를 켜고 끄는</b> 플래그뿐이다. 화면을 여는 도구형
     * 모듈(계산기·타이머·귓속말)과 그때그때 켜는 모듈(카메라·자동 달리기·밝기)은 UI 컨트롤
     * 하나로 직접 조작하므로 별도 활성 플래그를 두지 않는다.
     */
    public static final class Modules {
        public boolean zoom = true;
        public boolean fishing = true;
        // 이모트 공유: 같은 마크 서버의 타이쿤 사용자에게 내 이모트를 보이고 남의 것을 본다.
        // 켜면 서버 주소의 해시가 우리 백엔드로 간다 → 기본은 꺼짐(약관 갱신·옵트인 결정은 계획서 E7).
        public boolean emoteShare = false;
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
        public int alarmSeconds = 5;        // 종료 알림(점멸·반복음) 길이, 1 ~ 60초
        public double alarmVolume = 0.25;   // 0 ~ 1.0 (바닐라 forUI 기본값이 0.25)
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
    }

    /**
     * 글꼴 크기 조절 모듈 설정. 키 = 글꼴 파일 식별자(예: {@code minecraft:font.ttf}),
     * 값 = 리소스팩이 정한 크기에 곱할 배율. 기본값(1.0)은 저장하지 않는다.
     */
    public static final class Font {
        public boolean enabled = false;
        public java.util.Map<String, Double> scale = new java.util.LinkedHashMap<>();

        void normalize() {
            if (scale == null) {
                scale = new java.util.LinkedHashMap<>();
                return;
            }
            scale.entrySet().removeIf(e -> e.getValue() == null);
            scale.replaceAll((k, v) -> v < 0.5 ? 0.5 : v > 1.5 ? 1.5 : v);
        }
    }

    /** 밝기 조절 모듈 설정. */
    public static final class Brightness {
        // 스위치 = 기능 자체의 on/off. 꺼져 있으면 라이트맵도 감마도 손대지 않는다.
        // 세션 상태가 아니라 설정에 남긴다 — "껐다 켜는 스위치"는 재시작해도 그대로여야 한다.
        public boolean enabled = false;
        public double level = 300.0; // -150(어둡게) ~ +1000(밝게). 활성 시 감마 = 1 + level/100
    }

    /** 낚시 조절 모듈 설정. 각 값은 배율 0.0~1.0 (1.0 = 바닐라 그대로, 조절 없음). */
    public static final class Fishing {
        // 모듈이 켜져 있으면 입질음(첨벙)은 전부 음소거되고, 내 입질만 로컬로 다시 재생된다.
        // 이 값은 그 '내 입질음' 볼륨(0~1). 위치 기반이 아니라 로컬 재생이므로 찌를 멀리
        // 던져도 크기가 일정하다. 0 = 내 입질음도 끔.
        public double myBiteVolume = 1.0;

        void normalize() {
            myBiteVolume = clamp01(myBiteVolume);
        }

        private static double clamp01(double v) {
            return v < 0.0 ? 0.0 : v > 1.0 ? 1.0 : v;
        }
    }

    /** 정보 HUD 요소들. 각 요소가 독립 모듈이라 위치·투명도·크기를 따로 갖는다. */
    public static final class Hud {
        // 기본 배치는 핫바 주변에 한 줄로 모은다:
        //   키입력 · 갑옷 · [인벤토리 27칸] · 도구 · 이동속도  (빈 칸은 인벤토리 왼쪽 위)
        // 시계 종류는 화면 가운데 맨 위. FPS·핑·시스템만 왼쪽 위 스택(autoPlace).
        public Elem fps = new Elem(0.0, 0.00);
        public Elem ping = new Elem(0.0, 0.06);
        public Elem system = new Elem(0.0, 0.12);
        public Elem gameTime = new Elem(0.5, 0.00);
        public Elem clock = new Elem(0.5, 0.04);
        public Elem potion = new Elem(1.0, 0.06);   // 타이머(우상단) 아래
        public Elem armor = new Elem(0.31, 0.86);
        public Elem tool = new Elem(0.69, 0.88);    // 갑옷과 화면상 대칭
        public Speed speed = new Speed(0.85, 0.86);
        // 인벤토리 모듈(27칸 + 남은 슬롯)은 하위 요소마다 독립 위젯이라 배치도 따로 갖는다.
        public Elem inventory = new Elem(0.50, 0.84);
        // 27칸 격자 왼쪽 위. x 는 격자 왼쪽 모서리와 대략 일직선이 되도록 맞춘 값.
        public Elem slots = new Elem(0.42, 0.66);
        public Elem itemName = new Elem(0.5, 0.60); // 바라보는 떨어진 아이템 이름 (조준선 아래)
        /** 인벤토리 묶음을 홀드 키 누르는 동안만 표시. 키는 바닐라 조작 설정에서 지정. */
        public boolean invHoldOnly = false;
        public Held heldCount = new Held(0.5, 0.56);   // 조준선 아래
        public Keystrokes keystrokes = new Keystrokes(0.16, 0.86);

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
            public double x = 0.0;           // 0=좌, 1=우
            public double y = 0.0;           // 0=상, 1=하
            public double opacity = 1.0;     // 글자·아이콘 투명도 0.1 ~ 1.0
            public boolean bgEnabled = true; // 뒤에 반투명 판을 깔지
            public double bgOpacity = 0.35;  // 배경 투명도 0.0 ~ 1.0 (글자와 별개)
            public double scale = 1.0;       // 0.5 ~ 3.0 (배치 화면 모서리 드래그로 조절)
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
                if (!(bgOpacity >= 0.0 && bgOpacity <= 1.0)) {
                    bgOpacity = 0.35;
                }
                if (!(scale >= 0.5 && scale <= 3.0)) {
                    scale = 1.0;
                }
            }
        }

        void normalize() {
            // 빠진 항목은 갓 만든 기본값에서 가져온다 — 기본 위치를 여기 또 적어두면
            // 위쪽 필드 선언과 어긋나기 시작한다(실제로 어긋났었다).
            Hud d = new Hud();
            if (fps == null) {
                fps = d.fps;
            }
            if (clock == null) {
                clock = d.clock;
            }
            if (gameTime == null) {
                gameTime = d.gameTime;
            }
            if (ping == null) {
                ping = d.ping;
            }
            if (armor == null) {
                armor = d.armor;
            }
            if (tool == null) {
                tool = d.tool;
            }
            if (system == null) {
                system = d.system;
            }
            if (potion == null) {
                potion = d.potion;
            }
            if (speed == null) {
                speed = d.speed;
            }
            if (inventory == null) {
                inventory = d.inventory;
            }
            if (slots == null) {
                slots = d.slots;
            }
            if (itemName == null) {
                itemName = d.itemName;
            }
            itemName.normalize();
            if (heldCount == null) {
                heldCount = d.heldCount;
            }
            if (keystrokes == null) {
                keystrokes = d.keystrokes;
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

    /**
     * 옛 설정 파일을 현재 스키마로 옮긴다. <b>사용자가 정한 값은 건드리지 않는다</b> —
     * 옛 <i>기본값</i> 그대로인 항목만 새 기본값으로 옮긴다(손댄 값은 그 사람의 선택이므로).
     */
    private void migrate() {
        if (version >= CURRENT_VERSION) {
            return;
        }
        // 광선 기본값은 배치2 안에서 두 번 다듬었다(3 → 2 → 1.7블록, 0.12 → 0.05 → 0.03).
        // 모두 같은 배치에서 생긴 항목이라, 옛 기본값 그대로면 최신 기본값으로 따라 올린다.
        Beam d = new Beam();
        if (version < 2 && (beam.height == 3 || beam.thickness == 0.12)) {
            if (beam.height == 3) {
                beam.height = d.height;
            }
            if (beam.thickness == 0.12) {
                beam.thickness = d.thickness;
            }
        }
        if (version < 3) {
            if (beam.height == 2) {
                beam.height = d.height;
            }
            if (beam.thickness == 0.05) {
                beam.thickness = d.thickness;
            }
        }
        version = CURRENT_VERSION;
        migrated = true;
    }

    static Config load() {
        Path file = CoreLog.baseDir().resolve("mod_config.json");
        try {
            if (Files.exists(file)) {
                Config c = new Gson().fromJson(Files.readString(file), Config.class);
                if (c != null) {
                    c.normalize();
                    CoreLog.info("config loaded from " + file);
                    if (c.migrated) {
                        c.save();   // 옮긴 결과를 즉시 굳힌다(다음 실행에 되돌아가지 않게)
                        CoreLog.info("config migrated to version " + CURRENT_VERSION);
                    }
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
        if (chat == null) {
            chat = new Chat();
        }
        if (macro == null) {
            macro = new Macro();
        }
        if (time == null) {
            time = new Time();
        }
        if (beam == null) {
            beam = new Beam();
        }
        if (healthTag == null) {
            healthTag = new HealthTag();
        }
        if (visual == null) {
            visual = new Visual();
        }
        if (debug == null) {
            debug = new Debug();
        }
        migrate();
        beam.normalize();
        font.normalize();
        fishing.normalize();
        chat.normalize();
        macro.normalize();
        time.normalize();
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
