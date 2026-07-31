package kr.dongleland.core.features.hud;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 배치 화면에서 드래그할 수 있는 HUD 위젯. 위치는 <b>절대좌표가 아니라 0~1 비율</b>로 들고 있어
 * (→ {@link HudUtil#anchorX}) 창 크기·GUI 스케일이 바뀌어도 의도한 모서리에 남는다.
 */
public interface HudTarget {

    String label();

    /** 이 위젯을 담당하는 모듈 id (배치 화면 우클릭 → 해당 모듈 설정). */
    String moduleId();

    /** 지금 화면에 나오는가. 꺼져 있으면 배치 화면에서 고스트로만 보인다. */
    boolean enabled();

    /** 고스트를 클릭해 그 자리에서 켜기 위해. */
    void setEnabled(boolean on);

    /**
     * 켜져 있지만 지금 이 프레임에는 감출 것인가(홀드 키 모드 등). 배치 화면은 이 값을 무시하고
     * 항상 보여준다 — 안 보이는 위젯은 배치할 수 없으니까.
     */
    default boolean visibleNow() {
        return true;
    }

    /** 스케일 적용된 [w, h]. */
    int[] size(Font font);

    void draw(GuiGraphicsExtractor graphics, Font font, int x, int y);

    double x();

    double y();

    void setPos(double x, double y);

    /** 사용자 크기 배율(0.5~3.0). */
    double scale();

    /** 크기 배율을 설정한다(0.5~3.0로 클램프). */
    void setScale(double scale);

    /** 위치·크기·투명도를 기본값으로 되돌린다 (배치 화면 R). */
    void resetLayout();
}
