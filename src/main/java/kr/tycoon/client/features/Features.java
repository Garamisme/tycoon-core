package kr.tycoon.client.features;

import kr.tycoon.client.features.account.AccountFeature;
import kr.tycoon.client.features.calc.CalcFeature;
import kr.tycoon.client.features.camera.CameraFeature;
import kr.tycoon.client.features.chat.ChatFeature;
import kr.tycoon.client.features.control.ControlFeature;
import kr.tycoon.client.features.emote.EmoteFeature;
import kr.tycoon.client.features.fishing.FishingFeature;
import kr.tycoon.client.features.hud.HudFeature;
import kr.tycoon.client.features.timer.TimerFeature;
import kr.tycoon.client.features.visual.VisualFeature;
import kr.tycoon.client.features.whisper.WhisperFeature;

/**
 * 등록된 기능 전부. 새 기능은 여기 한 줄. 순서가 정하는 것:
 * <ul>
 *   <li>틱·HUD 실행 순서 (HUD 는 뒤가 위에 그려진다)</li>
 *   <li>허브 카드 순서 — 카테고리 순으로 안정 정렬한 뒤의 <b>같은 카테고리 안</b> 순서</li>
 * </ul>
 *
 * <p>{@code ServiceLoader} 를 쓰지 않는 이유: 우리 클래스는 app 로더와 Knot 로더에 한 벌씩
 * 올라가서(KnotExposure) 어느 사본을 찾을지 불확실하다. 배열은 컴파일러가 검사한다.
 */
public final class Features {

    public static final Feature[] ALL = {
        new CalcFeature(),
        new TimerFeature(),
        new HudFeature(),     // 위젯 HUD — 카메라 구도선보다 먼저 그린다(구도선이 위)
        new WhisperFeature(),
        new ChatFeature(),
        new CameraFeature(),
        new ControlFeature(),
        new EmoteFeature(),   // 편의 카테고리에서 낚시보다 앞
        new VisualFeature(),
        new FishingFeature(),
        new AccountFeature(),
    };

    /** 프로파일 라벨을 미리 만들어 둔다 — 매 틱·매 프레임 문자열을 이어 붙이지 않으려고. */
    public static final String[] TICK_LABELS = labels("tick.");
    public static final String[] HUD_LABELS = labels("H3.");

    private static String[] labels(String prefix) {
        String[] out = new String[ALL.length];
        for (int i = 0; i < ALL.length; i++) {
            out[i] = prefix + ALL[i].id();
        }
        return out;
    }

    private Features() {
    }
}
