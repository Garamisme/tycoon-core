package kr.tycoon.client.features.chat;

import kr.tycoon.client.I18n;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import kr.tycoon.client.Config;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;

public final class ChatFeature implements Feature {

    private static final String[] TIME_FORMATS = {"14:59", "14:59:30", "오후 2:59"};

    @Override
    public String id() {
        return "chat";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(new ClientModule("chat", I18n.tr("사용자 지정 채팅창"),
            I18n.tr("채팅창 폭·높이·글자 크기와 타임스탬프 (표시만 바꿉니다)"), I18n.tr("채팅"))
            .toggle(c -> c.chat.enabled, (c, v) -> c.chat.enabled = v)
            .opts(() -> List.of(
                factor(I18n.tr("폭"), () -> Config.get().chat.width, v -> Config.get().chat.width = v),
                factor(I18n.tr("높이 (열림)"), () -> Config.get().chat.heightFocused,
                    v -> Config.get().chat.heightFocused = v),
                factor(I18n.tr("높이 (닫힘)"), () -> Config.get().chat.heightUnfocused,
                    v -> Config.get().chat.heightUnfocused = v),
                factor(I18n.tr("글자 크기"), () -> Config.get().chat.scale, v -> Config.get().chat.scale = v),
                Opt.toggle(I18n.tr("타임스탬프"), () -> Config.get().chat.timestamp,
                    v -> Config.get().chat.timestamp = v),
                Opt.cycle(I18n.tr("타임스탬프 형식"), TIME_FORMATS,
                    () -> Config.get().chat.timeFormat, v -> Config.get().chat.timeFormat = v))));
    }

    /** 바닐라 값에 곱하는 배율 슬라이더(30% ~ 200%, 100% = 바닐라 그대로). */
    private static Opt factor(String label, DoubleSupplier get, DoubleConsumer set) {
        return Opt.slider(label, 0.3, 2.0, 0.05, get, set,
            () -> Math.round(get.getAsDouble() * 100.0) + "%");
    }
}
