package kr.dongleland.core.features.quickmenu;

import kr.dongleland.core.Hooks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * Phase 2 단계의 퀵메뉴 화면 — 제목 한 줄만 렌더하는 빈 Screen.
 * ESC(바닐라 기본) 또는 퀵메뉴 키(C)로 닫힌다. Phase 3에서 버튼 3개를 추가한다.
 */
public final class QuickMenuScreen extends Screen {

    public QuickMenuScreen() {
        super(Component.literal("동글랜드 퀵메뉴"));
    }

    @Override
    protected void init() {
        // Phase 3: [계산기] [타이머] [카메라] 버튼 추가.
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font font = Minecraft.getInstance().font;
        String title = getTitle().getString();
        int x = this.width / 2 - font.width(title) / 2;
        int y = this.height / 2 - font.lineHeight / 2;
        graphics.text(font, title, x, y, 0xFFFFFFFF);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        try {
            if (event.key() == Hooks.quickmenuGlfwKey()) {
                onClose();
                return true;
            }
        } catch (Throwable ignored) {
            // 폴백: 바닐라 키 처리로.
        }
        return super.keyPressed(event);
    }
}
