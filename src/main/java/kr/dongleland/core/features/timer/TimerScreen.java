package kr.dongleland.core.features.timer;

import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 타이머 화면. 시:분:초 EditBox + 프리셋(누적) + <b>통합 시작/일시정지/재개 버튼</b> + 스톱워치 + 리셋
 * + HUD on/off·투명도 슬라이더 + <b>마우스로 드래그해 HUD 위치 조정</b>.
 * 타이머 상태는 {@link TimerService}가 백그라운드로 유지한다.
 */
public final class TimerScreen extends Screen {

    private static final int PREVIEW_W = 72;
    private static final int PREVIEW_H = 14;

    private final Screen parent;
    private EditBox hours;
    private EditBox minutes;
    private EditBox seconds;
    private Button primaryButton;
    private Button hudToggle;
    private int panelLeft;
    private int fieldsY;

    private boolean dragging = false;
    private double dragOffX;
    private double dragOffY;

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

        // 프리셋: 누를수록 누적
        int py = top + 34;
        addRenderableWidget(Button.builder(Component.literal("+10초"), b -> addPreset(10))
            .bounds(left, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+10분"), b -> addPreset(600))
            .bounds(left + 68, py, 60, 20).build());
        addRenderableWidget(Button.builder(Component.literal("+1시간"), b -> addPreset(3600))
            .bounds(left + 136, py, 60, 20).build());

        // 통합 시작/일시정지/재개 + 스톱워치 + 리셋
        int cy = top + 62;
        primaryButton = Button.builder(primaryLabel(), b -> primaryAction())
            .bounds(left, cy, 100, 20).build();
        addRenderableWidget(primaryButton);
        addRenderableWidget(Button.builder(Component.literal("스톱워치"), b -> TimerService.startStopwatch())
            .bounds(left + 104, cy, 96, 20).build());
        addRenderableWidget(Button.builder(Component.literal("리셋"), b -> reset())
            .bounds(left, cy + 24, 100, 20).build());

        // HUD 설정: 토글 + 투명도(위치는 아래 미리보기를 드래그)
        int sy = top + 114;
        hudToggle = Button.builder(hudToggleLabel(), b -> toggleHud())
            .bounds(left, sy, 100, 20).build();
        addRenderableWidget(hudToggle);
        addRenderableWidget(new OpacitySlider(left + 104, sy, 96, 20));
    }

    private EditBox numberField(int x, int y, int w) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(6);
        box.setValue("0");
        return box;
    }

    // ---- 통합 버튼 ----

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
        long duration = durationNanos();
        if (duration > 0) {
            TimerService.startCountdown(duration);
        }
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

    // ---- 프리셋/입력 ----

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

    // ---- HUD 설정 ----

    private void toggleHud() {
        Config c = Config.get();
        c.timer.hudEnabled = !c.timer.hudEnabled;
        c.save();
        hudToggle.setMessage(hudToggleLabel());
    }

    private Component hudToggleLabel() {
        return Component.literal("HUD: " + (Config.get().timer.hudEnabled ? "켜짐" : "꺼짐"));
    }

    // ---- HUD 위치 미리보기 드래그 ----

    private int previewX() {
        return (int) Math.round(clamp01(Config.get().timer.hudX) * Math.max(0, this.width - PREVIEW_W));
    }

    private int previewY() {
        return (int) Math.round(clamp01(Config.get().timer.hudY) * Math.max(0, this.height - PREVIEW_H));
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            int px = previewX();
            int py = previewY();
            if (event.x() >= px && event.x() <= px + PREVIEW_W && event.y() >= py && event.y() <= py + PREVIEW_H) {
                dragging = true;
                dragOffX = event.x() - px;
                dragOffY = event.y() - py;
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (dragging) {
            Config c = Config.get();
            c.timer.hudX = clamp01((event.x() - dragOffX) / Math.max(1, this.width - PREVIEW_W));
            c.timer.hudY = clamp01((event.y() - dragOffY) / Math.max(1, this.height - PREVIEW_H));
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

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        refreshPrimary(); // 외부 상태 변화(종료 등)와 동기화

        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, fieldsY - 28, 0xFFFFFFFF);
        graphics.text(f, "시", panelLeft, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "분", panelLeft + 72, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "초", panelLeft + 144, fieldsY - 10, 0xFFAAAAAA);
        graphics.text(f, "아래 HUD 미리보기를 드래그해 위치 조정", panelLeft, fieldsY + 140, 0xFFAAAAAA);

        String status = TimerService.state()
            + (TimerService.isCountdown() ? " (카운트다운) " : " (스톱워치) ")
            + TimerHud.format(TimerService.displayNanos());
        graphics.text(f, status, panelLeft, fieldsY + 154, 0xFF55FF55);

        // 드래그 가능한 HUD 위치 미리보기
        int px = previewX();
        int py = previewY();
        graphics.fill(px - 2, py - 2, px + PREVIEW_W + 2, py + PREVIEW_H + 2, 0xA0303030);
        graphics.text(f, "[HUD] 드래그", px + 4, py + 3, 0xFFFFFF55);
    }

    @Override
    public void onClose() {
        Config.get().save(); // 슬라이더/드래그 미저장분 확정
        Minecraft.getInstance().setScreen(parent);
    }

    /** 투명도 드래그 슬라이더. 값 0..1 → 투명도 0.1..1.0. */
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
            Config.get().timer.hudOpacity = opacity(); // 저장은 onClose
        }
    }
}
