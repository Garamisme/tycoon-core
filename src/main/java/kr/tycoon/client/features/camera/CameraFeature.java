package kr.tycoon.client.features.camera;

import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 프리뷰 카메라(포토 모드) + 줌. 틱은 관전자 자동 해제, HUD 는 구도선. */
public final class CameraFeature implements Feature {

    @Override
    public String id() {
        return "camera";
    }

    @Override
    public List<ClientModule> modules() {
        return List.of(
            new ClientModule("camera", "프리뷰 카메라", "독립 오빗 카메라 포토 모드", "카메라")
                .key(c -> c.keys.photoToggle)
                // 스위치가 곧 포토 모드 on/off. 켜면 허브를 닫아야 화면이 보인다.
                .toggle(c -> PhotoModeController.isActive(), (c, v) -> {
                    McCompat.setScreen(Minecraft.getInstance(), null);
                    PhotoModeController.setActive(v);
                })
                .quick(c -> c.modules.quickCamera, (c, v) -> c.modules.quickCamera = v)
                .opts(() -> List.of(
                    Opt.slider("포토 모드 FOV", 10.0, 90.0, 1.0,
                        () -> Config.get().photo.zoomFov, v -> Config.get().photo.zoomFov = v, null),
                    Opt.toggle("부드러운 따라가기", () -> Config.get().photo.smoothFollow,
                        v -> Config.get().photo.smoothFollow = v),
                    Opt.toggle("HUD 숨기기", () -> Config.get().photo.hideHud,
                        v -> Config.get().photo.hideHud = v),
                    Opt.toggle("구도선 기본 켜기", () -> Config.get().photo.gridlinesDefault,
                        v -> Config.get().photo.gridlinesDefault = v))),
            new ClientModule("zoom", "줌", "키를 누르는 동안 시야 확대 (기본 Z · 조작 설정에서 변경)", "카메라")
                .key(c -> c.keys.zoom)
                .toggle(c -> c.modules.zoom, (c, v) -> c.modules.zoom = v));
    }

    @Override
    public void tick(Minecraft mc) {
        PhotoModeController.tick();
    }

    @Override
    public void hud(GuiGraphicsExtractor graphics) {
        GridlinesHud.render(graphics);
    }
}
