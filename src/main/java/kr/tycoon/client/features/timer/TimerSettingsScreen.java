package kr.tycoon.client.features.timer;

import kr.tycoon.client.I18n;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import kr.tycoon.client.features.hud.HudLayoutScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 타이머 HUD 설정: 표시 on/off, 투명도, 크기, 위치 변경. ESC로 타이머 화면 복귀. */
public final class TimerSettingsScreen extends CoreScreen {

    private final Screen parent;
    private Button hudToggle;

    public TimerSettingsScreen(Screen parent) {
        super(Component.literal(I18n.tr("타이머 설정")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 200;
        int left = this.width / 2 - w / 2;
        int y = this.height / 2 - 66;

        hudToggle = Button.builder(hudToggleLabel(), b -> toggleHud())
            .bounds(left, y, w, 20).build();
        addRenderableWidget(hudToggle);
        addRenderableWidget(new OpacitySlider(left, y + 24, w, 20));
        addRenderableWidget(new ScaleSlider(left, y + 48, w, 20));
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("위치 변경")),
                b -> McCompat.setScreen(Minecraft.getInstance(), new HudLayoutScreen(this)))
            .bounds(left, y + 72, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("초기화")), b -> resetTimerSettings())
            .bounds(left, y + 96, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("뒤로")), b -> onClose())
            .bounds(left, y + 120, w, 20).build());
    }

    /** 사용 기록·HUD 위치·투명도·크기를 기본값으로 되돌린다. */
    private void resetTimerSettings() {
        Config c = Config.get();
        TimerConfig def = new TimerConfig();
        c.timer.recents.clear();
        c.timer.hudX = def.hudX;
        c.timer.hudY = def.hudY;
        c.timer.hudOpacity = def.hudOpacity;
        c.timer.hudScale = def.hudScale;
        c.save();
        McCompat.setScreen(Minecraft.getInstance(), new TimerSettingsScreen(parent)); // 슬라이더도 기본값으로 새로 그림
    }

    private void toggleHud() {
        Config c = Config.get();
        c.timer.hudEnabled = !c.timer.hudEnabled;
        c.save();
        hudToggle.setMessage(hudToggleLabel());
    }

    private Component hudToggleLabel() {
        return Component.literal(I18n.tr("HUD 표시: ") + (Config.get().timer.hudEnabled ? I18n.tr("켜짐") : I18n.tr("꺼짐")));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, this.height / 2 - 78, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        Config.get().save();
        McCompat.setScreen(Minecraft.getInstance(), parent);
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
            setMessage(Component.literal(I18n.tr("투명도: ") + (int) Math.round(opacity() * 100.0) + "%"));
        }

        @Override
        protected void applyValue() {
            Config.get().timer.hudOpacity = opacity(); // 저장은 onClose
        }
    }

    /** 크기 드래그 슬라이더. 값 0..1 → 배율 0.5..3.0. */
    private static final class ScaleSlider extends AbstractSliderButton {
        ScaleSlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(),
                Math.max(0.0, Math.min(1.0, (Config.get().timer.hudScale - 0.5) / 2.5)));
            updateMessage();
        }

        private double scale() {
            return 0.5 + this.value * 2.5;
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(I18n.tr("크기: ") + (int) Math.round(scale() * 100.0) + "%"));
        }

        @Override
        protected void applyValue() {
            Config.get().timer.hudScale = scale(); // 저장은 onClose
        }
    }
}
