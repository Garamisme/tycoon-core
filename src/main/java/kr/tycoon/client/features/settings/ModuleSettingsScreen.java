package kr.tycoon.client.features.settings;

import kr.tycoon.client.features.macro.MacroConfig;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.I18n;
import kr.tycoon.client.KeyBindings;
import kr.tycoon.client.KeyMods;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import com.mojang.blaze3d.platform.InputConstants;
import kr.tycoon.client.features.camera.PhotoModeController;
import kr.tycoon.client.features.control.ToggleSprintController;
import kr.tycoon.client.features.hud.HudLayoutScreen;
import kr.tycoon.client.features.macro.MacroController;
import kr.tycoon.client.features.macro.MacroEditScreen;
import kr.tycoon.client.features.social.SocialClient;
import kr.tycoon.client.features.social.SocialData;
import kr.tycoon.client.features.visual.BrightnessController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 클라이언트 허브 (RShift). 좌측 섹션 사이드바 + 모드 탭(카테고리 + 카드 그리드). <b>카드를 클릭하면
 * 모달</b>이 열려 그 안에서 설정 조절과 [사용]을 한다. 전부 무채색 반투명 글래스 + 애니메이션.
 */
public final class ModuleSettingsScreen extends CoreScreen {

    private static final String[] SECTIONS = {"소셜", "모드", "단축어", "설정"};
    private static final int SOCIAL = 0;
    private static final int MOD = 1;
    public static final int MACRO = 2;
    private static final int SET = 3;
    private static final int SOC_HEADER_H = 15;
    private static final int SOC_ITEM_H = 19;
    private static final int SOC_BTN_H = 14;

    private static final int PANEL_W = 420;
    private static final int SB = 104;
    private static final int PAD = 12;
    private static final int GAP = 8;
    private static final int CARD_H = 58;
    private static final int CARD_W = (PANEL_W - SB - 2 * PAD - GAP) / 2;
    private static final int NAV_H = 24;
    private static final int MARGIN = 18;
    private static final long OPEN_NANOS = 190_000_000L;
    private static final String L_ACTIVE = "사용 중";
    /** 카드 안 ★ 의 왼쪽 여백. */
    private static final int FAV_X = 10;
    private static final int GLFW_ESC = 256;
    private static final int GLFW_BACKSPACE = 259;
    private static final int GLFW_DELETE = 261;
    /** 충돌 경고색 — 팔레트가 무채색이라 경고만 붉은 기를 준다. */
    private static final int WARN_COLOR = 0xFFFF7777;
    // 모달: 헤더(제목·설명·ON/OFF·⭐·키) / 스키마 행 / 실행 버튼
    private static final int MODAL_W = 244;
    private static final int MODAL_HEAD = 66;
    private static final int MODAL_FOOT = 34;
    private static final int OPT_ROW = 22;
    private static final int OPT_SLIDER_ROW = 32;
    private static final int SWATCH = 12;
    /** 단축어 목록의 한 줄 높이(이름 + 내용 미리보기 2줄). */
    private static final int MAC_ROW = 22;

    private final List<ClientModule> modules = ModuleRegistry.all();
    private final List<String> cats = new ArrayList<>();
    private final float[] favP;
    private final float[] hoverP;
    private final float[] navHoverP = new float[SECTIONS.length];
    private final float[] chipHoverP;

    private final SocialData social = new SocialData();
    private float socScroll;
    private float socMaxScroll;
    private float macScroll;
    private float macMaxScroll;
    /** 키 지정 대기 중인가(모달이 열려 있을 때만). 다음 입력이 키/마우스 버튼으로 잡힌다. */
    private boolean awaitKey;
    /** 방금 지정한 키가 겹치는 조작 이름(없으면 null). */
    private String keyConflict;
    private long lastPresenceMs;

    private int section = MOD;
    private int selectedCat;
    private int[] filtered = new int[0];
    private int modal = -1;             // 열린 모달의 모듈 인덱스(-1=없음)
    private List<Opt> modalOpts = List.of();   // 열린 모듈의 설정 스키마
    private List<String> modalDesc = List.of();
    private int modalDescFor = -1;             // modalDesc 가 어느 모듈 것인지
    private float modalScroll;
    private int draggingOpt = -1;       // 드래그 중인 슬라이더 항목 인덱스(-1=없음)
    private float scroll;
    private float maxScroll;
    private long openAt;
    private long lastFrame;
    private float openP;
    private long resetToastUntil;       // 설정 초기화 안내 메시지 표시 종료 시각(ms)

    public ModuleSettingsScreen() {
        super(Component.literal(I18n.tr("클라이언트 허브")));
        int n = modules.size();
        favP = new float[n];
        hoverP = new float[n];
        cats.add(L_ACTIVE);   // 지금 켜져 있는 모드만 (첫 칸 = 기본 관심사)
        cats.add("전체");
        for (int i = 0; i < n; i++) {
            favP[i] = modules.get(i).isInQuick() ? 1 : 0;
            if (!cats.contains(modules.get(i).category)) {
                cats.add(modules.get(i).category);
            }
        }
        chipHoverP = new float[cats.size()];
        selectedCat = 1;   // 기본은 전체 ("사용 중"은 바로 옆 칩)
        rebuildFilter();
    }

    /** 지정한 섹션을 펼친 채로 시작한다 (단축어 키 등 바로가기용). */
    public ModuleSettingsScreen(int section) {
        this();
        this.section = section;
    }

    /** 지정한 모듈의 설정 모달을 연 채로 시작한다 (HUD 배치 화면에서 위젯 우클릭). */
    public ModuleSettingsScreen(String moduleId) {
        this();
        for (int i = 0; i < modules.size(); i++) {
            if (modules.get(i).id.equals(moduleId)) {
                openModal(i);
                return;
            }
        }
    }

    private void rebuildFilter() {
        List<Integer> f = new ArrayList<>();
        String cat = cats.get(selectedCat);
        for (int i = 0; i < modules.size(); i++) {
            ClientModule m = modules.get(i);
            boolean show = switch (cat) {
                case L_ACTIVE -> isActive(m);
                case "전체" -> true;
                default -> m.category.equals(cat);
            };
            if (show) {
                f.add(i);
            }
        }
        filtered = new int[f.size()];
        for (int i = 0; i < f.size(); i++) {
            filtered[i] = f.get(i);
        }
        scroll = 0;
    }

    // ── 레이아웃 ───────────────────────────────────────────────────────────
    private int panelH() {
        return Math.min(this.height - 2 * MARGIN, 264);
    }

    private int panelX() {
        return (this.width - PANEL_W) / 2;
    }

    private int panelY() {
        return (this.height - panelH()) / 2 + Math.round((1 - openP) * 12);
    }

    private int contentX() {
        return panelX() + SB;
    }

    private int contentW() {
        return PANEL_W - SB;
    }

    private int navY(int k) {
        return panelY() + 34 + k * NAV_H;
    }

    private int chipW(Font f, int k) {
        return f.width(I18n.tr(cats.get(k))) + 14;
    }

    private int chipX(Font f, int k) {
        int x = contentX() + PAD;
        for (int j = 0; j < k; j++) {
            x += chipW(f, j) + 5;
        }
        return x;
    }

