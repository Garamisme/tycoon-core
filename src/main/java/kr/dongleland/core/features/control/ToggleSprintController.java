package kr.dongleland.core.features.control;

import net.minecraft.client.Minecraft;

/**
 * 자동 달리기(오토런 토글). 토글 키를 누르면 W 홀드 없이 <b>자동으로 앞으로 달린다</b> — 켜져 있으면
 * 매 틱 전진 키(keyUp)와 스프린트 키(keySprint)를 눌린 상태로 유지한다. 다시 누르면 즉시 해제.
 * 화면(채팅/GUI)이 열리면 잠시 멈추고, 닫히면 재개. 상태는 세션 단위(재기동 시 꺼짐).
 */
public final class ToggleSprintController {
    private static boolean active;
    private static boolean applied;

    private ToggleSprintController() {
    }

    public static boolean isActive() {
        return active;
    }

    /** 토글 키 눌림 시 호출. */
    public static void toggle() {
        active = !active;
    }

    /** H2(클라 틱)에서 매 틱 호출. 활성+모듈 사용+인게임이면 전진+스프린트 유지, 아니면 1회 해제. */
    public static void tick(Minecraft mc) {
        boolean on = active
            && mc != null && mc.player != null && mc.options != null && mc.screen == null;
        if (on) {
            mc.options.keyUp.setDown(true);
            mc.options.keySprint.setDown(true);
            applied = true;
        } else if (applied) {
            Minecraft m = Minecraft.getInstance();
            if (m != null && m.options != null) {
                m.options.keyUp.setDown(false);
                m.options.keySprint.setDown(false);
            }
            applied = false;
        }
    }
}
