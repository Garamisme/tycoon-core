package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 타이머 화면. 시:분:초 EditBox + 프리셋(10초/10분/1시간, 채우기만) + 시작/스톱워치/일시정지·재개/리셋
 * + HUD 표시 on/off·투명도 조절. 타이머 상태는 {@link TimerService}가 백그라운드로 유지한다.
 */
public final class TimerScreen extends Screen {

    private final Screen parent;
    private EditBox hours;
    private EditBox minutes;
    private EditBox seconds;
    private Button hudToggle;
    private int panelLeft;
    private int fieldsY;

    public TimerScreen(Screen parent) {
        super(Component.literal("타이머"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int panelW = 200;
        int left = this.width / 2 - panelW / 2;
        int top = this.height / 2 - 84;
        panelLeft = left;
        fieldsY = top;

        int fieldW = 56;
        int gap = 16;
        hours = numberField(left, top, fieldW);
        minutes = numberField(left + fieldW + gap, top, fieldW);
        seconds = numberField(left + 2 * (fieldW + gap), top, fieldW);
        addRenderableWidget(hours);
        addRenderableWidget(minutes);
        addRenderableWidget(seconds);

        // 프리셋 (채우기만 — 시작은 별도)
        int py = top + 34;
        addRenderableWidget(Button.builder(Component.literal("10초"), b -> preset(0, 0, 10))
            .bounds(left, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("10분"), b -> preset(0, 10, 0))
            .bounds(left + 68, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("1시간"), b -> preset(1, 0, 0))
            .bounds(left + 136, py, 60, 20).build());

        // 컨트롤
        int cy = top + 62;
        addRenderableWidget(Button.builder(Component.literal("시작"), b -> start())
            .bounds(left, cy, 92, 20).build());
        addRenderableWidget(Button.builder(Component.literal("스톱워치"), b -> TimerService.startStopwatch())
            .bounds(left + 100, cy, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("일시정지/재개"), b -> togglePause())
            .bounds(left, cy + 24, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("리셋"), b -> reset())
            .bounds(left + 104, cy + 24, 96, 20).build());

        // HUD 설정
        int sy = top + 114;
        hudToggle = Button.builder(hudToggleLabel(), b -> toggleHud())
            .bounds(left, sy, 100, 20).build();
        addRenderableWidget(hudToggle);
        addRenderableWidget(Button.builder(Component.literal("투명도 -"), b -> adjustOpacity(-0.1))
            .bounds(left + 104, sy, 44, 20).build());
        addRenderableWidget(Button.builder(Component.literal("투명도 +"), b -> adjustOpacity(0.1))
            .bounds(left + 152, sy, 44, 20).build());
    }

    private EditBox numberField(int x, int y, int w) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(6);
        box.setValue("0");
        return box;
    }

    private void preset(int h, int m, int s) {
        hours.setValue(Integer.toString(h));
        minutes.setValue(Integer.toString(m));
        seconds.setValue(Integer.toString(s));
    }

    private void start() {
        long duration = durationNanos();
        if (duration > 0) {
            TimerService.startCountdown(duration);
        }
    }

    private void togglePause() {
        TimerService.State s = TimerService.state();
        if (s == TimerService.State.RUNNING) {
            TimerService.pause();
        } else if (s == TimerService.State.PAUSED) {
            TimerService.resume();
        }
    }

    /** 1단계: 실행 중이면 타이머 리셋(IDLE). 2단계: 이미 IDLE이면 입력값을 0으로 초기화. */
    private void reset() {
        if (TimerService.state() != TimerService.State.IDLE) {
            TimerService.reset();
        } else {
            preset(0, 0, 0);
        }
    }

    private void toggleHud() {
        Config c = Config.get();
        c.timer.hudEnabled = !c.timer.hudEnabled;
        c.save();
        hudToggle.setMessage(hudToggleLabel());
    }

    private void adjustOpacity(double delta) {
        Config c = Config.get();
        double v = Math.max(0.1, Math.min(1.0, c.timer.hudOpacity + delta));
        c.timer.hudOpacity = Math.round(v * 10.0) / 10.0;
        c.save();
    }

    private Component hudToggleLabel() {
        return Component.literal("HUD: " + (Config.get().timer.hudEnabled ? "켜짐" : "꺼짐"));
    }

    private long durationNanos() {
        long totalSeconds = parse(hours) * 3600L + parse(minutes) * 60L + parse(seconds);
        return totalSeconds * 1_000_000_000L;
    }

    private long parse(EditBox box) {
        try {
            return Math.max(0, Long.parseLong(box.getValue().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, fieldsY - 28, 0xFFFFFFFF);
        graphics.text(f, "시", panelLeft, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "분", panelLeft + 72, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "초", panelLeft + 144, fieldsY - 10, 0xFFAAAAAA);

        int opacityPct = (int) Math.round(Config.get().timer.hudOpacity * 100.0);
        graphics.text(f, "투명도: " + opacityPct + "%", panelLeft, fieldsY + 138, 0xFFAAAAAA);

        String status = TimerService.state()
            + (TimerService.isCountdown() ? " (카운트다운) " : " (스톱워치) ")
            + TimerHud.format(TimerService.displayNanos());
        graphics.text(f, status, panelLeft, fieldsY + 152, 0xFF55FF55);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
