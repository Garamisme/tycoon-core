package kr.tycoon.client.features.settings;

import kr.tycoon.client.I18n;
import kr.tycoon.client.features.hud.HudUtil;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * 인게임 글래스 UI 헬퍼. <b>모노크롬 + 반투명</b> — 색을 쓰지 않고 흰색 알파 계조만으로 계층을 만든다
 * (게임 화면이 비쳐 보이는 반투명 글래스). 둥근 모서리는 코너 스텝, 애니메이션은 렌더 루프 lerp.
 */
final class Ng {
    private Ng() {
    }

    // ── 팔레트 (전부 무채색; 알파로 계층) ───────────────────────────────────
    static final int SCRIM = 0x8C05070C;       // 뒤 게임을 살짝 어둡게(반투명)
    static final int PANEL = 0xC00C0F16;       // 반투명 글래스 패널 (게임 비침)
    static final int SIDEBAR = 0x22000000;     // 사이드바 음영
    static final int PANEL_HI = 0x14FFFFFF;    // 상단 내부 하이라이트
    static final int EDGE = 0x30FFFFFF;
    static final int EDGE_SOFT = 0x14FFFFFF;
    static final int CARD = 0x14FFFFFF;        // 카드 글래스
    static final int CARD_HOVER = 0x26FFFFFF;
    static final int NAV_SEL = 0x22FFFFFF;
    static final int ACCENT = 0xF2FFFFFF;      // 흰색 강조(선택 바·켜진 손잡이)
    static final int TEXT_STRONG = 0xF2FFFFFF;
    static final int TEXT_BODY = 0xCCFFFFFF;
    static final int TEXT_MUTED = 0x8CFFFFFF;
    static final int TEXT_FAINT = 0x55FFFFFF;

    static final int TOGGLE_W = 24;
    static final int TOGGLE_H = 13;

    static int withAlpha(int argb, float a) {
        int src = (argb >>> 24) & 0xFF;
        return (Math.round(src * clamp01(a)) << 24) | (argb & 0x00FFFFFF);
    }

    static int lerpColor(int a, int b, float t) {
        t = clamp01(t);
        int aa = (a >>> 24) & 0xFF, ar = (a >> 16) & 0xFF, ag = (a >> 8) & 0xFF, ab = a & 0xFF;
        int ba = (b >>> 24) & 0xFF, br = (b >> 16) & 0xFF, bg = (b >> 8) & 0xFF, bb = b & 0xFF;
        return (Math.round(aa + (ba - aa) * t) << 24) | (Math.round(ar + (br - ar) * t) << 16)
            | (Math.round(ag + (bg - ag) * t) << 8) | Math.round(ab + (bb - ab) * t);
    }

    static float clamp01(float v) {
        return v < 0 ? 0 : v > 1 ? 1 : v;
    }

    static float easeOut(float t) {
        t = clamp01(t);
        float u = 1 - t;
        return 1 - u * u * u;
    }

    static void card(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
        HudUtil.roundedRect(g, x, y, w, h, fill);
    }

    static void cardBordered(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int edge) {
        card(g, x, y, w, h, edge);
        card(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    /** 애니메이션 토글(무채색). p: 0=off … 1=on. 켜짐=밝은 흰색, 꺼짐=흐린 흰색(밝기로 구분). */
    static void toggle(GuiGraphicsExtractor g, int x, int y, float p) {
        cardBordered(g, x, y, TOGGLE_W, TOGGLE_H,
            lerpColor(0x22000000, 0x30FFFFFF, p), lerpColor(EDGE_SOFT, EDGE, p));
        int kx = Math.round(x + 3 + (TOGGLE_W - 6 - 7) * clamp01(p));
        card(g, kx, y + 3, 7, TOGGLE_H - 6, lerpColor(0x66FFFFFF, ACCENT, p));
    }

    static boolean in(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** maxW 안에 들어가도록 단어 단위로 줄바꿈한다(최대 maxLines 줄, 넘치면 마지막 줄만 …로 자름). */
    static java.util.List<String> wrap(Font f, String s, int maxW, int maxLines) {
        java.util.List<String> out = new java.util.ArrayList<>();
        String[] words = s.split(" ");
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String candidate = line.isEmpty() ? words[i] : line + " " + words[i];
            if (f.width(candidate) <= maxW || line.isEmpty()) {
                line.setLength(0);
                line.append(candidate);
                continue;
            }
            if (out.size() == maxLines - 1) {
                // 마지막 줄: 남은 단어를 전부 이어 붙이고 넘치는 만큼만 …로 자른다.
                StringBuilder rest = new StringBuilder(line);
                for (int k = i; k < words.length; k++) {
                    rest.append(' ').append(words[k]);
                }
                out.add(fit(f, rest.toString(), maxW));
                return out;
            }
            // 모든 줄에 fit 을 건다. 공백 없는 긴 낱말(예: "WASD·스페이스·웅크리기·달리기")은
            // 빈 줄에 강제로 얹히므로, 마지막 줄에만 걸면 카드 밖으로 삐져나간다.
            out.add(fit(f, line.toString(), maxW));
            line.setLength(0);
            line.append(words[i]);
        }
        if (!line.isEmpty()) {
            out.add(fit(f, line.toString(), maxW));
        }
        return out;
    }

    /** maxW 를 넘으면 …로 자른다. */
    static String fit(Font f, String s, int maxW) {
        if (f.width(s) <= maxW) {
            return s;
        }
        while (s.length() > 1 && f.width(s + "…") > maxW) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    static String keyLabel(String cfg) {
        if (cfg == null || cfg.contains("unknown")) {
            return I18n.tr("미지정");
        }
        return cfg.replace("key.keyboard.", "").replace("key.mouse.", I18n.tr("마우스 ")).replace('.', ' ').toUpperCase();
    }
}
