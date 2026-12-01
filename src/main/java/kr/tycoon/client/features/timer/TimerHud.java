package kr.tycoon.client.features.timer;

import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.hud.HudLayoutScreen;
import kr.tycoon.client.features.hud.HudUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 타이머 HUD. 동시 타이머(최대 4개)를 세로로 쌓아 그린다 — 각 블록 = 시간(색상, 가운데 정렬) + 이름. */
public final class TimerHud {

    /** HUD 기본 글자 축소 배율(사용자 크기 100% 기준을 조금 작게). */
    private static final float BASE_SCALE = HudUtil.BASE_SCALE;

    /** 화면 가장자리 여백(px, gui 스케일 기준). 코너에 딱 붙지 않게. */
    static final int MARGIN = HudUtil.MARGIN;

    private TimerHud() {
    }

    /** 표시할 게 있는지 (HUD 켜짐 + 타이머 존재). 단위 테스트용. */
    static boolean shouldRender() {
        return Config.get().timer.hudEnabled && !TimerManager.timers().isEmpty();
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Config.Timer cfg = Config.get().timer;
        if (!cfg.hudEnabled) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        // 위치 변경 화면에서는 프리뷰가 대신 그리므로 실제 HUD는 억제(이중 렌더 방지).
        if (McCompat.screen(mc) instanceof HudLayoutScreen) {
            return;
        }
        List<Timer> timers = TimerManager.timers();
        if (timers.isEmpty()) {
            return;
        }
        Font font = mc.font;
        float scale = effectiveScale();
        int[] size = contentSize(font, timers, scale);
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int x = anchorX(screenW, size[0], cfg.hudX);
        int y = anchorY(screenH, size[1], cfg.hudY);
        drawStack(graphics, font, timers, x, y, scale, alpha());
    }

    /** hudX(0..1) → 화면상 x. 좌우 MARGIN 만큼 안쪽으로. */
    static int anchorX(int screenW, int contentW, double hudX) {
        return HudUtil.anchorX(screenW, contentW, hudX);
    }

    static int anchorY(int screenH, int contentH, double hudY) {
        return HudUtil.anchorY(screenH, contentH, hudY);
    }

    /** 이동 가능 범위(양쪽 MARGIN 제외). */
    static int span(int screen, int content) {
        return HudUtil.span(screen, content);
    }

    /** 사용자 크기 배율 × 기본 축소. */
    public static float effectiveScale() {
        return (float) clampScale(Config.get().timer.hudScale) * BASE_SCALE;
    }

    /** 투명도 → 알파(0..255). */
    public static int alpha() {
        return (int) Math.round(clampOpacity(Config.get().timer.hudOpacity) * 255.0);
    }

    /** 스케일 적용된 콘텐츠 크기 [w, h]. */
    public static int[] contentSize(Font font, List<Timer> timers, float scale) {
        int lh = font.lineHeight;
        int maxW = 0;
        int lines = 0;
        for (Timer t : timers) {
            maxW = Math.max(maxW, font.width(format(t.displayNanos())));
            if (!t.name().isEmpty()) {
                maxW = Math.max(maxW, font.width(t.name()));
                lines += 2;
            } else {
                lines += 1;
            }
        }
        int gap = lh / 2;
        int w = Math.round(maxW * scale);
        int h = Math.round((lines * lh + Math.max(0, timers.size() - 1) * gap) * scale);
        return new int[] {w, h};
    }

    /** (x, y) 좌상단부터 타이머 스택을 그린다. 각 줄은 블록 폭 기준 가운데 정렬. */
    public static void drawStack(GuiGraphicsExtractor graphics, Font font, List<Timer> timers,
                          int x, int y, float scale, int alpha) {
        int lh = font.lineHeight;
        int gap = lh / 2;
        int maxW = 0;
        for (Timer t : timers) {
            maxW = Math.max(maxW, font.width(format(t.displayNanos())));
            if (!t.name().isEmpty()) {
                maxW = Math.max(maxW, font.width(t.name()));
            }
        }

        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (scale != 1.0f) {
            pose.scale(scale);
        }
        int cy = 0;
        for (Timer t : timers) {
            boolean finished = t.state() == Timer.State.FINISHED;
            int blockLines = t.name().isEmpty() ? 1 : 2;
            if (!(finished && t.blinkHidden())) {
                int rgb = finished ? 0xFF5555 : (t.color() & 0xFFFFFF);
                String time = format(t.displayNanos());
                int tx = (maxW - font.width(time)) / 2;
                graphics.text(font, time, tx, cy, (alpha << 24) | rgb);
                if (!t.name().isEmpty()) {
                    int na = (int) Math.round(alpha * 0.82);
                    int nx = (maxW - font.width(t.name())) / 2;
                    graphics.text(font, t.name(), nx, cy + lh, (na << 24) | 0xDCDCDC, false);
                }
            }
            cy += blockLines * lh + gap;
        }
        pose.popMatrix();
    }

    private static double clampScale(double v) {
        return HudUtil.clampScale(v);
    }

    private static double clampOpacity(double v) {
        return HudUtil.clampOpacity(v);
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
