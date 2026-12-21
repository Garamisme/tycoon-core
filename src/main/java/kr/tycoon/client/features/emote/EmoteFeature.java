package kr.tycoon.client.features.emote;

import kr.tycoon.client.I18n;
import java.util.List;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import net.minecraft.client.Minecraft;

public final class EmoteFeature implements Feature {

    @Override
    public String id() {
        return "emote";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(new ClientModule("emote", I18n.tr("이모트"),
            I18n.tr("B 키로 이모트 휠 — 켜면 같은 서버의 타이쿤 사용자에게 보이고, 남의 이모트도 보여요"), I18n.tr("편의"))
            .key(c -> c.keys.emote)
            // 스위치 = 공유 on/off. 꺼져 있어도 휠·재생은 되고 나만 보인다.
            .toggle(c -> c.modules.emoteShare, (c, v) -> c.modules.emoteShare = v)
            .action(() -> I18n.tr("이모트 휠 열기"),
                () -> McCompat.setScreen(Minecraft.getInstance(), new EmoteWheelScreen())));
    }

    @Override
    public void tick(Minecraft mc) {
        EmoteController.tick(mc);     // 재생 중인 이모트가 없으면 첫 줄에서 빠져나간다
        EmoteNet.tick(mc);            // 공유가 꺼져 있거나 같은 방이면 비교 몇 번으로 끝난다
    }
}
