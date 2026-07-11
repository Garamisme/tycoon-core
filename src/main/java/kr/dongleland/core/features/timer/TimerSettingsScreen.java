package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import kr.dongleland.core.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 타이머 HUD 설정: 표시 on/off, 투명도, 위치 변경. ESC로 타이머 화면 복귀. */
public final class TimerSettingsScreen extends CoreScreen {

    private final Screen parent;
    private Button hudToggle;

    public TimerSettingsScreen(Screen parent) {
        super(Component.literal("타이머 설정"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 200;
        int left = this.width / 2 - w / 2;
        int y = this.height / 2 - 30;

        hudToggle = Button.builder(hudToggleLabel(), b -> toggleHud())
            .bounds(left, y, w, 20).build();
        addRenderableWidget(hudToggle);
        addRenderableWidget(new OpacitySlider(left, y + 24, w, 20));
        addRenderableWidget(Button.builder(Component.literal("위치 변경"),
                b -> Minecraft.getInstance().setScreen(new HudPositionScreen(this)))
            .bounds(left, y + 48, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal("뒤로"), b -> onClose())
            .bounds(left, y + 76, w, 20).build());
    }

    private void toggleHud() {
        Config c = Config.get();
        c.timer.hudEnabled = !c.timer.hudEnabled;
        c.save();
        hudToggle.setMessage(hudToggleLabel());
    }

    private Component hudToggleLabel() {
        return Component.literal("HUD 표시: " + (Config.get().timer.hudEnabled ? "켜짐" : "꺼짐"));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, this.height / 2 - 52, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        Config.get().save();
        Minecraft.getInstance().setScreen(parent);
    }

    /** 투명도 드래그 슬라이더. 값 0..1 → 투명도 0.1..1.0. */
    private static final class OpacitySlider extends AbstractSliderButton {
        OpacitySlider(int x, int y, int w, int h) {
            // 슬라이더 값은 반드시 [0,1] — 설정값이 범위를 벗어나도 생성 실패하지 않게 클램프.
            super(x, y, w, h, Component.empty(),
                Math.max(0.0, Math.min(1.0, (Config.get().timer.hudOpacity - 0.1) / 0.9)));
            updateMessage();
        }

        private double opacity() {
            return 0.1 + this.value * 0.9;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("투명도: " + (int) Math.round(opacity() * 100.0) + "%"));
        }

        @Override
        protected void applyValue() {
            Config.get().timer.hudOpacity = opacity(); // 저장은 onClose
        }
    }
}
