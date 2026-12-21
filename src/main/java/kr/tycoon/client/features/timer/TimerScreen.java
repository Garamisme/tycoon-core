package kr.tycoon.client.features.timer;

import kr.tycoon.client.I18n;
import java.util.List;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 타이머 창. 실행 중 타이머(최대 4개, 클릭=재설정/일시정지/삭제) + [타이머 추가] + 최근 타이머(클릭=즉시 시작).
 * 추가/재설정은 {@link TimerSetupScreen} 으로.
 */
public final class TimerScreen extends CoreScreen {

    private static final int PANEL_W = 260;
    private static final int ROW_H = 24;

    private final Screen parent;
    private int left;
    private int top;
    private int recentsY;

    public TimerScreen(Screen parent) {
        super(Component.literal(I18n.tr("타이머")));
        this.parent = parent;
    }

    private int runY(int i) {
        return top + 22 + i * ROW_H;
    }

    @Override
    protected void init() {
        left = this.width / 2 - PANEL_W / 2;
        top = this.height / 2 - 96;

        int addY = runY(TimerManager.MAX) + 4;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("＋ 타이머 추가")),
                b -> McCompat.setScreen(Minecraft.getInstance(), new TimerSetupScreen(this)))
            .bounds(left, addY, PANEL_W, 20).build());

        recentsY = addY + 34;

        int footY = recentsY + 30;
        int half = (PANEL_W - 8) / 2;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("타이머 설정")),
                b -> McCompat.setScreen(Minecraft.getInstance(), new TimerSettingsScreen(this)))
            .bounds(left, footY, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("닫기")), b -> onClose())
            .bounds(left + half + 8, footY, half, 20).build());
    }

    // ── 실행 중 행의 클릭 영역 ───────────────────────────────────────────────
    private int settingsX() {
        return left + PANEL_W - 62;
    }

    private int removeX() {
        return left + PANEL_W - 20;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) {
            double mx = event.x();
            double my = event.y();
            List<Timer> timers = TimerManager.timers();
            for (int i = 0; i < timers.size() && i < TimerManager.MAX; i++) {
                int ry = runY(i);
                if (my >= ry && my < ry + ROW_H - 2 && mx >= left && mx < left + PANEL_W) {
                    Timer t = timers.get(i);
                    if (mx >= removeX()) {
                        TimerManager.remove(t);
                    } else if (mx >= settingsX()) {
                        McCompat.setScreen(Minecraft.getInstance(), new TimerSetupScreen(this, t));
                    } else {
                        t.togglePause();
                    }
                    return true;
                }
            }
            // 최근 타이머 pill 클릭 → 즉시 시작
            List<TimerConfig.Recent> recents = TimerManager.recents();
            int rx = left;
            for (TimerConfig.Recent r : recents) {
                int w = pillW(r);
                if (rx + w > left + PANEL_W) {
                    break;
                }
                if (in(mx, my, rx, recentsY, w, 18)) {
                    TimerManager.add(r.countdown, r.seconds * 1_000_000_000L, r.name, r.color);
                    return true;
                }
                rx += w + 4;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    private int pillW(TimerConfig.Recent r) {
        return this.font.width(pillLabel(r)) + 14;
    }

    private String pillLabel(TimerConfig.Recent r) {
        String base = r.name.isEmpty() ? (r.countdown ? TimerHud.format(r.seconds * 1_000_000_000L) : I18n.tr("스톱워치")) : r.name;
        return base;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        Font f = this.font;
        g.text(f, I18n.tr("타이머"), this.width / 2 - f.width(I18n.tr("타이머")) / 2, top - 16, 0xFFFFFFFF);
        g.text(f, I18n.tr("실행 중 (%d/%d)", TimerManager.timers().size(), TimerManager.MAX), left, top + 10, 0xFFAAAAAA);

        List<Timer> timers = TimerManager.timers();
        for (int i = 0; i < TimerManager.MAX; i++) {
            int ry = runY(i);
            boolean hover = mouseY >= ry && mouseY < ry + ROW_H - 2 && mouseX >= left && mouseX < left + PANEL_W;
            g.fill(left, ry, left + PANEL_W, ry + ROW_H - 2, hover && i < timers.size() ? 0x33FFFFFF : 0x22000000);
            if (i < timers.size()) {
                Timer t = timers.get(i);
                boolean fin = t.state() == Timer.State.FINISHED;
                int rgb = fin ? 0xFF5555 : (t.color() & 0xFFFFFF);
                g.fill(left + 3, ry + 5, left + 6, ry + ROW_H - 7, 0xFF000000 | rgb);
                String nm = t.name().isEmpty() ? I18n.tr("(이름 없음)") : t.name();
                g.text(f, nm, left + 12, ry + 3, 0xFF000000 | rgb, false);
                String time = TimerHud.format(t.displayNanos())
                    + (t.state() == Timer.State.PAUSED ? " ⏸" : "");
                g.text(f, time, left + 12, ry + 13, 0xFFCFCFCF, false);
                int by = ry + (ROW_H - 2 - f.lineHeight) / 2;
                g.text(f, I18n.tr("설정"), settingsX(), by, 0xFFBFD8FF, false);
                g.text(f, "✕", removeX(), by, 0xFFF7A0A0, false);
            } else {
                g.text(f, I18n.tr("— 비어 있음 —"), left + 12, ry + 8, 0xFF666666, false);
            }
        }

        // 최근 타이머 pill
        g.text(f, I18n.tr("최근 타이머"), left, recentsY - 12, 0xFFAAAAAA);
        List<TimerConfig.Recent> recents = TimerManager.recents();
        if (recents.isEmpty()) {
            g.text(f, I18n.tr("최근 사용한 타이머가 없습니다"), left, recentsY + 4, 0xFF666666, false);
        }
        int rx = left;
        TimerConfig.Recent hovered = null;
        for (TimerConfig.Recent r : recents) {
            int w = pillW(r);
            if (rx + w > left + PANEL_W) {
                break;
            }
            boolean hov = in(mouseX, mouseY, rx, recentsY, w, 18);
            g.fill(rx, recentsY, rx + w, recentsY + 18, hov ? 0x40FFFFFF : 0x28FFFFFF);
            g.fill(rx, recentsY, rx + 3, recentsY + 18, 0xFF000000 | (r.color & 0xFFFFFF));
            g.text(f, pillLabel(r), rx + 7, recentsY + 5, 0xFFEEEEEE, false);
            if (hov) {
                hovered = r;
            }
            rx += w + 4;
        }
        if (hovered != null) {
            String tip = (hovered.name.isEmpty() ? I18n.tr("(이름 없음)") : hovered.name) + " · "
                + (hovered.countdown ? TimerHud.format(hovered.seconds * 1_000_000_000L) : I18n.tr("스톱워치"));
            int tw = f.width(tip) + 8;
            int tx = Math.min(mouseX + 8, this.width - tw - 2);
            int ty = mouseY - 14;
            g.fill(tx, ty, tx + tw, ty + 12, 0xF0000000);
            g.text(f, tip, tx + 4, ty + 2, 0xFFFFFFFF, false);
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
