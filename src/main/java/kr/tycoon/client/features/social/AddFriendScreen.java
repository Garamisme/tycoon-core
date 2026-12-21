package kr.tycoon.client.features.social;

import kr.tycoon.client.I18n;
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
 * 친구 추가 다이얼로그 — 닉네임 입력 후 요청을 보낸다. 허브의 불투명 패널 위에 vanilla
 * EditBox 를 얹으면 가려지므로(허브는 배경을 super 다음에 그림), 텍스트 입력은 이렇게
 * 배경을 안 덮는 별도 화면으로 분리한다(TimerSetupScreen 과 같은 패턴).
 */
public final class AddFriendScreen extends CoreScreen {

    private static final int PANEL_W = 220;
    private static final int GLFW_ENTER = 257;
    private static final int GLFW_KP_ENTER = 335;

    private final Screen parent;
    private final SocialData data;
    private EditBox nameBox;
    private int left;
    private int titleY;
    private int labelY;

    public AddFriendScreen(Screen parent, SocialData data) {
        super(Component.literal(I18n.tr("친구 추가")));
        this.parent = parent;
        this.data = data;
    }

    @Override
    protected void init() {
        left = this.width / 2 - PANEL_W / 2;
        int y = this.height / 2 - 40;
        titleY = y;
        y += 15;
        labelY = y;
        y += 11;
        int boxY = y;
        y += 20 + 10;
        int btnY = y;

        nameBox = new EditBox(this.font, left, boxY, PANEL_W, 20, Component.literal(""));
        nameBox.setMaxLength(16);
        addRenderableWidget(nameBox);
        setInitialFocus(nameBox);

        int half = (PANEL_W - 8) / 2;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("친구 요청")), b -> submit())
            .bounds(left, btnY, half, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("취소")), b -> onClose())
            .bounds(left + half + 8, btnY, half, 20).build());
    }

    private void submit() {
        String name = nameBox.getValue().trim();
        if (!name.isEmpty()) {
            SocialClient.sendRequest(data, name);
        }
        onClose();
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if ((event.key() == GLFW_ENTER || event.key() == GLFW_KP_ENTER)
                && getFocused() == nameBox) {
            submit();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        Font f = this.font;
        g.text(f, I18n.tr("친구 추가"), left, titleY, 0xFFFFFFFF);
        g.text(f, I18n.tr("마인크래프트 닉네임"), left, labelY, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }
}
