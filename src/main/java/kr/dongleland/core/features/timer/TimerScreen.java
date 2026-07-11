package kr.dongleland.core.features.timer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 타이머 화면. 시:분:초 EditBox + 프리셋 + 시작/스톱워치/일시정지·재개/리셋.
 * 타이머 상태는 {@link TimerService}가 백그라운드로 유지하므로 이 화면을 닫아도 계속 진행한다.
 */
public final class TimerScreen extends Screen {

    private final Screen parent;
    private EditBox hours;
    private EditBox minutes;
    private EditBox seconds;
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
        int top = this.height / 2 - 60;
        panelLeft = left;
        fieldsY = top;

        int fieldW = 56;
        int gap = 16;
        hours = numberField(left, top, fieldW, "0");
        minutes = numberField(left + fieldW + gap, top, fieldW, "0");
        seconds = numberField(left + 2 * (fieldW + gap), top, fieldW, "0");
        addRenderableWidget(hours);
        addRenderableWidget(minutes);
        addRenderableWidget(seconds);

        // 프리셋 (분 단위, 즉시 시작)
        int py = top + 34;
        addRenderableWidget(Button.builder(Component.literal("1분"), b -> preset(1))
            .bounds(left, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("5분"), b -> preset(5))
            .bounds(left + 68, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("10분"), b -> preset(10))
            .bounds(left + 136, py, 60, 20).build());

        // 컨트롤
        int cy = top + 62;
        addRenderableWidget(Button.builder(Component.literal("시작"), b -> start())
            .bounds(left, cy, 46, 20).build());
        addRenderableWidget(Button.builder(Component.literal("스톱워치"), b -> TimerService.startStopwatch())
            .bounds(left + 50, cy, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("일시정지/재개"), b -> togglePause())
            .bounds(left, cy + 24, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("리셋"), b -> TimerService.reset())
            .bounds(left + 104, cy + 24, 46, 20).build());
    }

    private EditBox numberField(int x, int y, int w, String initial) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(6);
        box.setValue(initial);
        return box;
    }

    private void preset(int minutesValue) {
        hours.setValue("0");
        minutes.setValue(Integer.toString(minutesValue));
        seconds.setValue("0");
        start();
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

    private long durationNanos() {
        long totalSeconds = parse(hours) * 3600L + parse(minutes) * 60L + parse(seconds);
        return totalSeconds * 1_000_000_000L;
    }

    private long parse(EditBox box) {
        try {
            long v = Long.parseLong(box.getValue().trim());
            return Math.max(0, v);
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

        String status = TimerService.state()
            + (TimerService.isCountdown() ? " (카운트다운) " : " (스톱워치) ")
            + TimerHud.format(TimerService.displayNanos());
        graphics.text(f, status, panelLeft, fieldsY + 116, 0xFF55FF55);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
