package kr.tycoon.client.features.hud;

import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.HookProfiler;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.camera.PhotoModeController;
import kr.tycoon.client.features.world.ItemBeamController;
import kr.tycoon.client.features.timer.TimerHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 화면 위젯 레지스트리 + <b>유일한 HUD 렌더 진입점</b>(H3). 새 위젯은 {@link #CUSTOM} 에 한 줄.
 *
 * <p>H3 훅에 위젯별 코드를 직접 붙이지 않는다(HANDOFF 규칙 10) — 위젯 하나가 예외를 던져도
 * 나머지 위젯과 게임은 정상이어야 하므로, 순회는 여기 한 곳에서만 하고 각 렌더를 개별로 감싼다.
 */
public final class Widgets {

    /** 자체 렌더를 가진 위젯(정보 요소·타이머 외). */
    private static final List<HudTarget> CUSTOM =
        List.of(new KeystrokesWidget(), new InventoryHud.Grid());

    private static List<HudTarget> all;

    private Widgets() {
    }

    /** 배치 화면이 다루는 위젯 전체(꺼진 것 포함). */
    public static List<HudTarget> all() {
        if (all == null) {
            List<HudTarget> t = new ArrayList<>();
            for (InfoElement e : InfoElement.values()) {
                t.add(new InfoTarget(e));
            }
            t.addAll(CUSTOM);
            t.add(new TimerTarget());
            all = List.copyOf(t);
        }
        return all;
    }

    /**
     * H2(클라 틱)에서 호출 — 위젯이 쓰는 표본은 전부 틱에서만 갱신한다(렌더는 읽기만).
     *
     * <p><b>꺼진 위젯의 표본은 뜨지 않는다.</b> 각 tick 은 CPU 측정·인벤토리 36칸 순회·엔티티
     * 질의 같은 실제 비용이라, 모듈을 꺼 둔 사람이 그 값을 내고 있을 이유가 없다. 켜는 순간
     * 몇 틱 안에 다시 채워진다(속도는 4틱 이동평균, 개수는 다음 틱).
     */
    public static void tick() {
        try {
            if (InfoElement.SYSTEM.cfg().enabled) {
                long a = HookProfiler.start();
                SystemStats.tick();
                HookProfiler.end("tick.system", a);
            }
            if (InfoElement.SPEED.cfg().enabled) {
                long a = HookProfiler.start();
                SpeedTracker.tick();
                HookProfiler.end("tick.speed", a);
            }
            if (InfoElement.HELD_COUNT.cfg().enabled) {
                long a = HookProfiler.start();
                HeldCountTracker.tick();
                HookProfiler.end("tick.heldCount", a);
            }
            long a = HookProfiler.start();
            ItemBeamController.tick();   // 모듈이 꺼져 있으면 첫 줄에서 빠져나간다
            HookProfiler.end("tick.itemBeam", a);
        } catch (Throwable t) {
            CoreLog.error("widget tick failed", t);
        }
    }

    /** H3에서 호출되는 단 하나의 진입점. */
    public static void renderAll(GuiGraphicsExtractor graphics) {
        // HUD 숨김은 두 경로가 있고, 둘 다 우리 위젯에도 적용돼야 한다
        // (바닐라 HUD 만 사라지고 모드 HUD 가 남던 문제).
        //   · 포토 모드: 진입 시 hideGui 를 강제로 켜므로 아래 F1 검사로는 모듈 설정을
        //     구분할 수 없다 → 포토 모드 안에서는 '숨기기' 옵션이 우선.
        //   · 그 밖: 바닐라 F1(hideGui).
        if (PhotoModeController.isActive()) {
            if (Config.get().photo.hideHud) {
                return;
            }
        } else {
            Minecraft mc = Minecraft.getInstance();
            if (McCompat.hideGui(mc)) {
                return;
            }
        }
        render(graphics, "H3.timerHud", TimerHud::render);
        render(graphics, "H3.infoHud", InfoHud::render);
        render(graphics, "H3.custom", Widgets::renderCustom);
    }

    private static void renderCustom(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null
            || McCompat.screen(mc) instanceof HudLayoutScreen) {   // 배치 화면에서는 프리뷰가 대신 그린다
            return;
        }
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        for (HudTarget t : CUSTOM) {
            if (!t.enabled() || !t.visibleNow()) {
                continue;
            }
            long a = HookProfiler.start();
            try {
                int[] size = t.size(mc.font);
                t.draw(graphics, mc.font,
                    HudUtil.anchorX(screenW, size[0], t.x()),
                    HudUtil.anchorY(screenH, size[1], t.y()));
            } catch (Throwable th) {
                CoreLog.error("widget render failed: " + t.moduleId(), th);
            } finally {
                HookProfiler.end(t.moduleId(), a);   // moduleId 는 상수 문자열 — 여기서 안 만든다
            }
        }
    }

    private interface Draw {
        void run(GuiGraphicsExtractor graphics);
    }

    private static void render(GuiGraphicsExtractor graphics, String label, Draw draw) {
        long t0 = HookProfiler.start();
        try {
            draw.run(graphics);
        } catch (Throwable t) {
            CoreLog.error(label + " render failed", t);
        } finally {
            HookProfiler.end(label, t0);
        }
    }
}
