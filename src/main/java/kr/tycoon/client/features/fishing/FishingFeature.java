package kr.tycoon.client.features.fishing;

import kr.tycoon.client.I18n;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;
import net.minecraft.client.Minecraft;

public final class FishingFeature implements Feature {

    @Override
    public String id() {
        return "fishing";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(new ClientModule("fishing", I18n.tr("낚시 조절"),
            I18n.tr("다른 사람 입질음은 끄고, 내 입질음만 거리와 무관하게 일정한 크기로"), I18n.tr("편의"))
            .toggle(c -> c.modules.fishing, (c, v) -> c.modules.fishing = v)
            .opts(() -> List.of(
                Opt.percent(I18n.tr("내 입질음 볼륨"), () -> Config.get().fishing.myBiteVolume,
                    v -> Config.get().fishing.myBiteVolume = v))));
    }

    @Override
    public void tick(Minecraft mc) {
        FishingController.tick(mc);   // 모듈이 꺼져 있으면 첫 줄에서 빠져나간다
    }
}
