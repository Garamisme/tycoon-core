package kr.tycoon.client.features.whisper;

import java.util.List;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import net.minecraft.client.Minecraft;

public final class WhisperFeature implements Feature {

    @Override
    public String id() {
        return "whisper";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(new ClientModule("whisper", "귓속말",
            "whisper 플러그인을 쓰는 서버에서 귓속말을 별도 창으로 모아보기", "채팅")
            .key(c -> c.keys.whisper)
            .quick(c -> c.modules.quickWhisper, (c, v) -> c.modules.quickWhisper = v)
            .action(() -> "귓속말 열기", () -> {
                Minecraft mc = Minecraft.getInstance();
                McCompat.setScreen(mc, new WhisperScreen(McCompat.screen(mc)));
            }));
    }
}
