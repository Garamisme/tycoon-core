package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import kr.dongleland.core.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** 타이머 종료음. FINISHED 전이 시점에만 1회 재생(매 틱 재생 버그 방지 — 호출 측이 보장). */
public final class TimerSound {

    private TimerSound() {
    }

    public static void playFinish() {
        try {
            if (!Config.get().timer.sound) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) {
                return;
            }
            // 기본 사운드(block.note_block.bell). 임의 soundId 매핑은 향후 과제.
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL, 1.0F));
        } catch (Throwable t) {
            CoreLog.error("timer finish sound failed", t);
        }
    }
}
