package kr.tycoon.client;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;

/**
 * 26.1 과 26.2 사이에 <b>이사한 게임 API</b>만 리플렉션으로 감싼다. 코어 jar 는 한 벌로 두 버전에
 * 모두 붙으므로(런처가 프로필 버전과 무관하게 같은 jar 를 -javaagent 로 준다), 직접 호출하면
 * 한쪽 버전에서 {@code NoSuchFieldError} 로 터진다.
 *
 * <pre>
 *   26.1                          26.2
 *   Minecraft.screen (필드)        Gui.screen()
 *   Minecraft.setScreen(Screen)    Gui.setScreen(Screen)
 *   Options.hideGui (필드)         Gui.hud.isHidden() / toggle()
 *   GameRenderer.getMainCamera()   GameRenderer.mainCamera()
 *
 *   26.3 에서 추가로
 *   DisplayInfo.getTitle()/getDescription()   DisplayInfo.title()/description() (record 화)
 *   InputConstants.Type.KEYSYM·SCANCODE       Type.KEYBOARD 하나로 통합
 * </pre>
 *
 * <p>이 목록이 전부다 — 나머지 API 는 두 버전이 같다(26.2 client.jar 컴파일로 확인). 그래서
 * <b>여기 말고 다른 곳에서는 리플렉션을 쓰지 않는다.</b> 새 버전에서 또 무엇이 옮겨갔는지는
 * {@code ./gradlew -PmcVersion=26.x compileJava} 가 알려준다.
 *
 * <p>못 찾으면 안전한 기본값(화면 없음 / 아무것도 안 함)을 돌려주고 1회 로그한다 — 규칙 R1
 * (해당 기능만 죽고 게임은 산다).
 */
public final class McCompat {

    private static volatile boolean resolved;

    private static Field mcScreenField;       // 26.1
    private static Method mcSetScreen;        // 26.1
    private static Field mcGuiField;          // 두 버전 공통 (Minecraft.gui)
    private static Method guiScreen;          // 26.2
    private static Method guiSetScreen;       // 26.2
    private static Field optHideGuiField;     // 26.1 (Options.hideGui)
    private static Field guiHudField;         // 26.2 (Gui.hud)
    private static Method hudIsHidden;        // 26.2
    private static Method hudToggle;          // 26.2
    private static Method mainCamera;         // 이름만 바뀜

    private McCompat() {
    }

