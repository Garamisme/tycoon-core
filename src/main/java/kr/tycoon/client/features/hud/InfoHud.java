package kr.tycoon.client.features.hud;

import kr.tycoon.client.features.timer.TimerConfig;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.HookProfiler;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.timer.TimerHud;
import kr.tycoon.client.features.timer.TimerManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

/** 정보 HUD — 켜져 있는 요소를 각자 위치에 그린다. H3(Gui.extractRenderState)에서 호출. */
public final class InfoHud {

    private static final int ICON = 16;
    private static final int ICON_GAP = 2;
    /** 가로 배치일 때 항목 간격. */
    private static final int H_GAP = 6;
    /** 아이콘 옆 숫자는 작게. */
    private static final float ICON_TEXT_SCALE = 0.75f;

    /**
     * 표시 문자열 캐시 수명. rows() 는 매 프레임이 아니라 이 주기로만 다시 만든다 —
     * 요소마다 리스트·String.format·컴포넌트 문자열을 프레임당 새로 만들면
     * 모듈이 늘수록 GC 부담이 프레임레이트에 비례해 커진다. 0.2초 갱신은 눈으로 구분 불가.
     */
    private static final long CACHE_NANOS = 200_000_000L;

    private static final class Cached {
        List<HudRow> rows;
        long at;
        /** rows 에 대응하는 픽셀 크기. 폰트 측정은 비싸므로 rows 와 함께만 다시 잰다. */
        int[] size;
        float sizeScale = -1.0f;
        boolean sizeHoriz;
    }

    private static final Map<InfoElement, Cached> CACHE = new EnumMap<>(InfoElement.class);

    /**
     * {@code InfoElement.values()} 는 호출마다 배열을 복제한다 — 매 프레임 도는 render 에서
     * 쓰면 프레임당 배열 1개를 버리는 셈이라 한 번만 받아 재사용한다.
     */
    private static final InfoElement[] ELEMENTS = InfoElement.values();

    /**
     * 요소별 프로파일 라벨. 미리 만들어 둔다 — 라벨을 그때그때 이어 붙이면 프로파일러가
     * <b>꺼져 있어도</b> 프레임마다 문자열을 만들어 버린다(측정하려다 부하를 만드는 꼴).
     */
    private static final String[] PROFILE_LABELS = profileLabels();

    private static String[] profileLabels() {
        String[] out = new String[ELEMENTS.length];
        for (int i = 0; i < ELEMENTS.length; i++) {
            out[i] = "hud." + ELEMENTS[i].name();
        }
        return out;
    }

    private InfoHud() {
    }

    /** 캐시를 거친 rows. 렌더 전용 — 배치 계산·프리뷰는 previewRows(비캐시)를 쓴다. */
    private static List<HudRow> cachedRows(Cached c, InfoElement e, Minecraft mc, long now) {
        if (c.rows == null || now - c.at >= CACHE_NANOS) {
            c.rows = e.rows(mc);
            c.at = now;
            c.size = null;   // 내용이 바뀌었으니 크기도 다시 잰다
        }
        return c.rows;
    }

    /** 캐시된 픽셀 크기. 폰트 폭 측정 + int[] 할당을 매 프레임 하지 않기 위한 것. */
    private static int[] cachedSize(Cached c, Font font, float scale, boolean horiz) {
        if (c.size == null || c.sizeScale != scale || c.sizeHoriz != horiz) {
            c.size = contentSize(font, c.rows, scale, horiz);
            c.sizeScale = scale;
            c.sizeHoriz = horiz;
        }
        return c.size;
    }

