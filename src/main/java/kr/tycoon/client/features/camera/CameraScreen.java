package kr.tycoon.client.features.camera;

import kr.tycoon.client.I18n;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** 카메라/포토 모드 안내 + 시작. 퀵메뉴 [카메라] → 이 화면. */
public final class CameraScreen extends CoreScreen {

    private static final String[] KEY_GUIDE = {
        I18n.tr("지정 키  : 프리뷰 카메라 켜기/끄기 (조작 설정)"),
        I18n.tr("ESC      : 프리뷰 카메라 끄기"),
        I18n.tr("마우스   : 카메라 각도 (플레이어 고정)"),
        I18n.tr("스크롤   : 오빗 거리 1~15"),
        I18n.tr("WASD     : 카메라 기준 이동"),
        I18n.tr("Z 홀드   : 줌"),
        I18n.tr("G        : 3분할 구도선"),
    };

    private final Screen parent;

    public CameraScreen(Screen parent) {
        super(Component.literal(I18n.tr("프리뷰 카메라")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 200;
        int left = this.width / 2 - w / 2;
        int y = this.height / 2 + 40;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("프리뷰 카메라 시작")), b -> startPhoto())
            .bounds(left, y, w, 20).build());
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("닫기")), b -> onClose())
            .bounds(left, y + 24, w, 20).build());
    }

    private void startPhoto() {
        McCompat.setScreen(Minecraft.getInstance(), null); // 화면 닫고 인게임으로
        if (!PhotoModeController.isActive()) {
            PhotoModeController.toggle();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, this.height / 2 - 88, 0xFFFFFFFF);

        PhotoConfig p = Config.get().photo;
        String state = I18n.tr("줌 FOV %d | 구도선 기본 %s", (int) p.zoomFov, p.gridlinesDefault ? "on" : "off");
        int left = this.width / 2 - 100;
        graphics.text(f, state, left, this.height / 2 - 74, 0xFFAAAAAA);

        int gy = this.height / 2 - 58;
        for (String line : KEY_GUIDE) {
            graphics.text(f, line, left, gy, 0xFFDDDDDD);
            gy += 11;
        }
    }

    @Override
    public void onClose() {
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }
}
