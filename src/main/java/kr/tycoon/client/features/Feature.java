package kr.tycoon.client.features;

import java.util.List;
import kr.tycoon.client.features.settings.ClientModule;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 기능 하나 — 허브 카드와 공유 훅(H2 틱·H3 HUD) 구독. {@link Features#ALL} 에 한 줄로 등록한다 —
 * {@code Hooks} 는 기능 이름을 모르고 목록만 돈다. 설계: {@code plans/M-modularization.md}.
 *
 * <p>한 기능만 쓰는 훅(H13 낚시 소리, H25 어둠 등)은 여기 넣지 않는다. {@code Hooks} 에서
 * 그 기능을 바로 부르는 한 줄이 이미 가장 단순하다. 키 입력(H1·H9)도 넣지 않는다 — 기능마다
 * 소비 여부·허용 상황이 일부러 다르고 순서가 곧 우선순위라, 한 체인으로 두는 편이 읽기 쉽다.
 *
 * <p>둘 다 렌더/클라 스레드에서 매 틱·매 프레임 불린다. 꺼져 있으면 첫 줄에서 빠져나갈 것.
 * 예외는 {@code Hooks} 가 기능별로 잡아 로그만 남긴다(한 기능이 죽어도 다른 기능은 돈다).
 */
public interface Feature {

    /** 고유 id. 프로파일 라벨({@code tick.<id>}·{@code H3.<id>})에도 쓴다. */
    String id();

    /**
     * 허브(RShift)에 보일 카드. 허브는 {@link Features#ALL} 순서로 모은 뒤 카테고리 순으로
     * 안정 정렬한다({@code ModuleRegistry}) — 같은 카테고리 안에서는 이 목록·{@code ALL} 순서 그대로.
     * 허브를 열 때마다 불리므로 새로 만들어 돌려준다(설정 초기화로 Config 가 바뀌어도 안전).
     */
    default List<ClientModule> modules() {
        return List.of();
    }

    /** H2 — {@code Minecraft.tick} TAIL. */
    default void tick(Minecraft mc) {
    }

    /** H3 — HUD 그리기. 목록 순서대로 그려지므로 뒤에 있는 기능이 위에 덮인다. */
    default void hud(GuiGraphicsExtractor graphics) {
    }
}
