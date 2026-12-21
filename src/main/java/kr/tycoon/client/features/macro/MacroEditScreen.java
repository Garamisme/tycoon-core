package kr.tycoon.client.features.macro;

import kr.tycoon.client.I18n;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.KeyBindings;
import kr.tycoon.client.KeyMods;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * 단축어 하나 편집 — 이름 · 보낼 한 줄 · 지정 키.
 *
 * <p>키는 바닐라 {@code KeyMapping} 으로 등록하지 않는다. 단축어는 개수가 실행 중에 바뀌는데
 * {@code KeyMapping} 은 static 등록만 있고 <b>해제가 없어</b> 추가·삭제마다 찌꺼기가 남는다.
 * 대신 키 이름만 설정에 저장하고 H1에서 직접 맞춰 본다. 바닐라 조작 설정 목록에는 안 뜨는 대신
 * 겹치는 키는 아래 경고로 알려 준다.
 */
public final class MacroEditScreen extends CoreScreen {

    private static final int PANEL_W = 280;
    private static final int GLFW_ESCAPE = 256;
    private static final int GLFW_DELETE = 261;
    private static final int GLFW_BACKSPACE = 259;

    private final Screen parent;
    /** 편집할 항목 위치. -1 이면 새로 추가. */
    private final int index;

    private EditBox nameBox;
    private EditBox textBox;
    private Button keyButton;
    private String key;
    /** 조합키 비트. 단축어는 바닐라 매핑을 안 쓰므로 Ctrl·Shift·Alt 조합을 허용한다. */
    private int mods;
    private boolean awaitKey;
    private String conflict;

    private int left;
    private int titleY;
    private int nameLabelY;
    private int textLabelY;
    private int keyLabelY;
    private int hintY;

    public MacroEditScreen(Screen parent, int index) {
        super(Component.literal(index < 0 ? I18n.tr("단축어 추가") : I18n.tr("단축어 편집")));
        this.parent = parent;
        this.index = index;
        MacroConfig.Entry e = entry();
        this.key = e == null ? "" : e.key;
        this.mods = e == null ? 0 : e.mods;
    }

    private MacroConfig.Entry entry() {
        List<MacroConfig.Entry> list = MacroController.list();
        return index >= 0 && index < list.size() ? list.get(index) : null;
    }

