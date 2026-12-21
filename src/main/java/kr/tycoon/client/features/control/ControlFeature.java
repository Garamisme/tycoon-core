package kr.tycoon.client.features.control;

import kr.tycoon.client.I18n;
import java.util.List;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import net.minecraft.client.Minecraft;

/** 자동 달리기. */
public final class ControlFeature implements Feature {

    @Override
    public String id() {
        return "control";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(
            new ClientModule("autosprint", I18n.tr("자동 달리기"), I18n.tr("토글 키로 자동 전진 달리기 (W 홀드 불필요)"), I18n.tr("조작"))
                .key(c -> c.keys.autoSprint)
                // 스위치가 곧 오토런 on/off. 실제 전진은 화면(허브)을 닫으면 시작된다.
                .toggle(c -> ToggleSprintController.isActive(),
                    (c, v) -> ToggleSprintController.setActive(v)));
    }

    @Override
    public void tick(Minecraft mc) {
        ToggleSprintController.tick(mc);
    }
}