    public static void render(GuiGraphicsExtractor graphics) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            return;
        }
        // 배치 화면에서는 프리뷰가 대신 그린다(이중 렌더 방지).
        if (McCompat.screen(mc) instanceof HudLayoutScreen) {
            return;
        }
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        long now = System.nanoTime();
        for (InfoElement e : ELEMENTS) {
            HudConfig.Elem cfg = e.cfg();
            if (!cfg.enabled) {
                continue;
            }
            if (e.inInventoryGroup() && InventoryHud.hidden()) {
                continue;   // 홀드 키 모드: 키를 누르는 동안만
            }
            // 위젯 하나가 던져도 나머지 위젯과 게임은 정상이어야 한다(요소별 격리).
            long t0 = HookProfiler.start();
            try {
                renderOne(graphics, mc, e, cfg, screenW, screenH, now);
            } catch (Throwable t) {
                CoreLog.error("info hud element failed: " + e.name(), t);
            } finally {
                HookProfiler.end(PROFILE_LABELS[e.ordinal()], t0);
            }
        }
    }

    private static void renderOne(GuiGraphicsExtractor graphics, Minecraft mc, InfoElement e,
                                  HudConfig.Elem cfg, int screenW, int screenH, long now) {
        Cached c = CACHE.computeIfAbsent(e, k -> new Cached());
        List<HudRow> rows = cachedRows(c, e, mc, now);
        if (rows.isEmpty()) {
            return;
        }
        float scale = scaleOf(cfg);
        boolean horiz = e.horizontal();
        int[] size = cachedSize(c, mc.font, scale, horiz);
        int x = HudUtil.anchorX(screenW, size[0], cfg.x);
        int y = HudUtil.anchorY(screenH, size[1], cfg.y);
        HudUtil.background(graphics, cfg, x, y, size[0], size[1]);
        draw(graphics, mc.font, rows, x, y, scale, alphaOf(cfg), horiz);
    }

    /**
     * 배치 화면에서 쓰는 줄들. 글자형은 <b>이름</b>으로(숫자만 보면 어느 위젯인지 구분이 안 된다),
     * 아이콘형은 실제 값 — 값이 없으면 <b>같은 크기의 자리표시 아이콘</b>으로(크기를 보고 잡아야 하니까).
     */
    static List<HudRow> previewRows(InfoElement e, Minecraft mc) {
        if (!e.iconBased()) {
            return List.of(HudRow.of(e.label()));
        }
        List<HudRow> rows = (mc != null && mc.player != null && mc.level != null)
            ? e.rows(mc) : List.<HudRow>of();
        return rows.isEmpty() ? e.placeholderRows() : rows;
    }

    /**
     * 켤 때 기본 위치 규칙: 왼쪽 위에 놓되, 이미 자리잡은 HUD(왼쪽 위 열의 정보 요소·타이머)가
     * 있으면 그 스택의 맨 아래에 붙인다. 하단 고정 요소(y 0.7 초과)는 고려하지 않는다.
     */
    public static void autoPlace(InfoElement e) {
        HudConfig.Elem cfg = e.cfg();
        cfg.x = 0.0;
        cfg.y = 0.0;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getWindow() == null) {
            return;
        }
        Font font = mc.font;
        int screenH = mc.getWindow().getGuiScaledHeight();
        int bottom = -1;

        for (InfoElement other : ELEMENTS) {
            if (other == e) {
                continue;
            }
            HudConfig.Elem oc = other.cfg();
            if (!oc.enabled || oc.x > 0.25 || oc.y > 0.7) {
                continue;
            }
            int[] size = contentSize(font, previewRows(other, mc), scaleOf(oc), other.horizontal());
            bottom = Math.max(bottom, HudUtil.anchorY(screenH, size[1], oc.y) + size[1]);
        }
        // 타이머 HUD가 왼쪽 위에 있으면 그 아래로.
        TimerConfig tc = Config.get().timer;
        if (tc.hudEnabled && tc.hudX <= 0.25 && tc.hudY <= 0.7 && !TimerManager.timers().isEmpty()) {
            int[] size = TimerHud.contentSize(font, TimerManager.timers(), TimerHud.effectiveScale());
            bottom = Math.max(bottom, HudUtil.anchorY(screenH, size[1], tc.hudY) + size[1]);
        }
        if (bottom < 0) {
            return; // 자리잡은 HUD 없음 → 맨 위
        }
        int[] mySize = contentSize(font, previewRows(e, mc), scaleOf(cfg), e.horizontal());
        int span = HudUtil.span(screenH, mySize[1]);
        if (span > 0) {
            cfg.y = HudUtil.clamp01((bottom + 4 - HudUtil.MARGIN) / (double) span);
        }
    }

    /** 사용자 크기 배율 × 기본 축소. */
    static float scaleOf(HudConfig.Elem cfg) {
        return (float) HudUtil.clampScale(cfg.scale) * HudUtil.BASE_SCALE;
    }

    static int alphaOf(HudConfig.Elem cfg) {
        return (int) Math.round(HudUtil.clampOpacity(cfg.opacity) * 255.0);
    }

    private static int rowW(Font font, HudRow r) {
        return r.icon() != null
            ? ICON + ICON_GAP + Math.round(font.width(r.text()) * ICON_TEXT_SCALE)
            : font.width(r.text());
    }

    private static int rowH(Font font, HudRow r) {
        return r.icon() != null ? ICON : font.lineHeight;
    }

    /** 스케일 적용된 [w, h]. */
    static int[] contentSize(Font font, List<HudRow> rows, float scale, boolean horizontal) {
        int w = 0;
        int h = 0;
        if (horizontal) {
            for (HudRow r : rows) {
                w += rowW(font, r);
                h = Math.max(h, rowH(font, r));
            }
            w += H_GAP * Math.max(0, rows.size() - 1);
        } else {
            for (HudRow r : rows) {
                w = Math.max(w, rowW(font, r));
                h += rowH(font, r);
            }
        }
        return new int[] {Math.round(w * scale), Math.round(h * scale)};
    }

    /** (x, y) 좌상단부터. 세로면 아래로 쌓고, 가로면 옆으로 늘어놓는다. */
    static void draw(GuiGraphicsExtractor graphics, Font font, List<HudRow> rows,
                     int x, int y, float scale, int alpha, boolean horizontal) {
        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        if (scale != 1.0f) {
            pose.scale(scale);
        }
        int cx = 0;
        int cy = 0;
        for (HudRow r : rows) {
            drawRow(graphics, font, r, cx, cy, (alpha << 24) | (r.rgb() & 0xFFFFFF), pose);
            if (horizontal) {
                cx += rowW(font, r) + H_GAP;
            } else {
                cy += rowH(font, r);
            }
        }
        pose.popMatrix();
    }

    private static void drawRow(GuiGraphicsExtractor graphics, Font font, HudRow r,
                                int cx, int cy, int argb, Matrix3x2fStack pose) {
        if (r.icon() == null) {
            graphics.text(font, r.text(), cx, cy, argb);
            return;
        }
        graphics.item(r.icon(), cx, cy);
        pose.pushMatrix();
        pose.translate(cx + ICON + ICON_GAP, cy + (ICON - font.lineHeight * ICON_TEXT_SCALE) / 2f);
        pose.scale(ICON_TEXT_SCALE);
        graphics.text(font, r.text(), 0, 0, argb);
        pose.popMatrix();
    }
}
