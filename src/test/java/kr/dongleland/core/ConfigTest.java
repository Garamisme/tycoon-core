package kr.dongleland.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Config 저장→재로드 라운드트립 + 마이그레이션 + 파일 훼손/부재 시 기본값 폴백 (SPEC §8, Phase 8). */
class ConfigTest {

    /** 빌드가 넣어둔 테스트 전용 경로. 지우지 말고 되돌려야 다음 테스트가 run/ 을 건드리지 않는다. */
    private static final String CONFIG_DIR = System.getProperty("dongleland.dir");

    private static void restoreConfigDir() {
        if (CONFIG_DIR == null) {
            System.clearProperty("dongleland.dir");
        } else {
            System.setProperty("dongleland.dir", CONFIG_DIR);
        }
    }

    @Test
    void savedValuesSurviveReload(@TempDir Path dir) {
        System.setProperty("dongleland.dir", dir.toString());
        try {
            Config c = new Config();
            c.timer.hudEnabled = false;
            c.timer.hudOpacity = 0.5;
            c.timer.hudX = 0.25;
            c.calc.thousandsSeparator = false;
            c.keys.quickmenu = "key.keyboard.b";
            c.save();

            Config loaded = Config.load();
            assertFalse(loaded.timer.hudEnabled);
            assertEquals(0.5, loaded.timer.hudOpacity, 1e-9);
            assertEquals(0.25, loaded.timer.hudX, 1e-9);
            assertFalse(loaded.calc.thousandsSeparator);
            assertEquals("key.keyboard.b", loaded.keys.quickmenu);
        } finally {
            restoreConfigDir();
        }
    }

    @Test
    void version1MigratesBeamDefaultsButKeepsUserValues(@TempDir Path dir) throws Exception {
        System.setProperty("dongleland.dir", dir.toString());
        try {
            // 배치2 도중 저장된 옛 파일: 광선은 옛 기본값(3 / 0.12), 나머지는 사용자가 손댄 값.
            Files.writeString(dir.resolve("mod_config.json"), """
                {"version":1,
                 "beam":{"enabled":true,"height":3,"thickness":0.12,"distance":48},
                 "timer":{"hudOpacity":0.4},
                 "keys":{"quickmenu":"key.keyboard.b"}}
                """);

            Config c = Config.load();
            Config fresh = new Config();
            assertEquals(Config.CURRENT_VERSION, c.version);
            // 옛 기본값이던 항목은 지금 기본값까지 따라 올라온다(중간에 몇 번 바뀌었든).
            assertEquals(fresh.beam.height, c.beam.height, 1e-9);
            assertEquals(fresh.beam.thickness, c.beam.thickness, 1e-9);
            // 사용자가 정한 값은 그대로 — 유실되면 안 된다.
            assertTrue(c.beam.enabled);
            assertEquals(48, c.beam.distance);
            assertEquals(0.4, c.timer.hudOpacity, 1e-9);
            assertEquals("key.keyboard.b", c.keys.quickmenu);

            // 옮긴 결과가 파일에 굳어야 다음 실행에서 되돌아가지 않는다.
            String saved = Files.readString(dir.resolve("mod_config.json"));
            assertTrue(saved.contains("\"version\": " + Config.CURRENT_VERSION), saved);
        } finally {
            restoreConfigDir();
        }
    }

    @Test
    void migratedBeamSizeIsNotReappliedOnceUserChangesIt(@TempDir Path dir) throws Exception {
        System.setProperty("dongleland.dir", dir.toString());
        try {
            // 이미 최신 버전인 파일에서 사용자가 값을 옛 기본값과 같게 정해 둔 경우.
            Files.writeString(dir.resolve("mod_config.json"),
                "{\"version\":" + Config.CURRENT_VERSION + ",\"beam\":{\"height\":3,\"thickness\":0.12}}");
            Config c = Config.load();
            assertEquals(3.0, c.beam.height, 1e-9, "버전이 이미 최신이면 다시 건드리면 안 된다");
            assertEquals(0.12, c.beam.thickness, 1e-9);
        } finally {
            restoreConfigDir();
        }
    }

    @Test
    void corruptFileFallsBackToDefaults(@TempDir Path dir) throws Exception {
        System.setProperty("dongleland.dir", dir.toString());
        try {
            Files.writeString(dir.resolve("mod_config.json"), "{ not valid json ,,, ");
            Config c = Config.load();
            assertTrue(c.timer.hudEnabled, "corrupt config must fall back to defaults");
            assertEquals(1.0, c.timer.hudOpacity, 1e-9);
            assertEquals("key.keyboard.c", c.keys.quickmenu);
        } finally {
            restoreConfigDir();
        }
    }

    @Test
    void missingFileUsesDefaults(@TempDir Path dir) {
        System.setProperty("dongleland.dir", dir.toString());
        try {
            Config c = Config.load();
            assertEquals("key.keyboard.c", c.keys.quickmenu);
            assertEquals("key.keyboard.unknown", c.keys.photoToggle); // 기본 미지정
            assertEquals("key.keyboard.unknown", c.keys.calc);
            assertEquals("key.keyboard.unknown", c.keys.timer);
            assertEquals("key.keyboard.unknown", c.keys.whisper);
            assertTrue(c.calc.kmbNotation);
        } finally {
            restoreConfigDir();
        }
    }
}
