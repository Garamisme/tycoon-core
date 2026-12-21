package kr.tycoon.client.features.emote;

import kr.tycoon.client.I18n;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.KeyBindings;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * 이모트 휠(B). 런처 치장탭에서 휠에 넣은 이모트를 보여 준다 — 휠이 비어 있으면 가진 이모트로 대신 채운다.
 * 클릭 또는 숫자키 1~8 로 재생, B/ESC 로 닫힘. 퀵메뉴와 같은 배치(한 줄 4개).
 */
public final class EmoteWheelScreen extends CoreScreen {

    private static final int GLFW_KEY_1 = 49;
    private static final int SLOTS = 8;
    private static final int PER_ROW = 4;
    private static final int BTN_W = 90;
    private static final int BTN_H = 20;
    private static final int GAP = 8;

    private final List<EmoteCatalog.Entry> entries = new ArrayList<>();
    private int gridTop;
    private int builtVersion = -1;
    private int builtCatalog = -1;

    public EmoteWheelScreen() {
        super(Component.literal(I18n.tr("이모트")));
        EmoteNet.refreshLoadout();
    }

    private void buildEntries() {
        entries.clear();
        List<String> ids = EmoteNet.wheel().isEmpty() ? EmoteNet.owned() : EmoteNet.wheel();
        for (String id : ids) {
            EmoteCatalog.Entry e = EmoteCatalog.get(id);
            if (e != null && entries.size() < SLOTS) {
                entries.add(e);
            }
        }
        builtVersion = EmoteNet.loadoutVersion();
        builtCatalog = EmoteCatalog.all().size();
    }

    @Override
    protected void init() {
        buildEntries();
        int n = entries.size();
        int rows = Math.max(1, (n + PER_ROW - 1) / PER_ROW);
        gridTop = this.height / 2 - (rows * BTN_H + (rows - 1) * GAP) / 2;
        for (int i = 0; i < n; i++) {
            EmoteCatalog.Entry e = entries.get(i);
            int row = i / PER_ROW;
            int col = i % PER_ROW;
            int inRow = Math.min(PER_ROW, n - row * PER_ROW);
            int left = this.width / 2 - (inRow * BTN_W + (inRow - 1) * GAP) / 2;
            addRenderableWidget(Button.builder(Component.literal((i + 1) + ". " + e.name()), b -> play(e))
                .bounds(left + col * (BTN_W + GAP), gridTop + row * (BTN_H + GAP), BTN_W, BTN_H)
                .build());
        }
    }

    private void play(EmoteCatalog.Entry e) {
        Minecraft mc = Minecraft.getInstance();
        onClose();                      // 화면을 먼저 닫아야 3인칭 전환·이동 감지가 바로 먹는다
        EmoteController.playLocal(mc, e);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        // 휠·카탈로그가 백그라운드로 도착하면 그때 버튼을 다시 만든다.
        if (builtVersion != EmoteNet.loadoutVersion() || builtCatalog != EmoteCatalog.all().size()) {
            rebuildWidgets();
        }
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font font = this.font;
        String title = getTitle().getString();
        graphics.text(font, title, this.width / 2 - font.width(title) / 2, gridTop - 24, 0xFFFFFFFF);

        if (entries.isEmpty()) {
            String hint = EmoteNet.loadoutLoading() || EmoteCatalog.all().isEmpty()
                ? I18n.tr("불러오는 중…")
                : I18n.tr("가진 이모트가 없어요 — 런처 치장탭에서 받아 주세요");
            graphics.text(font, hint, this.width / 2 - font.width(hint) / 2, gridTop + 6, 0xFFB0B0B0);
        }
        if (!Config.get().modules.emoteShare) {
            String off = I18n.tr("이모트 공유가 꺼져 있어 나만 보여요 — RShift 허브에서 켤 수 있어요");
            graphics.text(font, off, this.width / 2 - font.width(off) / 2, this.height - 40, 0xFF909090);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (KeyBindings.matchesEmote(event)) {
            onClose();
            return true;
        }
        int idx = event.key() - GLFW_KEY_1;
        if (idx >= 0 && idx < entries.size()) {
            play(entries.get(idx));
            return true;
        }
        return super.keyPressed(event);
    }
}
