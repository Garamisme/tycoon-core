package kr.dongleland.core.features.hud;

import java.util.List;
import kr.dongleland.core.Config;
import kr.dongleland.core.features.timer.Timer;
import kr.dongleland.core.features.timer.TimerHud;
import kr.dongleland.core.features.timer.TimerManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 타이머 HUD를 통합 배치 대상으로 감싼다. */
final class TimerTarget implements HudTarget {

    private Timer sample;

    @Override
    public String label() {
        return "타이머";
    }

    @Override
    public String moduleId() {
        return "timer";
    }

    @Override
    public boolean enabled() {
        return Config.get().timer.hudEnabled;
    }

    @Override
    public void setEnabled(boolean on) {
        Config.get().timer.hudEnabled = on;
    }

    /** 실행 중 타이머가 없으면 위치 조정용 샘플 하나. */
    private List<Timer> timers() {
        List<Timer> active = TimerManager.timers();
        if (!active.isEmpty()) {
            return active;
        }
        if (sample == null) {
            sample = new Timer(true, 30_000_000_000L, "", 0xFFFFFF);
        }
        return List.of(sample);
    }

    @Override
    public int[] size(Font font) {
        return TimerHud.contentSize(font, timers(), TimerHud.effectiveScale());
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y) {
        TimerHud.drawStack(graphics, font, timers(), x, y,
            TimerHud.effectiveScale(), TimerHud.alpha());
    }

    @Override
    public double x() {
        return Config.get().timer.hudX;
    }

    @Override
    public double y() {
        return Config.get().timer.hudY;
    }

    @Override
    public void setPos(double x, double y) {
        Config c = Config.get();
        c.timer.hudX = x;
        c.timer.hudY = y;
    }

    @Override
    public double scale() {
        return Config.get().timer.hudScale;
    }

    @Override
    public void setScale(double scale) {
        Config.get().timer.hudScale = HudUtil.clampScale(scale);
    }

    @Override
    public void resetLayout() {
        Config.Timer def = new Config.Timer();
        Config.Timer cfg = Config.get().timer;
        cfg.hudX = def.hudX;
        cfg.hudY = def.hudY;
        cfg.hudScale = def.hudScale;
        cfg.hudOpacity = def.hudOpacity;
    }
}
