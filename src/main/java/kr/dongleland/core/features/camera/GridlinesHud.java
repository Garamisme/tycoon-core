package kr.dongleland.core.features.camera;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 3분할(rule of thirds) 구도선. 포토 모드 && G 토글 시 반투명 흰색 선 4개. */
public final class GridlinesHud {

    private static final int LINE_COLOR = 0x60FFFFFF;

    private GridlinesHud() {
    }

    public static void render(GuiGraphicsExtractor graphics) {
        if (!PhotoModeController.isActive() || !PhotoModeController.isGridlines()) {
            return;
        }
        if (ScreenshotService.isSuppressingGridlines()) {
            return; // 촬영 프레임에서는 구도선 제외 (사진에 안 찍히게)
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        int x1 = w / 3;
        int x2 = 2 * w / 3;
        int y1 = h / 3;
        int y2 = 2 * h / 3;
        graphics.fill(x1, 0, x1 + 1, h, LINE_COLOR);
        graphics.fill(x2, 0, x2 + 1, h, LINE_COLOR);
        graphics.fill(0, y1, w, y1 + 1, LINE_COLOR);
        graphics.fill(0, y2, w, y2 + 1, LINE_COLOR);
    }
}
