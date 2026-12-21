package kr.tycoon.client.features.timer;

import kr.tycoon.client.I18n;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.hud.HudFeature;
import kr.tycoon.client.features.hud.HudUtil;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;
import net.minecraft.client.Minecraft;

public final class TimerFeature implements Feature {

    @Override
    public String id() {
        return "timer";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(new ClientModule("timer", I18n.tr("타이머"), I18n.tr("카운트다운·스톱워치 + 화면 HUD"), I18n.tr("도구"))
            .key(c -> c.keys.timer)
            .quick(c -> c.modules.quickTimer, (c, v) -> c.modules.quickTimer = v)
            .opts(() -> List.of(
                Opt.toggle(I18n.tr("HUD 표시"), () -> Config.get().timer.hudEnabled,
                    v -> Config.get().timer.hudEnabled = v),
                Opt.slider(I18n.tr("투명도"), 0.1, 1.0, 0.0,
                    () -> Config.get().timer.hudOpacity,
                    v -> Config.get().timer.hudOpacity = HudUtil.clampOpacity(v),
                    () -> Math.round(Config.get().timer.hudOpacity * 100.0) + "%"),
                Opt.toggle(I18n.tr("알림음"), () -> Config.get().timer.sound,
                    v -> Config.get().timer.sound = v),
                Opt.slider(I18n.tr("알림 시간"), 1, 60, 1,
                    () -> Config.get().timer.alarmSeconds,
                    v -> Config.get().timer.alarmSeconds = (int) Math.round(v),
                    () -> Config.get().timer.alarmSeconds + I18n.tr("초")),
                Opt.percent(I18n.tr("알림 크기"), () -> Config.get().timer.alarmVolume,
                    v -> Config.get().timer.alarmVolume = v),
                Opt.action(I18n.tr("위치·크기 조절"), HudFeature::openHudLayout)))
            .action(() -> I18n.tr("타이머 열기"), () -> {
                Minecraft mc = Minecraft.getInstance();
                McCompat.setScreen(mc, new TimerScreen(McCompat.screen(mc)));
            }));
    }

    @Override
    public void tick(Minecraft mc) {
        TimerManager.update();
    }
}
