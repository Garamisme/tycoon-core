package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 타이머 화면. 시:분:초 EditBox + 프리셋(10초/10분/1시간, <b>누적</b>) + 시작/스톱워치/일시정지·재개/리셋
 * + HUD on/off 토글·투명도 드래그 슬라이더. 타이머 상태는 {@link TimerService}가 백그라운드로 유지한다.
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
        int top = this.height / 2 - 96;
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

        // 프리셋: 누를수록 누적 (시작은 별도)
        int py = top + 34;
        addRenderableWidget(Button.builder(Component.literal("+10초"), b -> addPreset(10))
            .bounds(left, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+10분"), b -> addPreset(600))
            .bounds(left + 68, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+1시간"), b -> addPreset(3600))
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

        // HUD 설정: 토글 + 투명도, 위치(가로/세로) 드래그 슬라이더
        int sy = top + 114;
        hudToggle = Button.builder(hudToggleLabel(), b -> toggleHud())
            .bounds(left, sy, 100, 20).build();
        addRenderableWidget(hudToggle);
        addRenderableWidget(new OpacitySlider(left + 104, sy, 96, 20));

        int sy2 = top + 138;
        addRenderableWidget(new PositionSlider(left, sy2, 96, 20, "가로", true, Config.get().timer.hudX));
        addRenderableWidget(new PositionSlider(left + 104, sy2, 96, 20, "세로", false, Config.get().timer.hudY));
    }

    private EditBox numberField(int x, int y, int w) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(6);
        box.setValue("0");
        return box;
    }

    /** 현재 필드에 초를 누적하고 시:분:초로 재분배(carry). */
    private void addPreset(long addSeconds) {
        long total = parse(hours) * 3600L + parse(minutes) * 60L + parse(seconds) + addSeconds;
        setFields(total / 3600L, (total % 3600L) / 60L, total % 60L);
    }

    private void setFields(long h, long m, long s) {
        hours.setValue(Long.toString(h));
        minutes.setValue(Long.toString(m));
        seconds.setValue(Long.toString(s));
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

    /**
     * 실행/일시정지 중이면 멈추고 설정값 유지(1단계). IDLE이거나 이미 끝났으면(FINISHED)
     * 입력·표시를 0으로 완전 초기화 = 처음 상태.
     */
    private void reset() {
        TimerService.State s = TimerService.state();
        if (s == TimerService.State.RUNNING || s == TimerService.State.PAUSED) {
            TimerService.reset();
        } else { // IDLE 또는 FINISHED → 처음 상태
            setFields(0, 0, 0);
            TimerService.zero();
        }
    }

    private void toggleHud() {
        Config c = Config.get();
        c.timer.hudEnabled = !c.timer.hudEnabled;
        c.save();
        hudToggle.setMessage(hudToggleLabel());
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

        String status = TimerService.state()
            + (TimerService.isCountdown() ? " (카운트다운) " : " (스톱워치) ")
            + TimerHud.format(TimerService.displayNanos());
        graphics.text(f, status, panelLeft, fieldsY + 148, 0xFF55FF55);
    }

    @Override
    public void onClose() {
        Config.get().save(); // 슬라이더 등 미저장분 확정
        Minecraft.getInstance().setScreen(parent);
    }

    /** 투명도 드래그 슬라이더. 슬라이더값 0..1 → 투명도 0.1..1.0 (리니어). */
    private static final class OpacitySlider extends AbstractSliderButton {
        OpacitySlider(int x, int y, int w, int h) {
            super(x, y, w, h, Component.empty(), (Config.get().timer.hudOpacity - 0.1) / 0.9);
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
            Config.get().timer.hudOpacity = opacity(); // 저장은 화면 닫을 때(onClose)
        }
    }

    /** HUD 위치 슬라이더. 값 0..1 → 화면 내 가로/세로 비율 (기본: 가로 1.0=우, 세로 0.0=상). */
    private static final class PositionSlider extends AbstractSliderButton {
        private final String label;
        private final boolean horizontal;

        PositionSlider(int x, int y, int w, int h, String label, boolean horizontal, double initial) {
            super(x, y, w, h, Component.empty(), initial);
            this.label = label;
            this.horizontal = horizontal;
            updateMessage();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + (int) Math.round(this.value * 100.0) + "%"));
        }

        @Override
        protected void applyValue() {
            if (horizontal) {
                Config.get().timer.hudX = this.value;
            } else {
                Config.get().timer.hudY = this.value;
            }
        }
    }
}
