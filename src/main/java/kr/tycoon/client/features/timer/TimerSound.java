package kr.tycoon.client.features.timer;

import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** 타이머 종료음. FINISHED 전이 시점에만 1회 재생(매 틱 재생 버그 방지 — 호출 측이 보장). */
public final class TimerSound {

    private TimerSound() {
    }

    public static void playFinish() {
        try {
            Config.Timer cfg = Config.get().timer;
            if (!cfg.sound || cfg.alarmVolume <= 0.0) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) {
                return;
            }
            // 기본 사운드(block.note_block.bell). 임의 soundId 매핑은 향후 과제.
            // forUI(이벤트, 피치, 볼륨) — 엔진이 1.0 에서 자르므로 상한도 1.0.
            float volume = (float) Math.min(1.0, cfg.alarmVolume);
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.0F, volume));
        } catch (Throwable t) {
            CoreLog.error("timer finish sound failed", t);
        }
    }
}
