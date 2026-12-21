package kr.tycoon.client.features.quickmenu;

import kr.tycoon.client.I18n;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.KeyBindings;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import kr.tycoon.client.features.calc.CalcScreen;
import kr.tycoon.client.features.camera.CameraScreen;
import kr.tycoon.client.features.timer.TimerScreen;
import kr.tycoon.client.features.whisper.WhisperScreen;
import kr.tycoon.client.features.whisper.WhisperService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * 퀵메뉴 (C 키). 표시 항목은 <b>RShift 클라이언트 허브의 퀵메뉴 토글</b>로 구성된다
 * (모듈이 활성 &amp;&amp; 퀵메뉴 멤버십일 때만 버튼 노출). 1~N 단축키, ESC/C 로 닫힘.
 */
public final class QuickMenuScreen extends CoreScreen {

    private static final int GLFW_KEY_1 = 49;
    /** 숫자키 1~9 로 고르므로 그 이상은 받지 않는다. */
    private static final int MAX_ENTRIES = 9;
    /** 한 줄에 4개까지, 넘으면 아래 줄로. */
    private static final int PER_ROW = 4;
    private static final int BTN_W = 90;
    private static final int BTN_H = 20;
    private static final int GAP = 8;

    private record Entry(String label, Runnable action, boolean isWhisper) {
    }

    private final List<Entry> entries = new ArrayList<>();
    private Button whisperBtn;
    /** 버튼 격자의 첫 줄 y — 제목·안내 문구가 줄 수에 따라 같이 움직인다. */
    private int gridTop;

    public QuickMenuScreen() {
        super(Component.literal(I18n.tr("즐겨찾기")));
    }

    // ponytail: 퀵메뉴 항목이 ModuleRegistry 와 따로 하드코딩돼 있다(퀵 가능 모듈 추가 시 2곳 수정).
    // 통합하려면 액션 의미 차이(프리뷰 카메라 = 여기선 설정 화면, 허브에선 포토 모드 토글)를 먼저 정해야 한다.
    private void buildEntries() {
        entries.clear();
        Minecraft mc = Minecraft.getInstance();
        Config.Modules m = Config.get().modules;
        if (m.quickCalc) {
            entries.add(new Entry(I18n.tr("계산기"), () -> McCompat.setScreen(mc, new CalcScreen(this)), false));
        }
        if (m.quickTimer) {
            entries.add(new Entry(I18n.tr("타이머"), () -> McCompat.setScreen(mc, new TimerScreen(this)), false));
        }
        if (m.quickWhisper) {
            entries.add(new Entry(I18n.tr("귓속말"), () -> McCompat.setScreen(mc, new WhisperScreen(this)), true));
        }
        if (m.quickCamera) {
            entries.add(new Entry(I18n.tr("프리뷰 카메라"), () -> McCompat.setScreen(mc, new CameraScreen(this)), false));
        }
        if (entries.size() > MAX_ENTRIES) {
            entries.subList(MAX_ENTRIES, entries.size()).clear();
        }
    }

    @Override
    protected void init() {
        buildEntries();
        whisperBtn = null;
        gridTop = this.height / 2 - BTN_H / 2;
        if (entries.isEmpty()) {
            return;
        }
        int n = entries.size();
        int rows = (n + PER_ROW - 1) / PER_ROW;
        gridTop = this.height / 2 - (rows * BTN_H + (rows - 1) * GAP) / 2;

        for (int i = 0; i < n; i++) {
            Entry e = entries.get(i);
            int row = i / PER_ROW;
            int col = i % PER_ROW;
            // 마지막 줄이 덜 찼으면 그 줄만 가운데로 — 왼쪽에 몰려 보이지 않게.
            int inRow = Math.min(PER_ROW, n - row * PER_ROW);
            int left = this.width / 2 - (inRow * BTN_W + (inRow - 1) * GAP) / 2;
            Button b = Button.builder(Component.literal(e.label()), btn -> e.action().run())
                .bounds(left + col * (BTN_W + GAP), gridTop + row * (BTN_H + GAP), BTN_W, BTN_H)
                .build();
            addRenderableWidget(b);
            if (e.isWhisper()) {
                whisperBtn = b;
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font font = this.font;

        String title = getTitle().getString();
        graphics.text(font, title, this.width / 2 - font.width(title) / 2, gridTop - 24, 0xFFFFFFFF);

        if (entries.isEmpty()) {
            String hint = I18n.tr("즐겨찾기 항목이 없습니다 — RShift 클라이언트 허브에서 추가하세요");
            graphics.text(font, hint, this.width / 2 - font.width(hint) / 2, gridTop + 6, 0xFFB0B0B0);
            return;
        }

        // 귓속말 안읽음 뱃지 (귓속말 버튼 우상단)
        int unread = WhisperService.store().totalUnread();
        if (unread > 0 && whisperBtn != null) {
            String num = String.valueOf(unread);
            int bw = font.width(num) + 6;
            int bx = whisperBtn.getX() + whisperBtn.getWidth() - bw - 2;
            int by = whisperBtn.getY() - 4;
            graphics.fill(bx, by, bx + bw, by + 11, 0xFFB8442C);
            graphics.text(font, num, bx + 3, by + 2, 0xFFFCEBEB, false);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        try {
            if (KeyBindings.matchesQuickmenu(event)) {
                onClose();
                return true;
            }
        } catch (Throwable ignored) {
            // 폴백: 바닐라 키 처리로.
        }
        int idx = key - GLFW_KEY_1;
        if (idx >= 0 && idx < entries.size()) {
            entries.get(idx).action().run();
            return true;
        }
        return super.keyPressed(event);
    }
}
