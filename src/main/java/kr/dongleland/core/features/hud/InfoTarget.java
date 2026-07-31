package kr.dongleland.core.features.hud;

import java.util.List;
import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 정보 HUD 요소를 위젯으로 감싼다. 실제 렌더는 {@link InfoHud}(문자열·크기 캐시 보유)가 하고,
 * 이 클래스는 배치 화면 쪽 표현을 담당한다.
 */
final class InfoTarget extends Widget {

    private final InfoElement element;

    InfoTarget(InfoElement element) {
        this.element = element;
    }

    @Override
    protected Config.Hud.Elem cfg(Config.Hud hud) {
        return element.cfg(hud);
    }

    @Override
    public String label() {
        return element.label();
    }

    @Override
    public String moduleId() {
        return element.moduleId();
    }

    /** 표시할 값이 없으면(장비 없음·월드 밖) 이름을 대신 — 드래그는 가능하게. */
    private List<HudRow> rows() {
        return InfoHud.previewRows(element, Minecraft.getInstance());
    }

    private boolean horizontal() {
        return element.supportsLayout() && element.cfg().horizontal;
    }

    @Override
    public int[] size(Font font) {
        return InfoHud.contentSize(font, rows(), InfoHud.scaleOf(element.cfg()), horizontal());
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y) {
        Config.Hud.Elem cfg = element.cfg();
        int[] size = size(font);
        HudUtil.background(graphics, cfg, x, y, size[0], size[1]);
        InfoHud.draw(graphics, font, rows(), x, y,
            InfoHud.scaleOf(cfg), InfoHud.alphaOf(cfg), horizontal());
    }
}