    private int gridTop() {
        return panelY() + 38;
    }

    private int gridBottom() {
        return panelY() + panelH() - PAD;
    }

    private int cardX(int k) {
        return contentX() + PAD + (k % 2) * (CARD_W + GAP);
    }

    private int cardY(int k) {
        return gridTop() - Math.round(scroll) + (k / 2) * (CARD_H + GAP);
    }

    // ── 드로우 ─────────────────────────────────────────────────────────────
    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        tickAnim(mouseX, mouseY);
        Font f = this.font;

        int px = panelX();
        int py = panelY();
        int ph = panelH();

        g.fill(0, 0, this.width, this.height, Ng.withAlpha(Ng.SCRIM, openP));
        Ng.cardBordered(g, px, py, PANEL_W, ph, Ng.PANEL, Ng.EDGE);
        g.fill(px + 3, py + 1, px + PANEL_W - 3, py + 2, Ng.PANEL_HI);

        g.fill(px + 1, py + 3, px + SB, py + ph - 3, Ng.SIDEBAR);
        g.fill(px + SB, py + 6, px + SB + 1, py + ph - 6, Ng.EDGE_SOFT);
        g.text(f, I18n.tr("클라이언트 허브"), px + 12, py + 13, Ng.TEXT_STRONG, false);
        for (int k = 0; k < SECTIONS.length; k++) {
            drawNav(g, f, k);
        }
        g.text(f, I18n.tr("RShift 닫기"), px + 12, py + ph - 15, Ng.TEXT_FAINT, false);

        if (section == MOD) {
            drawModTab(g, f);
        } else if (section == MACRO) {
            drawMacroTab(g, f, mouseX, mouseY);
        } else if (section == SET) {
            drawSettingsTab(g, f, mouseX, mouseY);
        } else if (section == SOCIAL) {
            drawSocialTab(g, f, mouseX, mouseY);
        }

