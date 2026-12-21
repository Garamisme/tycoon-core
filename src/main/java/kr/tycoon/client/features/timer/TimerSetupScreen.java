package kr.tycoon.client.features.timer;

import kr.tycoon.client.I18n;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/** 타이머 세팅: 이름(≤10) + 색 선택 + 시:분:초(또는 스톱워치) → 시작. editing 이 있으면 재설정(교체). */
public final class TimerSetupScreen extends CoreScreen {

    // 빨간색(0xFF5555)은 종료 표시 색이라 제외.
    static final int[] PALETTE = {
        0xFFFFFF, 0x55FF55, 0x5599FF, 0xFFEE55, 0xC08AF0, 0x55FFFF, 0xFFAA33, 0xFF88CC, 0x66FFCC
    };
    private static final int SW = 18;
    private static final int SW_GAP = 4;
    private static final int PANEL_W = 220;
    private static final int FIELD_W = 60;
    private static final int FIELD_GAP = 20;

    private final Screen parent;
    private final Timer editing;
    private EditBox nameBox;
    private EditBox hours;
    private EditBox minutes;
    private EditBox seconds;
    private Button modeButton;
    private int colorIndex;
    private boolean stopwatch;
    private int left;
    private int titleY;
    private int nameLabelY;
    private int hmsLabelY;
    private int colorLabelY;
    private int swatchY;
    private long origH;
    private long origM;
    private long origS;
    private boolean resetToZeroNext;

    public TimerSetupScreen(Screen parent) {
        this(parent, null);
    }

    public TimerSetupScreen(Screen parent, Timer editing) {
        super(Component.literal(I18n.tr("타이머 설정")));
        this.parent = parent;
        this.editing = editing;
        if (editing != null) {
            colorIndex = nearest(editing.color());
            stopwatch = !editing.isCountdown();
        }
    }

