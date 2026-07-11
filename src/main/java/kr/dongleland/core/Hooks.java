package kr.dongleland.core;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import kr.dongleland.core.features.camera.GridlinesHud;
import kr.dongleland.core.features.camera.PhotoModeController;
import kr.dongleland.core.features.camera.ScreenshotService;
import kr.dongleland.core.features.camera.ZoomController;
import kr.dongleland.core.features.quickmenu.QuickMenuScreen;
import kr.dongleland.core.features.timer.TimerHud;
import kr.dongleland.core.features.timer.TimerService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.ClientInput;
import net.minecraft.client.player.KeyboardInput;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec2;

/**
 * ASM이 삽입하는 정적 호출의 진입점 전집합. <b>모든 메서드는 body 전체를 try-catch로 감싸고
 * 실패 시 "바닐라가 이기는" 값(가로채기형은 false)을 반환한다.</b> 모드 오류로 게임이 죽지 않게 한다.
 *
 * <p>가로채기형 훅 규약: {@code true = 이벤트 소비(바닐라 스킵)}, {@code false = 바닐라 계속}.
 */
public final class Hooks {

    private static final int GLFW_RELEASE = 0;
    private static final int GLFW_PRESS = 1;
    private static final int GLFW_MOUSE_BUTTON_MIDDLE = 2;

    private static volatile int quickmenuKeyCache = Integer.MIN_VALUE;
    private static volatile int zoomKeyCache = Integer.MIN_VALUE;
    private static volatile int photoKeyCache = Integer.MIN_VALUE;
    private static volatile int gridlinesKeyCache = Integer.MIN_VALUE;
    private static volatile boolean loggedClassloaders = false;

    private static Field accumulatedDX;
    private static Field accumulatedDY;
    private static boolean reflectionInitialized = false;
    private static Field moveVectorField;
    private static boolean moveReflectionInitialized = false;

    private Hooks() {
    }

