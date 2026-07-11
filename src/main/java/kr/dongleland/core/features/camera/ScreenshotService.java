package kr.dongleland.core.features.camera;

import kr.dongleland.core.Config;
import kr.dongleland.core.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/**
 * 바닐라 스크린샷 유틸 호출. 구도선이 사진에 찍히지 않도록, 요청 프레임에서 <b>구도선을 빼고 그린 뒤
 * 프레임 끝(H10)에서 캡처</b>한다. 상태: IDLE → (요청) PENDING → (그 프레임) SUPPRESSING → 캡처 → IDLE.
 */
public final class ScreenshotService {

    private enum State { IDLE, PENDING, SUPPRESSING }

    private static volatile State state = State.IDLE;

    private ScreenshotService() {
    }

    /** H9: 휠 클릭 — 다음 프레임에 촬영 예약. */
    public static void request() {
        if (state == State.IDLE) {
            state = State.PENDING;
        }
    }

    /** 이 프레임에서 구도선을 억제해야 하는지 (GridlinesHud 가 확인). */
    public static boolean isSuppressingGridlines() {
        return state == State.SUPPRESSING;
    }

    /** H3(HUD extract) 진입 시 매 프레임 호출: 예약이 있으면 이번 프레임을 억제 프레임으로 표시. */
    public static void beforeHudExtract() {
        if (state == State.PENDING) {
            state = State.SUPPRESSING;
        }
    }

    /** H10(프레임 끝) 매 프레임 호출: 억제 프레임이면 (구도선 없는) 완성 프레임을 캡처. */
    public static void afterFrame() {
        if (state == State.SUPPRESSING) {
            grab();
            state = State.IDLE;
        }
    }

    private static void grab() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null) {
                return;
            }
            Screenshot.grab(mc.gameDirectory, mc.getMainRenderTarget(), message -> {
                if (mc.gui != null) {
                    mc.gui.setOverlayMessage(message, false); // 액션바에 저장 결과 표시
                }
            });
            if (Config.get().photo.shutterSound) {
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
        } catch (Throwable t) {
            CoreLog.error("screenshot failed", t);
        }
    }
}
