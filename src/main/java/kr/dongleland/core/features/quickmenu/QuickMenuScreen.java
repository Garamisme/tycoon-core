package kr.dongleland.core.features.quickmenu;

import kr.dongleland.core.KeyBindings;
import kr.dongleland.core.features.CoreScreen;
import kr.dongleland.core.features.calc.CalcScreen;
import kr.dongleland.core.features.camera.CameraScreen;
import kr.dongleland.core.features.timer.TimerScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * 퀵메뉴 (C 키). 바닐라 Button 3개 가로 배열: [계산기] [타이머] [카메라].
 * 1/2/3 단축키, ESC/C 로 닫힘. 각 버튼은 하위 Screen 으로 전환.
 */
public final class QuickMenuScreen extends CoreScreen {

    private static final int GLFW_KEY_1 = 49;
    private static final int GLFW_KEY_2 = 50;
    private static final int GLFW_KEY_3 = 51;

    public QuickMenuScreen() {
        super(Component.literal("동글랜드 퀵메뉴"));
    }

    @Override
    protected void init() {
        int btnW = 80;
        int btnH = 20;
        int gap = 8;
        int totalW = btnW * 3 + gap * 2;
        int left = this.width / 2 - totalW / 2;
        int y = this.height / 2 - btnH / 2;

        addRenderableWidget(Button.builder(Component.literal("계산기"), b -> openCalc())
            .bounds(left, y, btnW, btnH).build());
        addRenderableWidget(Button.builder(Component.literal("타이머"), b -> openTimer())
            .bounds(left + (btnW + gap), y, btnW, btnH).build());
        addRenderableWidget(Button.builder(Component.literal("셀프 카메라"), b -> openCamera())
            .bounds(left + 2 * (btnW + gap), y, btnW, btnH).build());
    }

    private void openCalc() {
        Minecraft.getInstance().setScreen(new CalcScreen(this));
    }

    private void openTimer() {
        Minecraft.getInstance().setScreen(new TimerScreen(this));
    }

    private void openCamera() {
        Minecraft.getInstance().setScreen(new CameraScreen(this));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font font = this.font;
        String title = getTitle().getString();
        graphics.text(font, title, this.width / 2 - font.width(title) / 2, this.height / 2 - 40, 0xFFFFFFFF);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        try {
            if (KeyBindings.matchesQuickmenu(event)) {
                onClose();
                return true;
            }
        } catch (Throwable ignored) {
            // 폴백: 바닐라 키 처리로.
        }
        switch (key) {
            case GLFW_KEY_1 -> {
                openCalc();
                return true;
            }
            case GLFW_KEY_2 -> {
                openTimer();
                return true;
            }
            case GLFW_KEY_3 -> {
                openCamera();
                return true;
            }
            default -> {
            }
        }
        return super.keyPressed(event);
    }
}
