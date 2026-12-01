package kr.tycoon.client.features.control;

import kr.tycoon.client.McCompat;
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

    /** 허브 스위치용 — 목표 상태로 맞춘다. */
    public static void setActive(boolean on) {
        active = on;
    }

    /**
     * H2(클라 틱)에서 매 틱 호출. 활성+인게임이면 전진+스프린트 유지, 아니면 1회 해제.
     *
     * <p>⚠ 키를 직접 {@code setDown} 하지 않고 {@link KeyHold} 를 거친다 — 달리기 키는
     * {@code ToggleKeyMapping} 이라 바닐라 '달리기 전환' 옵션을 켠 사용자에게는
     * {@code setDown(true)} 가 <b>반전</b>이다(매 틱 부르면 초당 20번 껐다 켰다).
     */
    public static void tick(Minecraft mc) {
        boolean on = active
            && mc != null && mc.player != null && mc.options != null && McCompat.screen(mc) == null;
        if (on) {
            apply(mc, true);
            applied = true;
        } else if (applied) {
            Minecraft m = Minecraft.getInstance();
            if (m != null && m.options != null) {
                apply(m, false);
            }
            applied = false;
        }
    }

    private static void apply(Minecraft mc, boolean down) {
        KeyHold.hold(mc.options.keyUp::isDown, mc.options.keyUp::setDown, down);
        KeyHold.hold(mc.options.keySprint::isDown, mc.options.keySprint::setDown, down);
    }
}
