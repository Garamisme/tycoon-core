package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 타이머 HUD. 설정된 모서리에 잔여/경과 시간을 그리고, FINISHED 후 3초 점멸한다. */
public final class TimerHud {

    private TimerHud() {
    }

    /** 렌더 여부 결정 (게임 의존 없음 — 단위 테스트 대상). */
    static boolean shouldRender() {
        return Config.get().timer.hudEnabled
            && TimerService.visibleOnHud()
            && !TimerService.blinkHidden();
    }

    public static void render(GuiGraphicsExtractor graphics) {
        if (!shouldRender()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        Font font = mc.font;
        String text = format(TimerService.displayNanos());
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int textW = font.width(text);
        int lineH = font.lineHeight;

        // 자유 배치: hudX/hudY(0..1)를 화면 내 좌표로 매핑 (기본 우상단).
        int x = (int) Math.round(clamp01(Config.get().timer.hudX) * Math.max(0, screenW - textW));
        int y = (int) Math.round(clamp01(Config.get().timer.hudY) * Math.max(0, screenH - lineH));

        int rgb = TimerService.state() == TimerService.State.FINISHED ? 0xFF5555 : 0xFFFFFF;
        int alpha = (int) Math.round(clampOpacity(Config.get().timer.hudOpacity) * 255.0);
        graphics.text(font, text, x, y, (alpha << 24) | rgb);
    }

    private static double clampOpacity(double v) {
        return Math.max(0.1, Math.min(1.0, v));
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    static String format(long nanos) {
        long totalSeconds = nanos / 1_000_000_000L;
        long hours = totalSeconds / 3600;
        long minutes = (totalSeconds % 3600) / 60;
        long seconds = totalSeconds % 60;
        if (hours > 0) {
            return String.format("%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }
}
