package kr.dongleland.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Config 저장→재로드 라운드트립 + 파일 훼손/부재 시 기본값 폴백 (SPEC §8, Phase 8). */
class ConfigTest {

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
            System.clearProperty("dongleland.dir");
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
            System.clearProperty("dongleland.dir");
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
            System.clearProperty("dongleland.dir");
        }
    }
}