    @Override
    protected void init() {
        left = this.width / 2 - PANEL_W / 2;
        int y = this.height / 2 - 90;
        titleY = y;
        y += 16;
        nameLabelY = y;
        y += 11;
        int nameY = y;
        y += 26;
        textLabelY = y;
        y += 11;
        int textY = y;
        y += 26;
        keyLabelY = y;
        y += 11;
        int keyY = y;
        y += 26;
        hintY = y;
        y += 16;
        int btnY = y;

        MacroConfig.Entry e = entry();
        nameBox = new EditBox(this.font, left, nameY, PANEL_W, 20, Component.literal(""));
        nameBox.setMaxLength(16);
        textBox = new EditBox(this.font, left, textY, PANEL_W, 20, Component.literal(""));
        textBox.setMaxLength(MacroController.MAX_LEN);
        if (e != null) {
            nameBox.setValue(e.name);
            textBox.setValue(e.text);
        }
        addRenderableWidget(nameBox);
        addRenderableWidget(textBox);
        setInitialFocus(textBox);

        keyButton = Button.builder(Component.literal(keyLabel()), b -> {
            awaitKey = true;
            setFocused(null);
            b.setMessage(Component.literal(I18n.tr("> 키를 누르세요 <")));
        }).bounds(left, keyY, PANEL_W, 20).build();
        addRenderableWidget(keyButton);

        int third = (PANEL_W - 16) / 3;
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("저장")), b -> save())
            .bounds(left, btnY, third, 20).build());
        Button del = Button.builder(Component.literal(I18n.tr("삭제")), b -> delete())
            .bounds(left + third + 8, btnY, third, 20).build();
        del.active = index >= 0;
        addRenderableWidget(del);
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("취소")), b -> onClose())
            .bounds(left + 2 * (third + 8), btnY, third, 20).build());

        conflict = conflictOf(key);
    }

    private String keyLabel() {
        InputConstants.Key k = MacroController.parse(key);
        return I18n.tr("키: ") + (k == null ? I18n.tr("미지정")
            : KeyMods.prefix(mods) + k.getDisplayName().getString());
    }

    /** 같은 키를 이미 쓰는 조작(바닐라 포함)의 이름. 없으면 null. */
    private String conflictOf(String saved) {
        InputConstants.Key k = MacroController.parse(saved);
        if (k == null) {
            return null;
        }
        List<MacroConfig.Entry> list = MacroController.list();
        for (int i = 0; i < list.size(); i++) {
            if (i != index && saved.equals(list.get(i).key)) {
                String n = list.get(i).name;
                return I18n.tr("단축어 ") + (n.isBlank() ? "#" + (i + 1) : n);
            }
        }
        return KeyBindings.conflictLabel("", k);
    }

    private void save() {
        String text = textBox.getValue();
        if (MacroController.normalize(text).isEmpty()) {
            return; // 보낼 내용이 없으면 저장하지 않는다(누르면 아무 일도 안 하는 항목 방지)
        }
        Config c = Config.get();
        MacroConfig.Entry e = entry();
        if (e == null) {
            if (c.macro.list.size() >= MacroController.MAX) {
                return;
            }
            e = new MacroConfig.Entry();
            c.macro.list.add(e);
        }
        e.name = nameBox.getValue().trim();
        e.text = text.trim();
        e.key = key;
        e.mods = mods;
        c.save();
        onClose();
    }

    private void delete() {
        if (index >= 0 && index < MacroController.list().size()) {
            MacroController.list().remove(index);
            Config.get().save();
        }
        onClose();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (awaitKey) {
            int k = event.key();
            if (KeyMods.isModifierKey(k)) {
                // 수식키만 눌린 상태 — 아직 확정하지 않고 조합 미리보기만 갱신한다.
                // (Ctrl 을 누르는 순간 Ctrl 로 지정돼 버리면 조합을 만들 수가 없다.)
                mods = KeyMods.ofKey(k);
                keyButton.setMessage(Component.literal("> " + KeyMods.prefix(mods) + "? <"));
                return true;
            }
            awaitKey = false;
            if (k == GLFW_DELETE || k == GLFW_BACKSPACE) {
                key = "";
                mods = 0;
            } else if (k != GLFW_ESCAPE) {
                key = McCompat.keyboardType().getOrCreate(k).getName();
                mods = KeyMods.normalize(event.modifiers());
            } else {
                mods = entry() == null ? 0 : entry().mods;   // 취소 — 원래 값 복구
            }
            conflict = conflictOf(key);
            keyButton.setMessage(Component.literal(keyLabel()));
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        g.text(f, title, this.width / 2 - f.width(title) / 2, titleY, 0xFFFFFFFF);
        g.text(f, I18n.tr("이름 (비우면 내용이 그대로 보입니다)"), left, nameLabelY, 0xFFAAAAAA, false);
        g.text(f, I18n.tr("보낼 한 줄 ( / 로 시작하면 명령 )"), left, textLabelY, 0xFFAAAAAA, false);
        g.text(f, I18n.tr("지정 키 (Ctrl·Shift·Alt 조합 가능 · Delete = 해제 · ESC = 취소)"),
            left, keyLabelY, 0xFFAAAAAA, false);
        if (conflict != null) {
            g.text(f, "⚠ " + I18n.tr("%s 와 겹칩니다", conflict), left, hintY, 0xFFFFAA33, false);
        } else {
            g.text(f, I18n.tr("인게임에서 키를 누르면 그 줄이 그대로 전송됩니다"), left, hintY, 0xFF666666, false);
        }
    }

    @Override
    public void onClose() {
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }
}
