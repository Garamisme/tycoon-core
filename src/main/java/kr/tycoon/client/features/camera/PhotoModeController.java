package kr.tycoon.client.features.camera;

import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.McCompat;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.LocalPlayer;

/**
 * 포토 모드: 플레이어 회전과 완전 분리된 절대각도 오빗 카메라(SPEC §6, F4).
 * "플레이어라는 삼각대에 얹힌 볼헤드 카메라" — 위치만 플레이어에 앵커, 회전은 독립.
 * 각도/거리는 렌더 스레드(H5)와 입력(H6) 양쪽에서 접근하므로 volatile로 둔다.
 */
public final class PhotoModeController {

    private static final float PITCH_LIMIT = 89.9f;
    private static final float SENSITIVITY = 0.15f; // 마우스 delta → 각도 (인게임 튜닝값)
    private static final float MIN_ORBIT = 1.0f;
    private static final float MAX_ORBIT = 15.0f;

    private static volatile boolean active = false;
    private static volatile float camYaw = 0f;
    private static volatile float camPitch = 0f;
    private static volatile float orbitDistance = 4.0f;
    private static volatile boolean gridlines = false;

    private static CameraType savedCameraType = CameraType.FIRST_PERSON;
    private static boolean savedHideGui = false;

    private PhotoModeController() {
    }

    public static boolean isActive() {
        return active;
    }

    public static float camYaw() {
        return camYaw;
    }

    public static float camPitch() {
        return camPitch;
    }

    public static float orbitDistance() {
        return orbitDistance;
    }

    public static boolean isGridlines() {
        return gridlines;
    }

    public static void toggleGridlines() {
        gridlines = !gridlines;
    }

    public static void toggle() {
        if (active) {
            exit();
        } else {
            enter();
        }
    }

    /** 허브 스위치용 — 목표 상태로 맞춘다. */
    public static void setActive(boolean on) {
        if (on != active) {
            toggle();
        }
    }

    private static void enter() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            return;
        }
        if (mc.player.isSpectator()) {
            return; // 관전자 모드에서는 비활성
        }
        // 진입: 현재 시점 각도를 절대값으로 1회 복사(화면 점프 방지)
        camYaw = mc.player.getYRot();
        camPitch = mc.player.getXRot();
        orbitDistance = 4.0f;

        Options options = mc.options;
        savedCameraType = options.getCameraType();
        options.setCameraType(CameraType.THIRD_PERSON_BACK); // 3인칭 강제
        savedHideGui = McCompat.hideGui(mc);
        McCompat.setHideGui(mc, true); // HUD 자동 숨김
        gridlines = Config.get().photo.gridlinesDefault;

        active = true;
        CoreLog.info("photo mode ON (yaw=" + camYaw + " pitch=" + camPitch + ")");
    }

    private static void exit() {
        Minecraft mc = Minecraft.getInstance();
        if (mc != null) {
            Options options = mc.options;
            options.setCameraType(savedCameraType);
            McCompat.setHideGui(mc, savedHideGui);
        }
        active = false;
        CoreLog.info("photo mode OFF");
    }

    /** H6: 마우스 delta 반영. yaw←dx(accumulatedDX), pitch←dy(accumulatedDY). pitch 클램프. */
    public static void applyMouseDelta(double dx, double dy) {
        camYaw += (float) (dx * SENSITIVITY);
        float p = camPitch + (float) (dy * SENSITIVITY);
        camPitch = Math.max(-PITCH_LIMIT, Math.min(PITCH_LIMIT, p));
    }

    /** H7 확장: 포토 모드 중 스크롤 = 오빗 거리 1~15. */
    public static boolean onScroll(double yScroll) {
        if (!active) {
            return false;
        }
        float d = orbitDistance - (float) yScroll;
        orbitDistance = Math.max(MIN_ORBIT, Math.min(MAX_ORBIT, d));
        return true;
    }

    /** H2: 매 틱 — 관전자 진입 시 자동 해제. */
    public static void tick() {
        if (!active) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            exit();
            return;
        }
        LocalPlayer player = mc.player;
        if (player.isSpectator()) {
            exit();
        }
    }
}
