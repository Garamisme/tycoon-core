package kr.tycoon.client.features.hud;

import kr.tycoon.client.I18n;
import kr.tycoon.client.features.timer.TimerConfig;
import kr.tycoon.client.Config;
import kr.tycoon.client.features.timer.TimerHud;
import kr.tycoon.client.features.timer.TimerManager;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

/** 타이머 HUD를 통합 배치 대상으로 감싼다. */
final class TimerTarget implements HudTarget {

    @Override
    public String label() {
        return I18n.tr("타이머");
    }

    /** 실행 중인 타이머가 없으면 배치 화면에서는 시간 대신 이름을 보여준다. */
    private boolean idle() {
        return TimerManager.timers().isEmpty();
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

    @Override
    public int[] size(Font font) {
        float s = TimerHud.effectiveScale();
        if (idle()) {
            return new int[] {Math.round(font.width(label()) * s), Math.round(font.lineHeight * s)};
        }
        return TimerHud.contentSize(font, TimerManager.timers(), s);
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y) {
        float s = TimerHud.effectiveScale();
        if (!idle()) {
            TimerHud.drawStack(graphics, font, TimerManager.timers(), x, y, s, TimerHud.alpha());
            return;
        }
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (s != 1.0f) {
            pose.scale(s);
        }
        graphics.text(font, label(), 0, 0, (TimerHud.alpha() << 24) | 0xFFFFFF);
        pose.popMatrix();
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
        TimerConfig def = new TimerConfig();
        TimerConfig cfg = Config.get().timer;
        cfg.hudX = def.hudX;
        cfg.hudY = def.hudY;
        cfg.hudScale = def.hudScale;
        cfg.hudOpacity = def.hudOpacity;
    }
}
