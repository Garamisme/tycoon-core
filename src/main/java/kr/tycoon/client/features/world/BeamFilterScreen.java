package kr.tycoon.client.features.world;

import kr.tycoon.client.I18n;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 광선 필터 목록 편집 — 아이템 id 를 쉼표로 나열한다.
 *
 * <p>허브 패널 위에는 vanilla EditBox 가 가려지므로 별도 화면으로 분리한다(AddFriendScreen 과 같은 이유).
 */
public final class BeamFilterScreen extends CoreScreen {

    private static final int PANEL_W = 280;
    private static final int GLFW_ENTER = 257;
    private static final int GLFW_KP_ENTER = 335;

    private final Screen parent;
    private EditBox box;
    private int left;
    private int titleY;
    private int labelY;
    private int hintY;

    public BeamFilterScreen(Screen parent) {
        super(Component.literal(I18n.tr("광선 필터 목록")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        left = this.width / 2 - PANEL_W / 2;
        int y = this.height / 2 - 46;
        titleY = y;
        y += 15;
        labelY = y;
        y += 11;
        int boxY = y;
        y += 20 + 6;
        hintY = y;
        y += 14;
        int btnY = y;

        box = new EditBox(this.font, left, boxY, PANEL_W, 20, Component.literal(""));
        box.setMaxLength(512);
        box.setValue(Config.get().beam.filter);
        addRenderableWidget(box);
        setInitialFocus(box);

        int half = (PANEL_W - 8) / 2;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("저장")), b -> submit())
            .bounds(left, btnY, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("취소")), b -> onClose())
            .bounds(left + half + 8, btnY, half, 20).build());
    }

    private void submit() {
        Config c = Config.get();
        c.beam.filter = box.getValue().trim();
        c.save();
        onClose();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if ((event.key() == GLFW_ENTER || event.key() == GLFW_KP_ENTER) && getFocused() == box) {
            submit();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        Font f = this.font;
        g.text(f, I18n.tr("광선 필터 목록"), left, titleY, 0xFFFFFFFF);
        g.text(f, I18n.tr("아이템 id 를 쉼표로 구분"), left, labelY, 0xFFAAAAAA);
        g.text(f, I18n.tr("예: diamond, netherite_ingot, ancient_debris"), left, hintY, 0xFF888888);
    }

    @Override
    public void onClose() {
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }
}
