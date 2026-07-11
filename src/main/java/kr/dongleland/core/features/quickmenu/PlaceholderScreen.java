package kr.dongleland.core.features.quickmenu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 아직 구현 전인 하위 화면(타이머 Phase 4 / 카메라 Phase 6) 자리표시. ESC로 퀵메뉴 복귀. */
public final class PlaceholderScreen extends Screen {

    private final Screen parent;

    public PlaceholderScreen(Component title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String text = getTitle().getString() + " - 곧 제공됩니다";
        graphics.text(f, text, this.width / 2 - f.width(text) / 2, this.height / 2, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
