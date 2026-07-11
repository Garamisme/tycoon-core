package kr.dongleland.core.features.timer;

import kr.dongleland.core.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 타이머 화면. 시:분:초 EditBox + 프리셋(누적) + 통합 시작/일시정지/재개 + 스톱워치 + 리셋 + 설정.
 * HUD on/off·투명도·위치는 [설정] → {@link TimerSettingsScreen} 으로 분리했다.
 */
public final class TimerScreen extends CoreScreen {

    private final Screen parent;
    private EditBox hours;
    private EditBox minutes;
    private EditBox seconds;
    private Button primaryButton;
    private Button modeButton;
    private boolean stopwatchMode = false;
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
        hours = numberField(left, top, fieldW);
        minutes = numberField(left + fieldW + gap, top, fieldW);
        seconds = numberField(left + 2 * (fieldW + gap), top, fieldW);
        addRenderableWidget(hours);
        addRenderableWidget(minutes);
        addRenderableWidget(seconds);

        int py = top + 34;
        addRenderableWidget(Button.builder(Component.literal("+10초"), b -> addPreset(10))
            .bounds(left, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+10분"), b -> addPreset(600))
            .bounds(left + 68, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+1시간"), b -> addPreset(3600))
            .bounds(left + 136, py, 60, 20).build());

        int cy = top + 62;
        primaryButton = Button.builder(primaryLabel(), b -> primaryAction())
            .bounds(left, cy, 100, 20).build();
        addRenderableWidget(primaryButton);
        modeButton = Button.builder(modeButtonLabel(), b -> toggleMode())
            .bounds(left + 104, cy, 96, 20).build();
        addRenderableWidget(modeButton);
        addRenderableWidget(Button.builder(Component.literal("리셋"), b -> reset())
            .bounds(left, cy + 24, 100, 20).build());
        addRenderableWidget(Button.builder(Component.literal("설정"),
                b -> Minecraft.getInstance().setScreen(new TimerSettingsScreen(this)))
            .bounds(left + 104, cy + 24, 96, 20).build());
    }

    private EditBox numberField(int x, int y, int w) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(6);
        box.setValue("0");
        return box;
    }

    private void primaryAction() {
        switch (TimerService.state()) {
            case RUNNING -> TimerService.pause();
            case PAUSED -> TimerService.resume();
            default -> start(); // IDLE / FINISHED
        }
        refreshPrimary();
    }

    private Component primaryLabel() {
        return Component.literal(switch (TimerService.state()) {
            case RUNNING -> "일시정지";
            case PAUSED -> "재개";
            default -> "시작";
        });
    }

    private void refreshPrimary() {
        if (primaryButton != null) {
            primaryButton.setMessage(primaryLabel());
        }
    }

    private void start() {
        if (stopwatchMode) {
            TimerService.startStopwatch();
        } else {
            long duration = durationNanos();
            if (duration > 0) {
                TimerService.startCountdown(duration);
            }
        }
    }

    /** 스톱워치 ↔ 타이머 모드 토글. 진행 중이던 기능은 중단·초기화하고 전환한다. */
    private void toggleMode() {
        stopwatchMode = !stopwatchMode;
        modeButton.setMessage(modeButtonLabel());
        TimerService.zero(); // 실행 중이면 중단 + 표시 0
        setFields(0, 0, 0);
        refreshPrimary();
    }

    private Component modeButtonLabel() {
        return Component.literal(stopwatchMode ? "타이머" : "스톱워치");
    }

    /** 실행/일시정지 중이면 멈추고 설정값 유지. IDLE/FINISHED면 입력·표시를 0으로(처음 상태). */
    private void reset() {
        TimerService.State s = TimerService.state();
        if (s == TimerService.State.RUNNING || s == TimerService.State.PAUSED) {
            TimerService.reset();
        } else {
            setFields(0, 0, 0);
            TimerService.zero();
        }
    }

    private void addPreset(long addSeconds) {
        long total = parse(hours) * 3600L + parse(minutes) * 60L + parse(seconds) + addSeconds;
        setFields(total / 3600L, (total % 3600L) / 60L, total % 60L);
    }

    private void setFields(long h, long m, long s) {
        hours.setValue(Long.toString(h));
        minutes.setValue(Long.toString(m));
        seconds.setValue(Long.toString(s));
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
        refreshPrimary();
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, fieldsY - 28, 0xFFFFFFFF);
        // 시/분/초 라벨을 각 입력칸 위 중앙에
        int fieldW = 56;
        graphics.text(f, "시", panelLeft + fieldW / 2 - f.width("시") / 2, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "분", panelLeft + 72 + fieldW / 2 - f.width("분") / 2, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "초", panelLeft + 144 + fieldW / 2 - f.width("초") / 2, fieldsY - 10, 0xFFAAAAAA);

        String status = TimerService.state()
            + (TimerService.isCountdown() ? " (카운트다운) " : " (스톱워치) ")
            + TimerHud.format(TimerService.displayNanos());
        graphics.text(f, status, this.width / 2 - f.width(status) / 2, fieldsY + 116, 0xFF55FF55);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
