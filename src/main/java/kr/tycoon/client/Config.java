package kr.tycoon.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;
import kr.tycoon.client.features.calc.CalcConfig;
import kr.tycoon.client.features.camera.PhotoConfig;
import kr.tycoon.client.features.chat.ChatConfig;
import kr.tycoon.client.features.fishing.FishingConfig;
import kr.tycoon.client.features.hud.HudConfig;
import kr.tycoon.client.features.macro.MacroConfig;
import kr.tycoon.client.features.timer.TimerConfig;
import kr.tycoon.client.features.visual.BrightnessConfig;
import kr.tycoon.client.features.visual.FontConfig;
import kr.tycoon.client.features.visual.HealthTagConfig;
import kr.tycoon.client.features.visual.TimeConfig;
import kr.tycoon.client.features.visual.VisualConfig;
import kr.tycoon.client.features.world.BeamConfig;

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
    public TimerConfig timer = new TimerConfig();
    public CalcConfig calc = new CalcConfig();
    public PhotoConfig photo = new PhotoConfig();
    public Modules modules = new Modules();
    public BrightnessConfig brightness = new BrightnessConfig();
    public FontConfig font = new FontConfig();
    public HudConfig hud = new HudConfig();
    public FishingConfig fishing = new FishingConfig();
    public ChatConfig chat = new ChatConfig();
    public MacroConfig macro = new MacroConfig();
    public TimeConfig time = new TimeConfig();
    public BeamConfig beam = new BeamConfig();
    public HealthTagConfig healthTag = new HealthTagConfig();
    public VisualConfig visual = new VisualConfig();
    /** 친구에게 보일 내 상태: "online" | "away" | "offline". 게시는 런처가 이 값을 읽어 한다. */
    public String presenceStatus = "online";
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
        BeamConfig d = new BeamConfig();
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
            timer = new TimerConfig();
        }
        if (calc == null) {
            calc = new CalcConfig();
        }
        if (photo == null) {
            photo = new PhotoConfig();
        }
        if (modules == null) {
            modules = new Modules();
        }
        if (brightness == null) {
            brightness = new BrightnessConfig();
        }
        if (hud == null) {
            hud = new HudConfig();
        }
        if (fishing == null) {
            fishing = new FishingConfig();
        }
        if (chat == null) {
            chat = new ChatConfig();
        }
        if (macro == null) {
            macro = new MacroConfig();
        }
        if (time == null) {
            time = new TimeConfig();
        }
        if (beam == null) {
            beam = new BeamConfig();
        }
        if (healthTag == null) {
            healthTag = new HealthTagConfig();
        }
        if (visual == null) {
            visual = new VisualConfig();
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
