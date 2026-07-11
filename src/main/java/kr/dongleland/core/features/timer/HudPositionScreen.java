package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import kr.dongleland.core.KeyBindings;
import kr.dongleland.core.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * HUD 위치 변경 모드. 실제 타이머 HUD를 화면에 띄우고 마우스로 드래그해 위치를 정한다.
 * 화면 가운데 약간 아래의 [변경 완료] 버튼, ESC, 또는 C 로 설정 화면으로 돌아간다.
 */
public final class HudPositionScreen extends CoreScreen {

    private final Screen parent;
    private boolean dragging = false;
    private double dragOffX;
    private double dragOffY;

    public HudPositionScreen(Screen parent) {
        super(Component.literal("HUD 위치 변경"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("변경 완료"), b -> onClose())
            .bounds(this.width / 2 - 50, this.height / 2 + 20, 100, 20).build());
    }

    private String hudText() {
        long nanos = TimerService.displayNanos();
        if (!TimerService.visibleOnHud() || nanos == 0) {
            return "0:30"; // 위치 조정용 예시
        }
        return TimerHud.format(nanos);
    }

    private int hudX(int textW) {
        return (int) Math.round(clamp01(Config.get().timer.hudX) * Math.max(0, this.width - textW));
    }

    private int hudY(int lineH) {
        return (int) Math.round(clamp01(Config.get().timer.hudY) * Math.max(0, this.height - lineH));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            Font f = this.font;
            String text = hudText();
            int textW = f.width(text);
            int x = hudX(textW);
            int y = hudY(f.lineHeight);
            int pad = 3;
            if (event.x() >= x - pad && event.x() <= x + textW + pad
                && event.y() >= y - pad && event.y() <= y + f.lineHeight + pad) {
                dragging = true;
                dragOffX = event.x() - x;
                dragOffY = event.y() - y;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            Font f = this.font;
            int textW = f.width(hudText());
            Config c = Config.get();
            c.timer.hudX = clamp01((event.x() - dragOffX) / Math.max(1, this.width - textW));
            c.timer.hudY = clamp01((event.y() - dragOffY) / Math.max(1, this.height - f.lineHeight));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (dragging) {
            dragging = false;
            Config.get().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        try {
            if (KeyBindings.matchesQuickmenu(event)) { // C(리바인드 가능) → 설정 복귀
                onClose();
                return true;
            }
        } catch (Throwable ignored) {
            // 폴백
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;

        String hint = "타이머를 드래그해 위치를 정하세요 (완료: 버튼/ESC/C)";
        graphics.text(f, hint, this.width / 2 - f.width(hint) / 2, this.height / 2 - 10, 0xFFFFFFFF);

        // 실제 HUD (드래그 대상)
        String text = hudText();
        int textW = f.width(text);
        int x = hudX(textW);
        int y = hudY(f.lineHeight);
        int alpha = (int) Math.round(clampOpacity(Config.get().timer.hudOpacity) * 255.0);
        graphics.fill(x - 3, y - 3, x + textW + 3, y + f.lineHeight + 3, 0x60FFFF55);
        graphics.text(f, text, x, y, (alpha << 24) | 0xFFFFFF);
    }

    @Override
    public void onClose() {
        Config.get().save();
        Minecraft.getInstance().setScreen(parent);
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static double clampOpacity(double v) {
        return Math.max(0.1, Math.min(1.0, v));
    }
}
