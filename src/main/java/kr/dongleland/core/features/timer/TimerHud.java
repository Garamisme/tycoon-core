package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 타이머 HUD. 설정된 모서리에 잔여/경과 시간을 그리고, FINISHED 후 3초 점멸한다. */
public final class TimerHud {

    private static final int MARGIN = 4;

    private TimerHud() {
    }

    public static void render(GuiGraphicsExtractor graphics) {
        if (!Config.get().timer.hudEnabled) {
            return;
        }
        if (!TimerService.visibleOnHud() || TimerService.blinkHidden()) {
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

        int x;
        int y;
        switch (Config.get().timer.hudCorner) {
            case "TOP_LEFT" -> {
                x = MARGIN;
                y = MARGIN;
            }
            case "BOTTOM_LEFT" -> {
                x = MARGIN;
                y = screenH - MARGIN - lineH;
            }
            case "BOTTOM_RIGHT" -> {
                x = screenW - MARGIN - textW;
                y = screenH - MARGIN - lineH;
            }
            default -> { // TOP_RIGHT
                x = screenW - MARGIN - textW;
                y = MARGIN;
            }
        }

        int rgb = TimerService.state() == TimerService.State.FINISHED ? 0xFF5555 : 0xFFFFFF;
        int alpha = (int) Math.round(clampOpacity(Config.get().timer.hudOpacity) * 255.0);
        graphics.text(font, text, x, y, (alpha << 24) | rgb);
    }

    private static double clampOpacity(double v) {
        return Math.max(0.1, Math.min(1.0, v));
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
