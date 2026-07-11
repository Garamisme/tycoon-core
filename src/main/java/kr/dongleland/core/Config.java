package kr.dongleland.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.nio.file.Files;
import java.nio.file.Path;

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

    public static final class Keys {
        public String quickmenu = "key.keyboard.c";
        public String photoToggle = "key.keyboard.left.alt";
        public String zoom = "key.keyboard.z";
        public String gridlines = "key.keyboard.g";
    }

    public static final class Timer {
        public String hudCorner = "TOP_RIGHT"; // 레거시(하위호환), 위치는 hudX/hudY 사용
        public boolean sound = true;
        public String soundId = "block.note_block.bell";
        public boolean hudEnabled = true;
        public double hudOpacity = 1.0; // 0.1 ~ 1.0
        public double hudX = 1.0; // 0=좌, 1=우 (기본 우)
        public double hudY = 0.0; // 0=상, 1=하 (기본 상)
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
}
