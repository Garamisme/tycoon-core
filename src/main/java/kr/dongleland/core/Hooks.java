package kr.dongleland.core;

import com.mojang.blaze3d.platform.InputConstants;
import kr.dongleland.core.features.quickmenu.QuickMenuScreen;
import kr.dongleland.core.features.timer.TimerHud;
import kr.dongleland.core.features.timer.TimerService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;

/**
 * ASM이 삽입하는 정적 호출의 진입점 전집합. <b>모든 메서드는 body 전체를 try-catch로 감싸고
 * 실패 시 "바닐라가 이기는" 값(가로채기형은 false)을 반환한다.</b> 모드 오류로 게임이 죽지 않게 한다.
 *
 * <p>가로채기형 훅 규약: {@code true = 이벤트 소비(바닐라 스킵)}, {@code false = 바닐라 계속}.
 */
public final class Hooks {

    private static final int GLFW_PRESS = 1;

    private static volatile int quickmenuKeyCache = Integer.MIN_VALUE;
    private static volatile boolean loggedClassloaders = false;

    private Hooks() {
    }

    /**
     * H1 — {@code KeyboardHandler.keyPress} HEAD.
     * 퀵메뉴 키 && 인게임 && screen==null 이면 퀵메뉴를 열고 이벤트를 소비한다.
     */
    public static boolean onKeyPress(long window, int action, KeyEvent event) {
        try {
            if (action != GLFW_PRESS || event == null) {
                return false;
            }
            if (event.key() != quickmenuGlfwKey()) {
                return false;
            }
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
        } catch (Throwable t) {
            CoreLog.error("onKeyPress failed", t);
            return false; // 바닐라가 이기게
        }
    }

    /** H2 — {@code Minecraft.tick} TAIL. 타이머 상태 갱신(현실 시간 기준). */
    public static void onClientTick() {
        try {
            TimerService.update();
        } catch (Throwable t) {
            CoreLog.error("onClientTick failed", t);
        }
    }

    /** H3 — {@code Gui.extractRenderState} TAIL. 타이머 HUD 오버레이. */
    public static void onHudRender(GuiGraphicsExtractor graphics) {
        try {
            TimerHud.render(graphics);
        } catch (Throwable t) {
            CoreLog.error("onHudRender failed", t);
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

    private static void logClassloadersOnce(Minecraft mc) {
        if (loggedClassloaders) {
            return;
        }
        loggedClassloaders = true;
        CoreLog.info("classloaders - Minecraft=" + mc.getClass().getClassLoader()
            + " Hooks=" + Hooks.class.getClassLoader());
    }
}