    /** 지금 열려 있는 화면. 없으면 null. */
    public static Screen screen(Minecraft mc) {
        if (mc == null || !resolve()) {
            return null;
        }
        try {
            if (mcScreenField != null) {
                return (Screen) mcScreenField.get(mc);
            }
            Object gui = mcGuiField.get(mc);
            return gui == null ? null : (Screen) guiScreen.invoke(gui);
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 키보드 입력 종류. 이름은 26.3 에서 KEYSYM → KEYBOARD 로 바뀌었지만 어느 버전이든 첫 상수다.
     * 상수를 직접 쓰면 한쪽 버전에서 {@code NoSuchFieldError} 가 난다.
     */
    public static InputConstants.Type keyboardType() {
        return InputConstants.Type.values()[0];
    }

    private static Method displayTitle;
    private static Method displayDescription;

    /** 발전과제 제목. 못 찾으면 빈 글자(R1). */
    public static Component advancementTitle(DisplayInfo display) {
        try {
            if (displayTitle == null) {
                displayTitle = displayMethod("getTitle", "title");
            }
            return (Component) displayTitle.invoke(display);
        } catch (Throwable t) {
            CoreLog.error("advancement title failed", t);
            return Component.empty();
        }
    }

    /** 발전과제 설명. 못 찾으면 빈 글자(R1). */
    public static Component advancementDescription(DisplayInfo display) {
        try {
            if (displayDescription == null) {
                displayDescription = displayMethod("getDescription", "description");
            }
            return (Component) displayDescription.invoke(display);
        } catch (Throwable t) {
            CoreLog.error("advancement description failed", t);
            return Component.empty();
        }
    }

    private static Method displayMethod(String before263, String since263) throws NoSuchMethodException {
        try {
            return DisplayInfo.class.getMethod(before263);
        } catch (NoSuchMethodException e) {
            return DisplayInfo.class.getMethod(since263);
        }
    }

    /** 화면 열기(null 이면 닫고 인게임으로). */
    public static void setScreen(Minecraft mc, Screen screen) {
        if (mc == null || !resolve()) {
            return;
        }
        try {
            if (mcSetScreen != null) {
                mcSetScreen.invoke(mc, screen);
                return;
            }
            Object gui = mcGuiField.get(mc);
            if (gui != null) {
                guiSetScreen.invoke(gui, screen);
            }
        } catch (Throwable t) {
            CoreLog.error("setScreen failed", t);
        }
    }

    /** 바닐라 HUD 숨김(F1) 상태인가. */
    public static boolean hideGui(Minecraft mc) {
        if (mc == null || !resolve()) {
            return false;
        }
        try {
            if (optHideGuiField != null) {
                return mc.options != null && optHideGuiField.getBoolean(mc.options);
            }
            Object hud = hud(mc);
            return hud != null && (Boolean) hudIsHidden.invoke(hud);
        } catch (Throwable t) {
            return false;
        }
    }

    /** 바닐라 HUD 숨김 상태를 지정 값으로. (26.2 는 토글밖에 없어서 다를 때만 뒤집는다) */
    public static void setHideGui(Minecraft mc, boolean hidden) {
        if (mc == null || !resolve()) {
            return;
        }
        try {
            if (optHideGuiField != null) {
                if (mc.options != null) {
                    optHideGuiField.setBoolean(mc.options, hidden);
                }
                return;
            }
            Object hud = hud(mc);
            if (hud != null && (Boolean) hudIsHidden.invoke(hud) != hidden) {
                hudToggle.invoke(hud);
            }
        } catch (Throwable t) {
            CoreLog.error("setHideGui failed", t);
        }
    }

    /** 렌더에 쓰이는 주 카메라. 없으면 null. */
    public static Camera mainCamera(GameRenderer renderer) {
        if (renderer == null || !resolve()) {
            return null;
        }
        try {
            return (Camera) mainCamera.invoke(renderer);
        } catch (Throwable t) {
            return null;
        }
    }

    private static Object hud(Minecraft mc) throws Exception {
        Object gui = mcGuiField.get(mc);
        return gui == null ? null : guiHudField.get(gui);
    }

    private static synchronized boolean resolve() {
        if (resolved) {
            return mcGuiField != null || mcScreenField != null;
        }
        resolved = true;
        try {
            mcGuiField = field(Minecraft.class, "gui");
            try {
                // 26.1 모양
                mcScreenField = field(Minecraft.class, "screen");
                mcSetScreen = Minecraft.class.getMethod("setScreen", Screen.class);
                optHideGuiField = field(Class.forName("net.minecraft.client.Options"), "hideGui");
                mainCamera = GameRenderer.class.getMethod("getMainCamera");
                CoreLog.info("game API layout: 26.1");
            } catch (NoSuchFieldException | NoSuchMethodException e) {
                // 26.2 모양 — 화면 관리가 Gui 로, HUD 가 신설 Hud 로 갈라졌다.
                mcScreenField = null;
                mcSetScreen = null;
                optHideGuiField = null;
                Class<?> gui = mcGuiField.getType();
                guiScreen = gui.getMethod("screen");
                guiSetScreen = gui.getMethod("setScreen", Screen.class);
                guiHudField = field(gui, "hud");
                Class<?> hud = guiHudField.getType();
                hudIsHidden = hud.getMethod("isHidden");
                hudToggle = hud.getMethod("toggle");
                mainCamera = GameRenderer.class.getMethod("mainCamera");
                CoreLog.info("game API layout: 26.2 (Gui/Hud 분리)");
            }
            return true;
        } catch (Throwable t) {
            CoreLog.error("게임 API 배치를 알 수 없다 — 화면/HUD 관련 기능이 꺼진다", t);
            mcGuiField = null;
            mcScreenField = null;
            return false;
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