    @Override
    protected void init() {
        left = this.width / 2 - PANEL_W / 2;

        // 일정 간격 세로 레이아웃(라벨↔필드 겹침 없이, 화면 안에 들어오게).
        int y = this.height / 2 - 101;
        titleY = y;             y += 13;
        nameLabelY = y;         y += 10;
        int nameBoxY = y;       y += 20 + 8;
        hmsLabelY = y;          y += 10;
        int fieldsY = y;        y += 20 + 8;
        int presetY = y;        y += 20 + 10;
        colorLabelY = y;        y += 10;
        swatchY = y;            y += SW + 10;
        int modeStartY = y;     y += 20 + 6;
        int backY = y;

        nameBox = new EditBox(this.font, left, nameBoxY, PANEL_W, 20, Component.literal(""));
        nameBox.setMaxLength(10);
        if (editing != null) {
            nameBox.setValue(editing.name());
        }
        addRenderableWidget(nameBox);

        hours = numberField(left, fieldsY, FIELD_W);
        minutes = numberField(left + FIELD_W + FIELD_GAP, fieldsY, FIELD_W);
        seconds = numberField(left + 2 * (FIELD_W + FIELD_GAP), fieldsY, FIELD_W);
        if (editing != null && editing.isCountdown()) {
            long tot = editing.durationNanos() / 1_000_000_000L;
            hours.setValue(Long.toString(tot / 3600));
            minutes.setValue(Long.toString((tot % 3600) / 60));
            seconds.setValue(Long.toString(tot % 60));
        }
        addRenderableWidget(hours);
        addRenderableWidget(minutes);
        addRenderableWidget(seconds);
        origH = parse(hours);
        origM = parse(minutes);
        origS = parse(seconds);

        int pbw = 50;
        int pgap = 6;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("+17분")), b -> addPreset(1020))
            .bounds(left, presetY, pbw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("+1시간")), b -> addPreset(3600))
            .bounds(left + (pbw + pgap), presetY, pbw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("+6시간")), b -> addPreset(21600))
            .bounds(left + 2 * (pbw + pgap), presetY, pbw, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("리셋")), b -> onReset())
            .bounds(left + 3 * (pbw + pgap), presetY, pbw, 20).build());

        int half = (PANEL_W - 8) / 2;
        modeButton = Button.builder(modeLabel(), b -> toggleMode()).bounds(left, modeStartY, half, 20).build();
        addRenderableWidget(modeButton);
        addRenderableWidget(Button.builder(Component.literal(editing == null ? I18n.tr("시작") : I18n.tr("적용")),
                b -> start()).bounds(left + half + 8, modeStartY, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("뒤로")), b -> onClose())
            .bounds(left, backY, PANEL_W, 20).build());
    }

    private EditBox numberField(int x, int y, int w) {
        EditBox box = new EditBox(this.font, x, y, w, 20, Component.literal(""));
        box.setMaxLength(6);
        box.setValue("0");
        return box;
    }

    private void toggleMode() {
        stopwatch = !stopwatch;
        modeButton.setMessage(modeLabel());
    }

    private Component modeLabel() {
        return Component.literal(stopwatch ? I18n.tr("모드: 스톱워치") : I18n.tr("모드: 타이머"));
    }

    private void addPreset(long addSeconds) {
        long total = parse(hours) * 3600L + parse(minutes) * 60L + parse(seconds) + addSeconds;
        setFields(total / 3600L, (total % 3600L) / 60L, total % 60L);
        resetToZeroNext = false; // 시간을 바꾸면 리셋은 다시 '원래값' 단계부터.
    }

    /** 리셋 2단계: 1번=원래 설정값으로(작동 중이면 되돌리고 일시정지), 2번=0으로(작동 중이면 정지). */
    private void onReset() {
        if (!resetToZeroNext) {
            setFields(origH, origM, origS);
            if (editing != null) {
                editing.resetToFullPaused();
            }
            resetToZeroNext = true;
        } else {
            setFields(0, 0, 0);
            if (editing != null) {
                TimerManager.remove(editing);
            }
            resetToZeroNext = false;
        }
    }

    private void setFields(long h, long m, long s) {
        hours.setValue(Long.toString(h));
        minutes.setValue(Long.toString(m));
        seconds.setValue(Long.toString(s));
    }

    private long parse(EditBox box) {
        try {
            return Math.max(0, Long.parseLong(box.getValue().trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void start() {
        int color = PALETTE[colorIndex];
        String name = nameBox.getValue().trim();
        if (stopwatch) {
            TimerManager.add(false, 0, name, color);
        } else {
            long secs = parse(hours) * 3600L + parse(minutes) * 60L + parse(seconds);
            if (secs <= 0) {
                return; // 0이면 시작 안 함
            }
            TimerManager.add(true, secs * 1_000_000_000L, name, color);
        }
        if (editing != null) {
            TimerManager.remove(editing);
        }
        onClose();
    }

    private static int nearest(int rgb) {
        rgb &= 0xFFFFFF;
        for (int i = 0; i < PALETTE.length; i++) {
            if (PALETTE[i] == rgb) {
                return i;
            }
        }
        return 0;
    }

    private int swatchX(int i) {
        return left + i * (SW + SW_GAP);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            for (int i = 0; i < PALETTE.length; i++) {
                if (in(event.x(), event.y(), swatchX(i), swatchY, SW, SW)) {
                    colorIndex = i;
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        Font f = this.font;
        g.text(f, editing == null ? I18n.tr("새 타이머") : I18n.tr("타이머 재설정"), left, titleY, 0xFFFFFFFF);
        g.text(f, I18n.tr("이름 (최대 10자)"), left, nameLabelY, 0xFFAAAAAA);
        g.text(f, I18n.tr("시"), left + 30 - f.width(I18n.tr("시")) / 2, hmsLabelY, 0xFFAAAAAA);
        g.text(f, I18n.tr("분"), left + 110 - f.width(I18n.tr("분")) / 2, hmsLabelY, 0xFFAAAAAA);
        g.text(f, I18n.tr("초"), left + 190 - f.width(I18n.tr("초")) / 2, hmsLabelY, 0xFFAAAAAA);
        g.text(f, I18n.tr("색상"), left, colorLabelY, 0xFFAAAAAA);
        for (int i = 0; i < PALETTE.length; i++) {
            int x = swatchX(i);
            g.fill(x, swatchY, x + SW, swatchY + SW, 0xFF000000 | PALETTE[i]);
            int edge = i == colorIndex ? 0xFFFFFFFF : 0x55000000;
            g.fill(x, swatchY, x + SW, swatchY + 1, edge);
            g.fill(x, swatchY + SW - 1, x + SW, swatchY + SW, edge);
            g.fill(x, swatchY, x + 1, swatchY + SW, edge);
            g.fill(x + SW - 1, swatchY, x + SW, swatchY + SW, edge);
            if (i == colorIndex) {
                g.fill(x - 1, swatchY - 1, x + SW + 1, swatchY, 0xFFFFFFFF);
                g.fill(x - 1, swatchY + SW, x + SW + 1, swatchY + SW + 1, 0xFFFFFFFF);
            }
        }
    }

    private static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    @Override
    public void onClose() {
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }
}