    /**
     * H1 — {@code KeyboardHandler.keyPress} HEAD.
     * 퀵메뉴 키 && 인게임 && screen==null 이면 퀵메뉴를 열고 이벤트를 소비한다.
     */
    public static boolean onKeyPress(long window, int action, KeyEvent event) {
        try {
            if (event == null) {
                return false;
            }
            int key = event.key();

            // 줌(홀드): 누름/뗌 모두 처리, 소비하지 않음(관찰).
            if (key == zoomGlfwKey()) {
                if (action == GLFW_PRESS) {
                    ZoomController.setZoomActive(true);
                } else if (action == GLFW_RELEASE) {
                    ZoomController.setZoomActive(false);
                }
                return false;
            }

            // 셀프 카메라 토글(누름), 소비하지 않음. (바닐라 조작 설정에서 리바인딩 가능)
            if (action == GLFW_PRESS && KeyBindings.matchesPhotoToggle(event)) {
                PhotoModeController.toggle();
                return false;
            }

            // 구도선 토글(포토 모드 중 G), 소비하지 않음.
            if (action == GLFW_PRESS && key == gridlinesGlfwKey() && PhotoModeController.isActive()) {
                PhotoModeController.toggleGridlines();
                return false;
            }

            // 퀵메뉴: 누름 && 인게임 && screen==null → 열고 소비. (바닐라 조작 설정에서 리바인딩 가능)
            if (action == GLFW_PRESS && KeyBindings.matchesQuickmenu(event)) {
                Minecraft mc = Minecraft.getInstance();
                if (mc == null || mc.player == null || mc.level == null) {
                    return false; // 인게임 아님
                }
                if (mc.screen != null) {
                    return false; // 채팅/다른 화면 열림 → 미반응
                }
                logClassloadersOnce(mc);
                mc.setScreen(new QuickMenuScreen());
                return true; // 소비
            }
            return false;
        } catch (Throwable t) {
            CoreLog.error("onKeyPress failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /** H4 — {@code Camera.calculateFov} 반환값 변조 (줌 FOV 보간). */
    public static float modifyFov(float vanillaFov) {
        try {
            return ZoomController.modifyFov(vanillaFov);
        } catch (Throwable t) {
            CoreLog.error("modifyFov failed", t);
            return vanillaFov; // 바닐라가 이기게
        }
    }

    /** H7 — {@code MouseHandler.onScroll} HEAD. 포토 모드 중이면 오빗 거리, 아니면 줌 배율. 소비 시 핫바 차단. */
    public static boolean onScroll(long window, double xScroll, double yScroll) {
        try {
            if (PhotoModeController.isActive()) {
                return PhotoModeController.onScroll(yScroll);
            }
            return ZoomController.onScroll(yScroll);
        } catch (Throwable t) {
            CoreLog.error("onScroll failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /** H6 — {@code MouseHandler.turnPlayer} HEAD. 포토 모드 중 마우스 delta를 카메라에 반영하고 소비. */
    public static boolean onTurnPlayer(MouseHandler self, double partialTick) {
        try {
            if (!PhotoModeController.isActive()) {
                return false;
            }
            initTurnReflection();
            if (accumulatedDX != null && accumulatedDY != null && self != null) {
                double dx = accumulatedDX.getDouble(self);
                double dy = accumulatedDY.getDouble(self);
                accumulatedDX.setDouble(self, 0.0); // 소비했으므로 누적값 리셋
                accumulatedDY.setDouble(self, 0.0);
                PhotoModeController.applyMouseDelta(dx, dy);
            }
            return true; // 소비: 플레이어 회전/회전 패킷 미발생
        } catch (Throwable t) {
            CoreLog.error("onTurnPlayer failed", t);
            return false; // 바닐라가 이기게
        }
    }

    // H5 — 포토 모드 중 Camera.setRotation/getMaxZoom 인자를 절대각도/오빗 거리로 대체(passthrough).

    public static float photoYaw(float original) {
        try {
            return PhotoModeController.isActive() ? PhotoModeController.camYaw() : original;
        } catch (Throwable t) {
            return original;
        }
    }

    public static float photoPitch(float original) {
        try {
            return PhotoModeController.isActive() ? PhotoModeController.camPitch() : original;
        } catch (Throwable t) {
            return original;
        }
    }

    public static float photoOrbitDistance(float original) {
        try {
            return PhotoModeController.isActive() ? PhotoModeController.orbitDistance() : original;
        } catch (Throwable t) {
            return original;
        }
    }

    private static void initTurnReflection() {
        if (reflectionInitialized) {
            return;
        }
        reflectionInitialized = true;
        try {
            accumulatedDX = MouseHandler.class.getDeclaredField("accumulatedDX");
            accumulatedDX.setAccessible(true);
            accumulatedDY = MouseHandler.class.getDeclaredField("accumulatedDY");
            accumulatedDY.setAccessible(true);
        } catch (Throwable t) {
            CoreLog.error("turnPlayer field reflection failed", t);
        }
    }

    private static void initMoveReflection() {
        if (moveReflectionInitialized) {
            return;
        }
        moveReflectionInitialized = true;
        try {
            moveVectorField = ClientInput.class.getDeclaredField("moveVector");
            moveVectorField.setAccessible(true);
        } catch (Throwable t) {
            CoreLog.error("moveVector field reflection failed", t);
        }
    }

    /** 구도선 토글 키의 GLFW 코드 (설정값 "key.keyboard.g" 등을 1회 해석·캐시). */
    public static int gridlinesGlfwKey() {
        int c = gridlinesKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.gridlines).getValue();
            } catch (Throwable t) {
                CoreLog.error("gridlines key resolve failed, defaulting to G(71)", t);
                c = 71; // GLFW_KEY_G
            }
            gridlinesKeyCache = c;
        }
        return c;
    }

    /** H9 — {@code MouseHandler.onButton} HEAD. 휠(가운데) 클릭 = 스크린샷, 소비(픽블록 방지). */
    public static boolean onMouseButton(long window, MouseButtonInfo info, int action) {
        try {
            if (info != null && info.button() == GLFW_MOUSE_BUTTON_MIDDLE && action == GLFW_PRESS) {
                ScreenshotService.request(); // 다음 프레임에 구도선 없이 촬영
                return true; // 소비
            }
            return false;
        } catch (Throwable t) {
            CoreLog.error("onMouseButton failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /** H2 — {@code Minecraft.tick} TAIL. 타이머 갱신 + 셀프 카메라 관전자 자동 해제 + 키바인딩 등록/감시. */
    public static void onClientTick() {
        try {
            TimerService.update();
            PhotoModeController.tick();
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                KeyBindings.tick(mc);
            }
        } catch (Throwable t) {
            CoreLog.error("onClientTick failed", t);
        }
    }

    /** H3 — {@code Gui.extractRenderState} TAIL. 타이머 HUD + 포토 모드 구도선. */
    public static void onHudRender(GuiGraphicsExtractor graphics) {
        try {
            ScreenshotService.beforeHudExtract(); // 예약 촬영이 있으면 이 프레임 구도선 억제
            TimerHud.render(graphics);
            GridlinesHud.render(graphics);
        } catch (Throwable t) {
            CoreLog.error("onHudRender failed", t);
        }
    }

    /** H10 — {@code GameRenderer.render} TAIL. 프레임 끝: 예약된 스크린샷을 캡처(구도선 없는 프레임). */
    public static void onFrameEnd() {
        try {
            ScreenshotService.afterFrame();
        } catch (Throwable t) {
            CoreLog.error("onFrameEnd failed", t);
        }
    }

    /** H8 — {@code KeyboardInput.tick} TAIL. 포토 모드 중 WASD 이동을 카메라 기준으로 회전. */
    public static void onMovementInput(KeyboardInput self) {
        try {
            if (!PhotoModeController.isActive() || self == null) {
                return;
            }
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null) {
                return;
            }
            LocalPlayer player = mc.player;
            // R6: 수영/엘리트라/탈것 상태에서는 바이패스(바닐라 이동)
            if (player.isSwimming() || player.isFallFlying() || player.isPassenger()) {
                return;
            }
            initMoveReflection();
            if (moveVectorField == null) {
                return;
            }
            Vec2 v = (Vec2) moveVectorField.get(self);
            if (v == null || (v.x == 0f && v.y == 0f)) {
                return;
            }
            double delta = Math.toRadians(PhotoModeController.camYaw() - player.getYRot());
            double cos = Math.cos(delta);
            double sin = Math.sin(delta);
            float nx = (float) (v.x * cos - v.y * sin);
            float ny = (float) (v.x * sin + v.y * cos);
            moveVectorField.set(self, new Vec2(nx, ny));
        } catch (Throwable t) {
            CoreLog.error("onMovementInput failed", t);
        }
    }

    /** 퀵메뉴 키의 GLFW 코드 (설정값 "key.keyboard.c" 등을 InputConstants로 1회 해석·캐시). */
    public static int quickmenuGlfwKey() {
        int c = quickmenuKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.quickmenu).getValue();
            } catch (Throwable t) {
                CoreLog.error("quickmenu key resolve failed, defaulting to C(67)", t);
                c = 67; // GLFW_KEY_C
            }
            quickmenuKeyCache = c;
        }
        return c;
    }

    /** 줌 키의 GLFW 코드 (설정값 "key.keyboard.z" 등을 1회 해석·캐시). */
    public static int zoomGlfwKey() {
        int c = zoomKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.zoom).getValue();
            } catch (Throwable t) {
                CoreLog.error("zoom key resolve failed, defaulting to Z(90)", t);
                c = 90; // GLFW_KEY_Z
            }
            zoomKeyCache = c;
        }
        return c;
    }

    /** 포토 모드 토글 키의 GLFW 코드 (설정값 "key.keyboard.left.alt" 등을 1회 해석·캐시). */
    public static int photoToggleGlfwKey() {
        int c = photoKeyCache;
        if (c == Integer.MIN_VALUE) {
            try {
                c = InputConstants.getKey(Config.get().keys.photoToggle).getValue();
            } catch (Throwable t) {
                CoreLog.error("photo toggle key resolve failed, defaulting to LEFT_ALT(342)", t);
                c = 342; // GLFW_KEY_LEFT_ALT
            }
            photoKeyCache = c;
        }
        return c;
    }

    private static void logClassloadersOnce(Minecraft mc) {
        if (loggedClassloaders) {
            return;
        }
        loggedClassloaders = true;
        CoreLog.info("classloaders - Minecraft=" + mc.getClass().getClassLoader()
            + " Hooks=" + Hooks.class.getClassLoader());
    }
}