        if (modal >= 0) {
            drawModal(g, f, mouseX, mouseY);
        }
    }

    private int setX() {
        return contentX() + PAD;
    }

    private int setW() {
        return contentW() - 2 * PAD;
    }

    private int hudBtnY() {
        return panelY() + 56;
    }

    private int resetBtnY() {
        return panelY() + 88;
    }

    private void drawSettingsTab(GuiGraphicsExtractor g, Font f, int mouseX, int mouseY) {
        int cx = contentX();
        int sx = setX();
        int sw = setW();
        g.text(f, I18n.tr("설정"), cx + PAD, panelY() + 14, Ng.TEXT_STRONG, false);
        g.fill(cx + PAD, panelY() + 27, cx + contentW() - PAD, panelY() + 28, Ng.EDGE_SOFT);
        g.text(f, I18n.tr("모듈별 설정은 각 모드 카드를 눌러 조절하세요"), sx, panelY() + 40, Ng.TEXT_FAINT, false);

        int hy = hudBtnY();
        boolean hudHov = Ng.in(mouseX, mouseY, sx, hy, sw, 20);
        Ng.cardBordered(g, sx, hy, sw, 20, hudHov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
        g.centeredText(f, I18n.tr("HUD 배치 변경"), sx + sw / 2, hy + 6, Ng.TEXT_BODY);

        int by = resetBtnY();
        boolean hov = Ng.in(mouseX, mouseY, sx, by, sw, 20);
        Ng.cardBordered(g, sx, by, sw, 20, hov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
        g.centeredText(f, I18n.tr("설정 초기화"), sx + sw / 2, by + 6, Ng.TEXT_BODY);
        if (System.currentTimeMillis() < resetToastUntil) {
            g.centeredText(f, I18n.tr("✓ 기본값으로 초기화되었습니다"), cx + contentW() / 2, by + 26, Ng.ACCENT);
        } else {
            g.centeredText(f, I18n.tr("모든 모드 설정을 기본값으로 되돌립니다"), cx + contentW() / 2, by + 26, Ng.TEXT_FAINT);
        }
    }

    // ── 단축어 탭 ───────────────────────────────────────────────────────────
    // 모드가 아니라 저장해 둔 목록이라 카드 그리드가 아닌 자체 섹션이다. 편집만 별도 화면으로
    // 나간다 — 바닐라 EditBox 는 이 패널 위에 그려지지 않는다(BeamFilterScreen 과 같은 이유).

    private int macTop() {
        return panelY() + 34;
    }

    private int macAddY() {
        return panelY() + panelH() - PAD - 20;
    }

    private int macBottom() {
        return macAddY() - 6;
    }

    private int macRowY(int i) {
        return macTop() - Math.round(macScroll) + i * MAC_ROW;
    }

    private int macEditX() {
        return setX() + setW() - 62;
    }

    private int macRemoveX() {
        return setX() + setW() - 18;
    }

    private void drawMacroTab(GuiGraphicsExtractor g, Font f, int mouseX, int mouseY) {
        int cx = contentX();
        List<MacroConfig.Entry> list = MacroController.list();
        g.text(f, I18n.tr("단축어"), cx + PAD, panelY() + 14, Ng.TEXT_STRONG, false);
        String count = list.size() + " / " + MacroController.MAX;
        g.text(f, count, cx + contentW() - PAD - f.width(count), panelY() + 14, Ng.TEXT_FAINT, false);
        g.fill(cx + PAD, panelY() + 27, cx + contentW() - PAD, panelY() + 28, Ng.EDGE_SOFT);

        int top = macTop();
        int bottom = macBottom();
        if (list.isEmpty()) {
            g.centeredText(f, I18n.tr("저장된 단축어가 없습니다"), cx + contentW() / 2, (top + bottom) / 2 - 4,
                Ng.TEXT_MUTED);
            macMaxScroll = 0;
        } else {
            macMaxScroll = Math.max(0, list.size() * MAC_ROW - (bottom - top));
            macScroll = clamp(macScroll, 0, macMaxScroll);
            g.enableScissor(cx, top, cx + contentW(), bottom);
            for (int i = 0; i < list.size(); i++) {
                int y = macRowY(i);
                if (y + MAC_ROW > top && y < bottom) {
                    drawMacroRow(g, f, list.get(i), y, mouseX, mouseY, mouseY >= top && mouseY < bottom);
                }
            }
            g.disableScissor();
            if (macMaxScroll > 0) {
                int trackH = bottom - top;
                int thumbH = Math.max(16, Math.round(trackH * (trackH / (float) (list.size() * MAC_ROW))));
                int ty = top + Math.round((trackH - thumbH) * (macScroll / macMaxScroll));
                g.fill(cx + contentW() - 4, ty, cx + contentW() - 2, ty + thumbH, Ng.EDGE);
            }
        }

        boolean full = list.size() >= MacroController.MAX;
        int ay = macAddY();
        boolean hov = !full && Ng.in(mouseX, mouseY, setX(), ay, setW(), 20);
        Ng.cardBordered(g, setX(), ay, setW(), 20, hov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
        g.centeredText(f, full ? I18n.tr("가득 참 (최대 %d개)", MacroController.MAX) : I18n.tr("＋ 단축어 추가"),
            setX() + setW() / 2, ay + 6, full ? Ng.TEXT_FAINT : Ng.TEXT_BODY);
    }

    private void drawMacroRow(GuiGraphicsExtractor g, Font f, MacroConfig.Entry e, int y,
                              int mouseX, int mouseY, boolean inList) {
        int x = setX();
        int w = setW();
        boolean hov = inList && Ng.in(mouseX, mouseY, x, y, w, MAC_ROW - 2);
        Ng.card(g, x, y, w, MAC_ROW - 2, hov ? Ng.CARD_HOVER : Ng.CARD);
        String name = e.name.isBlank() ? e.text : e.name;
        InputConstants.Key k = MacroController.parse(e.key);
        // 편집 화면과 같은 표기 — 조합키를 빼면 Ctrl+G 와 G 단축어가 목록에서 똑같아 보인다
        String badge = k == null ? I18n.tr("키 미지정") : KeyMods.prefix(e.mods) + k.getDisplayName().getString();
        int badgeX = macEditX() - 8 - f.width(badge);
        g.text(f, badge, badgeX, y + 6, k == null ? Ng.TEXT_FAINT : Ng.ACCENT, false);
        int textW = Math.max(20, badgeX - 8 - (x + 7));
        g.text(f, Ng.fit(f, name, textW), x + 7, y + 1, Ng.TEXT_STRONG, false);
        g.text(f, Ng.fit(f, e.text, textW), x + 7, y + 10, Ng.TEXT_MUTED, false);
        g.text(f, I18n.tr("편집"), macEditX(), y + 6, Ng.TEXT_BODY, false);
        g.text(f, "✕", macRemoveX(), y + 6, Ng.TEXT_MUTED, false);
    }

    /** 목록 행·추가 버튼 클릭. 전송은 허브를 닫고 게임으로 돌아간다(채팅 결과를 바로 보게). */
    private boolean handleMacroClick(double mx, double my) {
        List<MacroConfig.Entry> list = MacroController.list();
        if (Ng.in(mx, my, setX(), macAddY(), setW(), 20)) {
            if (list.size() < MacroController.MAX) {
                McCompat.setScreen(Minecraft.getInstance(), new MacroEditScreen(this, -1));
            }
            return true;
        }
        if (my < macTop() || my >= macBottom()) {
            return true;
        }
        for (int i = 0; i < list.size(); i++) {
            int y = macRowY(i);
            if (my < y || my >= y + MAC_ROW - 2 || mx < setX() || mx >= setX() + setW()) {
                continue;
            }
            if (mx >= macRemoveX()) {
                list.remove(i);
                Config.get().save();
            } else if (mx >= macEditX()) {
                McCompat.setScreen(Minecraft.getInstance(), new MacroEditScreen(this, i));
            } else {
                MacroController.run(list.get(i));
                McCompat.setScreen(Minecraft.getInstance(), null);
            }
            return true;
        }
        return true;   // 단축어 패널 내부 클릭은 소비
    }

    private void drawModTab(GuiGraphicsExtractor g, Font f) {
        int py = panelY();
        for (int k = 0; k < cats.size(); k++) {
            boolean sel = k == selectedCat;
            int cw = chipW(f, k);
            int cxp = chipX(f, k);
            Ng.card(g, cxp, py + 11, cw, 15, sel ? Ng.NAV_SEL : Ng.lerpColor(0x00FFFFFF, Ng.CARD, chipHoverP[k]));
            g.text(f, I18n.tr(cats.get(k)), cxp + 7, py + 15, sel ? Ng.TEXT_STRONG : Ng.TEXT_MUTED, false);
        }
        g.fill(contentX() + PAD, py + 32, contentX() + contentW() - PAD, py + 33, Ng.EDGE_SOFT);

        if (filtered.length == 0) {
            g.centeredText(f, I18n.tr("지금 켜져 있는 모드가 없습니다"), contentX() + contentW() / 2,
                gridTop() + 12, Ng.TEXT_FAINT);
            maxScroll = 0;
            return;
        }

        int rows = (filtered.length + 1) / 2;
        maxScroll = Math.max(0, rows * (CARD_H + GAP) - GAP - (gridBottom() - gridTop()));
        scroll = clamp(scroll, 0, maxScroll);

        g.enableScissor(contentX(), gridTop(), contentX() + contentW(), gridBottom());
        for (int k = 0; k < filtered.length; k++) {
            int cy = cardY(k);
            if (cy + CARD_H > gridTop() && cy < gridBottom()) {
                drawCard(g, f, k);
            }
        }
        g.disableScissor();

        if (maxScroll > 0) {
            int trackH = gridBottom() - gridTop();
            int thumbH = Math.max(16, Math.round(trackH * (trackH / (float) (rows * (CARD_H + GAP)))));
            int ty = gridTop() + Math.round((trackH - thumbH) * (scroll / maxScroll));
            g.fill(contentX() + contentW() - 4, ty, contentX() + contentW() - 2, ty + thumbH, Ng.EDGE);
        }
    }

    private void drawCard(GuiGraphicsExtractor g, Font f, int k) {
        int i = filtered[k];
        ClientModule m = modules.get(i);
        int x = cardX(k);
        int y = cardY(k);
        Ng.cardBordered(g, x, y, CARD_W, CARD_H, Ng.lerpColor(Ng.CARD, Ng.CARD_HOVER, hoverP[i]), Ng.EDGE_SOFT);
        if (isActive(m)) {
            g.fill(x + 2, y + 8, x + 4, y + CARD_H - 8, Ng.ACCENT);
        }

        g.text(f, m.name, x + 10, y + 8, Ng.TEXT_STRONG, false);
        String key = m.keyDisplay();
        if (!key.isEmpty()) {
            g.text(f, "[" + key + "]", x + 10 + f.width(m.name) + 6, y + 8, Ng.TEXT_FAINT, false);
        }
        // 카드는 자리가 좁아 두 줄까지만. 전문은 카드를 눌러 연 모달에서 다 보인다.
        List<String> lines = Ng.wrap(f, m.desc, CARD_W - 20, 2);
        for (int li = 0; li < lines.size(); li++) {
            g.text(f, lines.get(li), x + 10, y + 21 + li * 9, Ng.TEXT_MUTED, false);
        }

        int by = y + CARD_H - 17;
        if (m.quickable()) {
            // ★ 자체가 즐겨찾기 스위치 — 켜면 밝게, 끄면 흐리게.
            g.text(f, "★", x + FAV_X, by + 3, Ng.lerpColor(Ng.TEXT_FAINT, Ng.ACCENT, favP[i]), false);
        }
        String hint = I18n.tr("설정 ›");
        g.text(f, hint, x + CARD_W - 10 - f.width(hint), by + 3,
            Ng.lerpColor(Ng.TEXT_FAINT, Ng.TEXT_STRONG, hoverP[i]), false);
    }

    // ── 소셜 탭 ─────────────────────────────────────────────────────────────
    private enum RT { HEADER, ITEM, EMPTY }

    private record SRow(RT type, String text, SocialData.Friend friend, String kind) {}

    private record SBtn(String label, String action, String pid, int x, int y, int w, int h) {}

    // 내 상태 — id 는 런처가 읽어 게시하는 값, 색은 친구 목록 점과 같다.
    private static final String[] STATUS_IDS = {"online", "away", "offline"};
    private static final String[] STATUS_LABELS = {"온라인", "자리비움", "오프라인"};
    private static final int[] STATUS_COLORS = {0xFF55D06A, 0xFFF2B33D, 0xFF7A7F87};
    private static final int PROFILE_H = 38;
    private static final int FACE = 24;
    private static final int CHIP_H = 12;

    private java.util.function.Supplier<PlayerSkin> mySkin;

    private int profileY() {
        return panelY() + 32;
    }

    private int chipsX() {
        return contentX() + PAD + 8 + FACE + 7;
    }

    private int chipsY() {
        return profileY() + 21;
    }

    private int stW(Font f, int i) {
        return f.width(I18n.tr(STATUS_LABELS[i])) + 16;
    }

    private int stX(Font f, int i) {
        int x = chipsX();
        for (int k = 0; k < i; k++) {
            x += stW(f, k) + 4;
        }
        return x;
    }

    private static int statusIndex(String id) {
        for (int i = 0; i < STATUS_IDS.length; i++) {
            if (STATUS_IDS[i].equals(id)) {
                return i;
            }
        }
        return 0;
    }

    private void drawProfile(GuiGraphicsExtractor g, Font f, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int x = contentX() + PAD;
        int y = profileY();
        Ng.cardBordered(g, x, y, contentW() - 2 * PAD, PROFILE_H, Ng.CARD, Ng.EDGE_SOFT);
        try {
            if (mySkin == null) {
                mySkin = mc.getSkinManager().createLookup(mc.getGameProfile(), false);
            }
            PlayerFaceExtractor.extractRenderState(g, mySkin.get(), x + 7, y + 7, FACE);
        } catch (Throwable ignore) {
            // 얼굴은 장식 — 못 그려도 이름과 상태는 보인다.
        }
        g.text(f, mc.getUser().getName(), chipsX(), y + 8, Ng.TEXT_STRONG, false);
        int cur = statusIndex(Config.get().presenceStatus);
        for (int i = 0; i < STATUS_IDS.length; i++) {
            int cx = stX(f, i);
            int w = stW(f, i);
            boolean sel = i == cur;
            boolean hov = Ng.in(mouseX, mouseY, cx, chipsY(), w, CHIP_H);
            Ng.cardBordered(g, cx, chipsY(), w, CHIP_H, sel ? Ng.NAV_SEL : (hov ? Ng.CARD_HOVER : Ng.CARD),
                sel ? Ng.EDGE : Ng.EDGE_SOFT);
            g.fill(cx + 5, chipsY() + 4, cx + 9, chipsY() + 8, STATUS_COLORS[i]);
            g.text(f, I18n.tr(STATUS_LABELS[i]), cx + 12, chipsY() + 2, sel ? Ng.TEXT_STRONG : Ng.TEXT_MUTED, false);
        }
    }

    private boolean handleProfileClick(double mx, double my) {
        for (int i = 0; i < STATUS_IDS.length; i++) {
            if (Ng.in(mx, my, stX(this.font, i), chipsY(), stW(this.font, i), CHIP_H)) {
                Config c = Config.get();
                if (!STATUS_IDS[i].equals(c.presenceStatus)) {
                    c.presenceStatus = STATUS_IDS[i];
                    c.save();
                }
                return true;
            }
        }
        return false;
    }

    private int socActionY() {
        return panelY() + 76;
    }

    private int socBannerY() {
        return panelY() + 96;
    }

    private boolean socBannerShown() {
        SocialData.Snapshot s = social.get();
        return s.state == SocialData.State.OK && s.prefsKnown
            && !(s.friendsEnabled && s.acceptInvites);
    }

    private int socBodyTop() {
        return panelY() + (socBannerShown() ? 116 : 94);
    }

    private int socBodyBottom() {
        return panelY() + panelH() - PAD - 10;
    }

    private int socAddX() {
        return contentX() + PAD;
    }

    private int socRefreshX() {
        return contentX() + contentW() - PAD - 52;
    }

    private int socEnableX() {
        return contentX() + contentW() - PAD - 44;
    }

    private int rowH(RT t) {
        return t == RT.ITEM ? SOC_ITEM_H : SOC_HEADER_H;
    }

    private List<SRow> buildRows(SocialData.Snapshot s) {
        List<SRow> rows = new ArrayList<>();
        addSection(rows, I18n.tr("받은 요청"), s.incoming, "incoming", I18n.tr("받은 친구 요청이 없어요"));
        addSection(rows, I18n.tr("보낸 요청"), s.outgoing, "outgoing", I18n.tr("보낸 친구 요청이 없어요"));
        addSection(rows, I18n.tr("친구"), s.friends, "friend", I18n.tr("아직 친구가 없어요 — 친구 추가로 요청을 보내보세요"));
        return rows;
    }

    private void addSection(List<SRow> rows, String title, List<SocialData.Friend> people,
                            String kind, String emptyMsg) {
        rows.add(new SRow(RT.HEADER, title + (people.isEmpty() ? "" : " · " + people.size()), null, null));
        if (people.isEmpty()) {
            rows.add(new SRow(RT.EMPTY, emptyMsg, null, null));
        } else {
            for (SocialData.Friend fr : people) {
                rows.add(new SRow(RT.ITEM, null, fr, kind));
            }
        }
    }

    private List<SBtn> itemButtons(SRow r, int y) {
        List<SBtn> out = new ArrayList<>();
        String[][] defs = switch (r.kind) {
            case "incoming" -> new String[][]{{I18n.tr("수락"), "accept"}, {I18n.tr("거절"), "remove"}};
            case "outgoing" -> new String[][]{{I18n.tr("취소"), "remove"}};
            default -> new String[][]{{I18n.tr("삭제"), "remove"}};
        };
        int right = contentX() + contentW() - PAD;
        for (int i = defs.length - 1; i >= 0; i--) {
            int w = this.font.width(defs[i][0]) + 10;
            right -= w;
            out.add(0, new SBtn(defs[i][0], defs[i][1], r.friend.profileId(), right, y + 2, w, SOC_BTN_H));
            right -= 4;
        }
        return out;
    }

    private void drawSocialTab(GuiGraphicsExtractor g, Font f, int mouseX, int mouseY) {
        int cx = contentX();
        int py = panelY();
        g.text(f, I18n.tr("소셜"), cx + PAD, py + 13, Ng.TEXT_STRONG, false);
        g.fill(cx + PAD, py + 26, cx + contentW() - PAD, py + 27, Ng.EDGE_SOFT);
        drawProfile(g, f, mouseX, mouseY);

        socButton(g, f, socAddX(), socActionY(), 76, I18n.tr("＋ 친구 추가"), mouseX, mouseY);
        socButton(g, f, socRefreshX(), socActionY(), 52, I18n.tr("새로고침"), mouseX, mouseY);

        if (socBannerShown()) {
            g.text(f, I18n.tr("친구 기능이 꺼져 있어요"), cx + PAD, socBannerY() + 4, Ng.TEXT_MUTED, false);
            socButton(g, f, socEnableX(), socBannerY(), 44, I18n.tr("켜기"), mouseX, mouseY);
        }

        SocialData.Snapshot s = social.get();
        int top = socBodyTop();
        int bottom = socBodyBottom();
        if (s.state != SocialData.State.OK) {
            String msg = switch (s.state) {
                case LOADING -> I18n.tr("불러오는 중…");
                case ERROR -> s.message.isEmpty() ? I18n.tr("친구 정보를 불러오지 못했어요.") : s.message;
                default -> I18n.tr("새로고침을 눌러 친구 목록을 불러오세요.");
            };
            g.centeredText(f, Ng.fit(f, msg, contentW() - 2 * PAD), cx + contentW() / 2, (top + bottom) / 2, Ng.TEXT_MUTED);
        } else {
            // 프레즌스("어느 서버")를 주기적으로 조회(탭이 열려 있는 동안, ~40초마다).
            long now = System.currentTimeMillis();
            if (now - lastPresenceMs > 40_000L) {
                lastPresenceMs = now;
                kr.tycoon.client.features.social.PresenceClient.refresh(social, s.friends);
            }
            drawSocialList(g, f, s, top, bottom, mouseX, mouseY);
        }

        String toast = social.toast();
        if (!toast.isEmpty()) {
            g.centeredText(f, Ng.fit(f, toast, contentW() - 2 * PAD), cx + contentW() / 2, py + panelH() - PAD - 7, Ng.ACCENT);
        }
    }

    private void drawSocialList(GuiGraphicsExtractor g, Font f, SocialData.Snapshot s,
                                int top, int bottom, int mouseX, int mouseY) {
        int cx = contentX();
        List<SRow> rows = buildRows(s);
        int total = 0;
        for (SRow r : rows) {
            total += rowH(r.type);
        }
        socMaxScroll = Math.max(0, total - (bottom - top));
        socScroll = clamp(socScroll, 0, socMaxScroll);

        g.enableScissor(cx, top, cx + contentW(), bottom);
        int y = top - Math.round(socScroll);
        for (SRow r : rows) {
            int h = rowH(r.type);
            if (y + h > top && y < bottom) {
                drawSRow(g, f, r, y, mouseX, mouseY);
            }
            y += h;
        }
        g.disableScissor();

        if (socMaxScroll > 0) {
            int trackH = bottom - top;
            int thumbH = Math.max(16, Math.round(trackH * (trackH / (float) total)));
            int ty = top + Math.round((trackH - thumbH) * (socScroll / socMaxScroll));
            g.fill(cx + contentW() - 4, ty, cx + contentW() - 2, ty + thumbH, Ng.EDGE);
        }
    }

    private void drawSRow(GuiGraphicsExtractor g, Font f, SRow r, int y, int mouseX, int mouseY) {
        int cx = contentX();
        if (r.type == RT.HEADER) {
            g.text(f, r.text, cx + PAD, y + 5, Ng.TEXT_MUTED, false);
            return;
        }
        if (r.type == RT.EMPTY) {
            g.text(f, Ng.fit(f, r.text, contentW() - 2 * PAD), cx + PAD, y + 3, Ng.TEXT_FAINT, false);
            return;
        }
        List<SBtn> btns = itemButtons(r, y);
        int rightLimit = btns.isEmpty() ? cx + contentW() - PAD : btns.get(0).x - 6;
        // 친구 행: 이름 앞 상태 점(온라인·자리비움·오프라인) + 접속 중인 서버를 이름과 버튼 사이에 우측 정렬로.
        int nameX = cx + PAD;
        if (r.kind.equals("friend")) {
            SocialData.Presence pres = social.presenceOf(r.friend.profileId());
            int si = pres == null ? 2 : statusIndex(pres.status());
            g.fill(nameX, y + 7, nameX + 5, y + 12, STATUS_COLORS[si]);
            nameX += 9;
            if (pres != null) {
                int pw = f.width(pres.server());
                g.text(f, pres.server(), rightLimit - pw, y + 5, Ng.TEXT_MUTED, false);
                rightLimit -= pw + 8;
            }
        }
        String name = r.friend.name().isEmpty() ? r.friend.profileId() : r.friend.name();
        g.text(f, Ng.fit(f, name, Math.max(10, rightLimit - nameX)), nameX, y + 5, Ng.TEXT_BODY, false);
        for (SBtn b : btns) {
            boolean danger = b.action.equals("remove");
            boolean hov = Ng.in(mouseX, mouseY, b.x, b.y, b.w, b.h);
            Ng.cardBordered(g, b.x, b.y, b.w, b.h, hov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
            g.centeredText(f, b.label, b.x + b.w / 2, b.y + 3, danger ? Ng.TEXT_MUTED : Ng.TEXT_BODY);
        }
    }

    private void socButton(GuiGraphicsExtractor g, Font f, int x, int y, int w, String label, int mouseX, int mouseY) {
        boolean hov = Ng.in(mouseX, mouseY, x, y, w, 16);
        Ng.cardBordered(g, x, y, w, 16, hov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
        g.centeredText(f, label, x + w / 2, y + 4, Ng.TEXT_BODY);
    }

    private void ensureSocialLoaded() {
        if (social.get().state == SocialData.State.IDLE) {
            SocialClient.loadAll(social);
            lastPresenceMs = 0;   // 친구가 로드되면 곧바로 프레즌스도 조회
        }
    }

    private boolean handleSocialClick(double mx, double my) {
        if (handleProfileClick(mx, my)) {
            return true;
        }
        if (Ng.in(mx, my, socAddX(), socActionY(), 76, 16)) {
            McCompat.setScreen(Minecraft.getInstance(), new kr.tycoon.client.features.social.AddFriendScreen(this, social));
            return true;
        }
        if (Ng.in(mx, my, socRefreshX(), socActionY(), 52, 16)) {
            SocialClient.loadAll(social);
            lastPresenceMs = 0;
            return true;
        }
        if (socBannerShown() && Ng.in(mx, my, socEnableX(), socBannerY(), 44, 16)) {
            SocialClient.enableFriends(social);
            return true;
        }
        int top = socBodyTop();
        int bottom = socBodyBottom();
        if (social.get().state == SocialData.State.OK && my >= top && my < bottom) {
            List<SRow> rows = buildRows(social.get());
            int y = top - Math.round(socScroll);
            for (SRow r : rows) {
                int h = rowH(r.type);
                if (r.type == RT.ITEM && my >= y && my < y + h) {
                    for (SBtn b : itemButtons(r, y)) {
                        if (Ng.in(mx, my, b.x, b.y, b.w, b.h)) {
                            if (b.action.equals("accept")) {
                                SocialClient.accept(social, b.pid);
                            } else {
                                SocialClient.remove(social, b.pid);
                            }
                            return true;
                        }
                    }
                }
                y += h;
            }
        }
        return true;   // 소셜 패널 내부 클릭은 소비(뒤 배경 클릭 방지)
    }

    // ── 모달 (스키마 자동 생성) ─────────────────────────────────────────────
    private int modalW() {
        return MODAL_W;
    }

    private int optH(Opt o) {
        return o.kind == Opt.Kind.SLIDER ? OPT_SLIDER_ROW : OPT_ROW;
    }

    private int optsH() {
        int h = 0;
        for (Opt o : modalOpts) {
            h += optH(o);
        }
        return h;
    }

    /**
     * 설명 줄들(여러 줄로 접힘). 폰트는 init 이후에야 있으므로 그릴 때 만들고, 모듈이 바뀔 때만
     * 다시 만든다. 설명이 잘리지 않게 하려고 헤더 높이가 줄 수에 따라 늘어난다.
     */
    private List<String> modalDesc() {
        if (modalDescFor != modal) {
            modalDesc = modal < 0 ? List.of()
                : Ng.wrap(this.font, modules.get(modal).desc, MODAL_W - 28, 4);
            modalDescFor = modal;
        }
        return modalDesc;
    }

    /** 제목 + 설명(여러 줄) + 헤더 컨트롤 + 구분선까지의 높이. */
    private int headH() {
        return MODAL_HEAD + Math.max(0, modalDesc().size() - 1) * 10;
    }

    /** 실행 버튼이 없는 모듈은 아래 여백만. */
    private int modalFoot() {
        return modal >= 0 && modules.get(modal).hasAction() ? MODAL_FOOT : 8;
    }

    /** 설정이 없는 모듈도 안내 문구가 들어갈 자리는 남긴다(실행 버튼과 겹치지 않게). */
    private int bodyH() {
        return modalOpts.isEmpty() ? 24 : optsH();
    }

    private int modalH() {
        return Math.min(this.height - 2 * MARGIN, headH() + bodyH() + modalFoot() + 4);
    }

    private int modalX() {
        return (this.width - modalW()) / 2;
    }

    private int modalY() {
        return (this.height - modalH()) / 2;
    }

    private int msx() {
        return modalX() + 16;
    }

    private int msw() {
        return modalW() - 32;
    }

    /** ON/OFF·★·키 뱃지가 놓이는 줄. 설명이 길어지면 그만큼 내려간다. */
    private int headRowY() {
        return modalY() + 42 + Math.max(0, modalDesc().size() - 1) * 10;
    }

    /** ★ 자리. 스위치가 없는 모듈은 그 자리가 비므로 ★ 를 왼쪽 끝으로 당긴다. */
    private int favX() {
        return modalX() + (modal >= 0 && modules.get(modal).hasToggle() ? 46 : 14);
    }

    /** 키 뱃지는 오른쪽 정렬 — 그리기와 히트테스트가 같은 x 를 쓰게 한 곳에서 계산한다. */
    private int badgeX(Font f, String badge) {
        return modalX() + modalW() - 14 - f.width(badge);
    }

    private int bodyTop() {
        return modalY() + headH();
    }

    private int bodyBottom() {
        return modalY() + modalH() - modalFoot();
    }

    private int maxModalScroll() {
        return Math.max(0, optsH() - (bodyBottom() - bodyTop()));
    }

    /** i번째 설정 항목의 y (스크롤 반영). */
    private int optY(int i) {
        int y = bodyTop() - Math.round(modalScroll);
        for (int k = 0; k < i; k++) {
            y += optH(modalOpts.get(k));
        }
        return y;
    }

    private int useBtnY() {
        return modalY() + modalH() - 28;
    }

    private void drawModal(GuiGraphicsExtractor g, Font f, int mouseX, int mouseY) {
        ClientModule m = modules.get(modal);
        int mw = modalW();
        int mh = modalH();
        int mx0 = modalX();
        int my0 = modalY();

        g.fill(0, 0, this.width, this.height, 0x99000000);
        Ng.cardBordered(g, mx0, my0, mw, mh, Ng.PANEL, Ng.EDGE);
        g.fill(mx0 + 3, my0 + 1, mx0 + mw - 3, my0 + 2, Ng.PANEL_HI);

        g.text(f, m.name, mx0 + 14, my0 + 12, Ng.TEXT_STRONG, false);
        boolean xHov = Ng.in(mouseX, mouseY, mx0 + mw - 20, my0 + 8, 14, 14);
        g.text(f, "✕", mx0 + mw - 17, my0 + 10, xHov ? Ng.TEXT_STRONG : Ng.TEXT_MUTED, false);
        List<String> desc = modalDesc();
        for (int i = 0; i < desc.size(); i++) {
            g.text(f, desc.get(i), mx0 + 14, my0 + 26 + i * 10, Ng.TEXT_MUTED, false);
        }

        // 헤더 고정 3요소(모든 모듈 동일 위치): ON/OFF · 즐겨찾기 ★ · 키바인딩 뱃지
        // 일회성 도구는 스위치 없이 아래 실행 버튼만 갖는다(중복 컨트롤 금지).
        if (m.hasToggle()) {
            Ng.toggle(g, mx0 + 14, headRowY(), m.isEnabled() ? 1f : 0f);
        }
        if (m.quickable()) {
            g.text(f, "★", favX(), headRowY() + 3, m.isInQuick() ? Ng.ACCENT : Ng.TEXT_FAINT, false);
        }
        // 키 뱃지 — 지정 가능한 모듈이면 눌러서 바로 바꾼다(바닐라 조작 설정에도 그대로 반영된다).
        boolean canBind = KeyBindings.assignable(m.id);
        String badge;
        int badgeColor;
        if (awaitKey) {
            badge = I18n.tr("> 키를 누르세요 <");
            badgeColor = Ng.ACCENT;
        } else if (canBind) {
            String key = KeyBindings.displayOf(m.id);
            badge = I18n.tr("키 ") + (key.isEmpty() ? I18n.tr("미지정") : key);
            boolean bHov = Ng.in(mouseX, mouseY, badgeX(f, badge), headRowY(), f.width(badge) + 4, 12);
            badgeColor = bHov ? Ng.TEXT_STRONG : Ng.TEXT_MUTED;
        } else {
            badge = I18n.tr("전용 키 없음");
            badgeColor = Ng.TEXT_FAINT;
        }
        g.text(f, badge, badgeX(f, badge), headRowY() + 3, badgeColor, false);
        if (awaitKey) {
            g.text(f, I18n.tr("ESC 취소 · Delete 해제"), mx0 + 14, headRowY() + 22, Ng.TEXT_FAINT, false);
        } else if (keyConflict != null) {
            g.text(f, "⚠ " + I18n.tr("%s 와 겹칩니다", keyConflict), mx0 + 14, headRowY() + 22, WARN_COLOR, false);
        }
        g.fill(mx0 + 14, headRowY() + 18, mx0 + mw - 14, headRowY() + 19, Ng.EDGE_SOFT);

        modalScroll = clamp(modalScroll, 0, maxModalScroll());
        g.enableScissor(mx0, bodyTop(), mx0 + mw, bodyBottom());
        for (int i = 0; i < modalOpts.size(); i++) {
            Opt o = modalOpts.get(i);
            int y = optY(i);
            if (y + optH(o) > bodyTop() && y < bodyBottom()) {
                drawOpt(g, f, o, y, mouseX, mouseY);
            }
        }
        g.disableScissor();
        if (modalOpts.isEmpty()) {
            g.centeredText(f, I18n.tr("조절할 설정이 없습니다"), mx0 + mw / 2,
                (bodyTop() + bodyBottom()) / 2 - f.lineHeight / 2, Ng.TEXT_FAINT);
        }

        if (m.hasAction()) {
            int bx = mx0 + 16;
            int bw = mw - 32;
            int bty = useBtnY();
            boolean bHov = Ng.in(mouseX, mouseY, bx, bty, bw, 20);
            Ng.cardBordered(g, bx, bty, bw, 20, bHov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
            g.centeredText(f, m.actionLabel(), bx + bw / 2, bty + 6, Ng.TEXT_STRONG);
        }
    }

    /** 스키마 항목 하나를 종류에 맞는 위젯으로 그린다. 모듈별 분기는 여기에 없다. */
    private void drawOpt(GuiGraphicsExtractor g, Font f, Opt o, int y, int mouseX, int mouseY) {
        int mx0 = modalX();
        int mw = modalW();
        boolean on = o.usable();
        boolean hov = on && Ng.in(mouseX, mouseY, mx0 + 8, y, mw - 16, optH(o) - 2);
        if (!on) {
            // 조작 불가 — 흐리게 그려서 "지금은 못 만진다"를 보이게 한다.
            g.text(f, o.label, mx0 + 14, y + (o.kind == Opt.Kind.SLIDER ? 2 : 6), Ng.TEXT_FAINT, false);
            if (o.kind == Opt.Kind.SLIDER) {
                String v = o.display();
                g.text(f, v, mx0 + mw - 14 - f.width(v), y + 2, Ng.TEXT_FAINT, false);
                g.fill(msx(), y + 18, msx() + msw(), y + 22, Ng.EDGE_SOFT);
            }
            return;
        }

        if (o.kind == Opt.Kind.ACTION) {
            Ng.cardBordered(g, msx(), y, msw(), 20, hov ? Ng.CARD_HOVER : Ng.CARD, Ng.EDGE_SOFT);
            g.centeredText(f, o.label, msx() + msw() / 2, y + 6, Ng.TEXT_BODY);
            return;
        }
        if (hov && o.kind != Opt.Kind.SLIDER) {
            Ng.card(g, mx0 + 8, y, mw - 16, optH(o) - 2, Ng.CARD);
        }
        boolean slider = o.kind == Opt.Kind.SLIDER;
        g.text(f, o.label, mx0 + 14, y + (slider ? 2 : 6), Ng.TEXT_BODY, false);
        switch (o.kind) {
            case TOGGLE -> Ng.toggle(g, mx0 + mw - 14 - Ng.TOGGLE_W, y + 4, (float) o.value());
            case COLOR -> Ng.cardBordered(g, mx0 + mw - 14 - SWATCH, y + 4, SWATCH, SWATCH,
                (int) (long) o.value(), Ng.EDGE);
            case CYCLE -> {
                String v = o.display() + " ›";
                g.text(f, v, mx0 + mw - 14 - f.width(v), y + 6, Ng.TEXT_STRONG, false);
            }
            case SLIDER -> {
                String v = o.display();
                g.text(f, v, mx0 + mw - 14 - f.width(v), y + 2, Ng.TEXT_MUTED, false);
                drawSlider(g, msx(), y + 18, msw(), o.fraction());
            }
            default -> { }
        }
    }

    /** 트랙 + 채움 + 손잡이. t는 0..1. */
    private void drawSlider(GuiGraphicsExtractor g, int sx, int ty, int sw, double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        int kx = sx + (int) Math.round(t * (sw - 8));
        g.fill(sx, ty, sx + sw, ty + 4, Ng.EDGE_SOFT);
        g.fill(sx, ty, kx + 4, ty + 4, Ng.withAlpha(Ng.ACCENT, 0.45f));
        Ng.card(g, kx, ty - 4, 8, 12, Ng.ACCENT);
    }

    private void openModal(int index) {
        modal = index;
        modalOpts = modules.get(index).opts();
        modalScroll = 0;
        draggingOpt = -1;
    }

    /** 닫으면서 저장 — 슬라이더 드래그 결과까지 여기서 확정된다. */
    /** 대기 상태를 끝내고 실제로 지정한다. 충돌하면 지정은 하되 경고를 남긴다(바닐라와 같은 방식). */
    private void finishAssign(InputConstants.Key key) {
        ClientModule m = modules.get(modal);
        keyConflict = KeyBindings.conflictLabel(m.id, key);
        KeyBindings.assign(m.id, key);
        awaitKey = false;
    }

    private void closeModal() {
        modal = -1;
        modalOpts = List.of();
        draggingOpt = -1;
        awaitKey = false;
        keyConflict = null;
        Config.get().save();
    }

    private int activeCount() {
        int n = 0;
        for (ClientModule m : modules) {
            if (isActive(m)) {
                n++;
            }
        }
        return n;
    }

    /** 카드 왼쪽 상태등 — 지금 실제로 작동 중인가. */
    private boolean isActive(ClientModule m) {
        return switch (m.id) {
            case "brightness" -> BrightnessController.isActive();
            case "autosprint" -> ToggleSprintController.isActive();
            case "camera" -> PhotoModeController.isActive();
            // 화면을 여는 도구형 모듈과 홀드 키(줌)는 '작동 중' 개념이 없다.
            case "calc", "timer", "whisper", "zoom" -> false;
            default -> m.isEnabled();
        };
    }

    // ── 애니메이션 ─────────────────────────────────────────────────────────
    private void tickAnim(int mouseX, int mouseY) {
        long now = System.nanoTime();
        if (openAt == 0) {
            openAt = now;
            lastFrame = now;
        }
        float dt = Math.min(0.05f, (now - lastFrame) / 1_000_000_000f);
        lastFrame = now;
        openP = Ng.easeOut(Math.min(1f, (now - openAt) / (float) OPEN_NANOS));
        float rate = Math.min(1f, dt * 14f);
        for (int i = 0; i < modules.size(); i++) {
            favP[i] += ((modules.get(i).isInQuick() ? 1 : 0) - favP[i]) * rate;
        }
        for (int k = 0; k < SECTIONS.length; k++) {
            boolean hov = modal < 0 && Ng.in(mouseX, mouseY, panelX() + 8, navY(k), SB - 14, NAV_H - 3);
            navHoverP[k] += ((hov ? 1 : 0) - navHoverP[k]) * rate;
        }
        if (section == MOD) {
            Font f = this.font;
            // "사용 중" 목록은 모듈을 켜고 끄면 바로 달라져야 한다 — 개수가 변하면 다시 만든다.
            if (cats.get(selectedCat).equals(L_ACTIVE) && filtered.length != activeCount()) {
                rebuildFilter();
            }
            for (int k = 0; k < cats.size(); k++) {
                boolean hov = modal < 0 && Ng.in(mouseX, mouseY, chipX(f, k), panelY() + 11, chipW(f, k), 15);
                chipHoverP[k] += ((hov ? 1 : 0) - chipHoverP[k]) * rate;
            }
            for (int k = 0; k < filtered.length; k++) {
                int i = filtered[k];
                boolean hov = modal < 0 && mouseY >= gridTop() && mouseY < gridBottom()
                    && Ng.in(mouseX, mouseY, cardX(k), cardY(k), CARD_W, CARD_H);
                hoverP[i] += ((hov ? 1 : 0) - hoverP[i]) * rate;
            }
        }
    }

    private void drawNav(GuiGraphicsExtractor g, Font f, int k) {
        int nx = panelX() + 8;
        int ny = navY(k);
        boolean sel = k == section;
        Ng.card(g, nx, ny, SB - 14, NAV_H - 3, sel ? Ng.NAV_SEL : Ng.lerpColor(0x00FFFFFF, Ng.CARD, navHoverP[k]));
        if (sel) {
            g.fill(nx + 1, ny + 3, nx + 3, ny + NAV_H - 6, Ng.ACCENT);
        }
        int col = sel ? Ng.TEXT_STRONG : Ng.TEXT_MUTED;
        g.text(f, I18n.tr(SECTIONS[k]), nx + 9, ny + 6, col, false);
    }

    // ── 입력 ───────────────────────────────────────────────────────────────
    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        if (modal >= 0) {
            modalScroll = clamp(modalScroll - (float) dy * 16f, 0, maxModalScroll());
        } else if (section == MOD) {
            scroll = clamp(scroll - (float) dy * 20f, 0, maxScroll);
        } else if (modal < 0 && section == SOCIAL) {
            socScroll = clamp(socScroll - (float) dy * 20f, 0, socMaxScroll);
        } else if (modal < 0 && section == MACRO) {
            macScroll = clamp(macScroll - (float) dy * 20f, 0, macMaxScroll);
        }
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // ⚠ 버튼 필터보다 먼저. 대기 중엔 클릭 자체가 키 입력이고, 사이드 버튼(4·5)은
        // 아래 `button() != 0` 에서 걸러져 여기까지 못 온다.
        if (modal >= 0 && awaitKey) {
            finishAssign(InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }
        if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        if (modal >= 0) {
            ClientModule m = modules.get(modal);
            if (Ng.in(mx, my, modalX() + modalW() - 20, modalY() + 8, 14, 14)) {
                closeModal();
                return true;
            }
            if (m.hasToggle() && Ng.in(mx, my, modalX() + 14, headRowY(), Ng.TOGGLE_W, Ng.TOGGLE_H)) {
                m.toggleEnabled();
                return true;
            }
            if (m.quickable() && Ng.in(mx, my, favX() - 3, headRowY(), 14, Ng.TOGGLE_H)) {
                m.toggleInQuick();
                return true;
            }
            if (KeyBindings.assignable(m.id)) {
                String badge = I18n.tr("키 ") + (m.keyDisplay().isEmpty() ? I18n.tr("미지정") : m.keyDisplay());
                if (Ng.in(mx, my, badgeX(this.font, badge), headRowY(), this.font.width(badge) + 4, 12)) {
                    awaitKey = true;
                    keyConflict = null;
                    return true;
                }
            }
            if (my >= bodyTop() && my < bodyBottom() && handleOptClick(mx, my)) {
                return true;
            }
            if (m.hasAction() && Ng.in(mx, my, modalX() + 16, useBtnY(), modalW() - 32, 20)) {
                m.runAction();
                return true;
            }
            if (!Ng.in(mx, my, modalX(), modalY(), modalW(), modalH())) {
                closeModal();
            }
            return true;
        }

        Font f = this.font;
        for (int k = 0; k < SECTIONS.length; k++) {
            if (Ng.in(mx, my, panelX() + 8, navY(k), SB - 14, NAV_H - 3)) {
                section = k;
                if (k == SOCIAL) {
                    ensureSocialLoaded();
                }
                return true;
            }
        }
        if (section == SOCIAL) {
            return handleSocialClick(mx, my);
        }
        if (section == MACRO) {
            return handleMacroClick(mx, my);
        }
        if (section == MOD) {
            for (int k = 0; k < cats.size(); k++) {
                if (Ng.in(mx, my, chipX(f, k), panelY() + 11, chipW(f, k), 15)) {
                    if (k != selectedCat) {
                        selectedCat = k;
                        rebuildFilter();
                    }
                    return true;
                }
            }
            if (my >= gridTop() && my < gridBottom()) {
                for (int k = 0; k < filtered.length; k++) {
                    if (handleCardClick(k, mx, my)) {
                        return true;
                    }
                }
            }
        }
        if (section == SET && Ng.in(mx, my, setX(), hudBtnY(), setW(), 20)) {
            McCompat.setScreen(Minecraft.getInstance(), new HudLayoutScreen(this));
            return true;
        }
        if (section == SET && Ng.in(mx, my, setX(), resetBtnY(), setW(), 20)) {
            Config.reset();
            KeyBindings.reapply();
            resetToastUntil = System.currentTimeMillis() + 2000;
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** 스키마 항목 클릭 — 슬라이더는 드래그 시작, 나머지는 다음 값/실행. */
    private boolean handleOptClick(double mx, double my) {
        for (int i = 0; i < modalOpts.size(); i++) {
            Opt o = modalOpts.get(i);
            if (!o.usable()) {
                continue;   // 스위치를 켜기 전에는 못 만진다(그리기는 흐리게)
            }
            int y = optY(i);
            if (my < y || my >= y + optH(o)) {
                continue;
            }
            if (o.kind == Opt.Kind.SLIDER) {
                o.setFraction((mx - msx()) / (double) (msw() - 8));
                draggingOpt = i;
            } else if (o.kind == Opt.Kind.ACTION) {
                o.action.run();
            } else {
                o.advance();
                Config.get().save();
            }
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingOpt >= 0 && draggingOpt < modalOpts.size()) {
            modalOpts.get(draggingOpt).setFraction((event.x() - msx()) / (double) (msw() - 8));
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingOpt >= 0) {
            draggingOpt = -1;
            Config.get().save();
        }
        return super.mouseReleased(event);
    }

    private boolean handleCardClick(int k, double mx, double my) {
        int i = filtered[k];
        ClientModule m = modules.get(i);
        int x = cardX(k);
        int y = cardY(k);
        if (!Ng.in(mx, my, x, y, CARD_W, CARD_H)) {
            return false;
        }
        if (m.quickable() && Ng.in(mx, my, x + FAV_X - 3, y + CARD_H - 19, 16, 16)) {
            m.toggleInQuick();
            return true;
        }
        openModal(i);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        try {
            if (modal >= 0 && awaitKey) {
                if (event.key() == GLFW_ESC) {
                    awaitKey = false;            // 취소 — 화면은 닫지 않는다
                } else if (event.key() == GLFW_DELETE || event.key() == GLFW_BACKSPACE) {
                    finishAssign(InputConstants.UNKNOWN);
                } else {
                    finishAssign(InputConstants.getKey(event));
                }
                return true;
            }
            if (modal >= 0) {
                if (event.key() == GLFW_ESC || KeyBindings.matchesSettings(event)) {
                    closeModal();   // ESC = 한 층만 닫기 (모달 → 목록)
                    return true;
                }
                return true;
            }
            if (KeyBindings.matchesSettings(event)) {
                onClose();
                return true;
            }
        } catch (Throwable ignored) {
            // 폴백: ESC 로 닫힘
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Config.get().save();
        McCompat.setScreen(Minecraft.getInstance(), null);
    }

    private static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }
}
