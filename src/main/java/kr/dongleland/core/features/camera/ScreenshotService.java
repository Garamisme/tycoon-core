package kr.dongleland.core.features.camera;

import kr.dongleland.core.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** 바닐라 스크린샷 유틸 직접 호출. 저장 결과 메시지는 채팅에 표시. 렌더 스레드에서 호출한다. */
public final class ScreenshotService {

    private ScreenshotService() {
    }

    public static void take() {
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
        } catch (Throwable t) {
            CoreLog.error("screenshot failed", t);
        }
    }
}
