package kr.tycoon.client.features.whisper;

import kr.tycoon.client.I18n;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import kr.tycoon.client.features.whisper.WhisperStore.Conversation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 귓속말 화면 (SPEC_WHISPER §5, UI v2). 책 2장을 나란히: 왼쪽=대화 목록, 오른쪽=선택한 상대와의 대화.
 * 입력 컨트롤(새 귓속말·메시지·전송)은 책 아래 바깥에 둔다. 뒤로가기 버튼 + ESC = 뒤로(퀵메뉴로).
 */
public final class WhisperScreen extends CoreScreen {

    private static final int GAP = 6;
    private static final int MAX_ROWS = 7;
    private static final int ROW_H = 19;

    private static final int NAME_COLOR = 0xFF3F3222;
    private static final int PREVIEW_COLOR = 0xFF7A6A4D;
    private static final int TIME_COLOR = 0xFF9C8B69;
    private static final int BADGE_BG = 0xFFB8442C;
    private static final int BADGE_FG = 0xFFFCEBEB;
    private static final int INCOMING_COLOR = 0xFF3F3222;
    private static final int OUTGOING_COLOR = 0xFF185FA5;
    private static final int SYSTEM_COLOR = 0xFF9C8B69;
    private static final int SELECT_BG = 0x33B8442C;
    private static final int GLFW_KEY_ENTER = 257;
    private static final int GLFW_KEY_KP_ENTER = 335;

    private final Screen parent;
    private final List<Conversation> rows = new ArrayList<>();
    private String selectedKey;
    private EditBox newNick;
    private EditBox msgInput;
    private int scroll;

    // 레이아웃(‌init 에서 계산)
    private int leftX;
    private int rightX;
    private int bookY;
    private int rowsTop;
    private int logTop;
    private int logBottom;

    public WhisperScreen(Screen parent) {
        super(Component.literal(I18n.tr("귓속말")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int totalW = WhisperBook.W * 2 + GAP;
        leftX = this.width / 2 - totalW / 2;
        rightX = leftX + WhisperBook.W + GAP;

        int clusterTop = Math.max(2, (this.height - 240) / 2);
        int backY = clusterTop;
        bookY = clusterTop + 20;
        rowsTop = bookY + 24;
        logTop = bookY + 24;
        logBottom = bookY + 166; // 책 하단 여백 확보(넘침 방지)
        int barY = bookY + WhisperBook.H + 6;

        addRenderableWidget(Button.builder(Component.literal(I18n.tr("닫기")), b -> back())
            .bounds(leftX, backY, 70, 16).build());

        // 새 귓속말: 왼쪽 책(목록) 아래
        newNick = new EditBox(this.font, leftX, barY, WhisperBook.W, 16, Component.literal(I18n.tr("새 귓속말")));
        newNick.setMaxLength(32);
        newNick.setHint(Component.literal(I18n.tr("닉네임 입력 후 Enter")));
        addRenderableWidget(newNick);

        // 메시지 입력 + 전송: 오른쪽 책(대화) 아래
        int sendW = 44;
        msgInput = new EditBox(this.font, rightX, barY, WhisperBook.W - sendW - 4, 16, Component.literal(I18n.tr("메시지")));
        msgInput.setMaxLength(100);
        msgInput.setHint(Component.literal(I18n.tr("메시지 입력…")));
        addRenderableWidget(msgInput);

        addRenderableWidget(Button.builder(Component.literal(I18n.tr("전송")), b -> send())
            .bounds(rightX + WhisperBook.W - sendW, barY, sendW, 16).build());

        refreshRows();
        if (selectedKey != null) {
            WhisperService.setOpen(selectedKey);
        }
    }

    private void refreshRows() {
        rows.clear();
        List<Conversation> recent = WhisperService.store().recent();
        for (int i = 0; i < recent.size() && i < MAX_ROWS; i++) {
            rows.add(recent.get(i));
        }
    }

    private void back() {
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }

    private void select(String key) {
        selectedKey = key;
        scroll = 0;
        WhisperService.setOpen(key);
    }

    private void openNick() {
        String nick = newNick.getValue().strip();
        if (nick.isEmpty() || !WhisperService.sendable(nick)) {
            return; // 공백/특수문자 닉은 /w 오배송 위험 → 거부
        }
        String key = WhisperService.canonicalKey(nick);
        WhisperService.store().getOrCreate(key, key); // 목록에 즉시 노출
        newNick.setValue("");
        refreshRows();
        select(key);
        setFocused(msgInput);
    }

    private void send() {
        if (selectedKey == null) {
            return;
        }
        WhisperService.send(selectedKey, msgInput.getValue());
        msgInput.setValue("");
    }

    /** 병합으로 선택 방 키가 바뀌면(임시 한글 → 영어 정체 키) 따라간다. */
    private void followMerge() {
        if (selectedKey == null) {
            return;
        }
        String resolved = WhisperService.resolveKey(selectedKey);
        if (!resolved.equals(selectedKey) && WhisperService.store().get(resolved) != null) {
            selectedKey = resolved;
            WhisperService.setOpen(selectedKey);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        if (event.button() == 0) {
            int idx = rowAt(event.x(), event.y());
            if (idx >= 0) {
                select(rows.get(idx).key);
                setFocused(msgInput);
                return true;
            }
        }
        return super.mouseClicked(event, doubled);
    }

    private int rowAt(double mx, double my) {
        int left = leftX + WhisperBook.INSET_X;
        int right = left + WhisperBook.CONTENT_WIDTH;
        if (mx < left || mx > right) {
            return -1;
        }
        for (int i = 0; i < rows.size(); i++) {
            int y = rowsTop + i * ROW_H;
            if (my >= y && my < y + ROW_H) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY > 0) {
            scroll++;
        } else if (scrollY < 0) {
            scroll = Math.max(0, scroll - 1);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
            if (getFocused() == newNick) {
                openNick();
                return true;
            }
            if (getFocused() == msgInput) {
                send();
                return true;
            }
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        back();
    }

    @Override
    public void removed() {
        if (selectedKey != null) {
            WhisperService.clearOpen(selectedKey);
        }
        super.removed();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        WhisperBook.drawAt(graphics, leftX, bookY);
        WhisperBook.drawAt(graphics, rightX, bookY);
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);

        followMerge();
        refreshRows(); // 열려 있는 동안 수신분 반영
        if (selectedKey != null) {
            WhisperService.store().clearUnread(selectedKey);
        }

        Font f = this.font;
        renderList(graphics, f);
        renderChat(graphics, f);
    }

    private void renderList(GuiGraphicsExtractor graphics, Font f) {
        int left = leftX + WhisperBook.INSET_X;
        int right = left + WhisperBook.CONTENT_WIDTH;

        String title = I18n.tr("귓속말");
        graphics.text(f, title, leftX + WhisperBook.W / 2 - f.width(title) / 2, bookY + 12, NAME_COLOR, false);

        if (rows.isEmpty()) {
            String empty = I18n.tr("대화 없음");
            graphics.text(f, empty, leftX + WhisperBook.W / 2 - f.width(empty) / 2, rowsTop + 20, PREVIEW_COLOR, false);
            return;
        }

        for (int i = 0; i < rows.size(); i++) {
            Conversation c = rows.get(i);
            int y = rowsTop + i * ROW_H;
            if (c.key.equals(selectedKey)) {
                graphics.fill(left - 2, y - 2, right + 2, y + ROW_H - 3, SELECT_BG);
            }

            String name = WhisperBook.trimToWidth(f, c.displayName, WhisperBook.CONTENT_WIDTH - 22);
            graphics.text(f, name, left, y, NAME_COLOR, false);

            if (c.unread > 0) {
                String badge = String.valueOf(c.unread);
                int bw = f.width(badge) + 6;
                int bx = right - bw;
                graphics.fill(bx, y - 1, bx + bw, y + 9, BADGE_BG);
                graphics.text(f, badge, bx + 3, y, BADGE_FG, false);
            } else {
                WhisperMessage last = c.last();
                if (last != null) {
                    String time = WhisperBook.hhmm(last.timeMillis());
                    graphics.text(f, time, right - f.width(time), y, TIME_COLOR, false);
                }
            }

            WhisperMessage last = c.last();
            if (last != null) {
                String preview = WhisperBook.trimToWidth(f, last.text(), WhisperBook.CONTENT_WIDTH);
                graphics.text(f, preview, left, y + 9, PREVIEW_COLOR, false);
            }
        }
    }

    private void renderChat(GuiGraphicsExtractor graphics, Font f) {
        Conversation c = selectedKey != null ? WhisperService.store().get(selectedKey) : null;
        String header = c != null ? c.displayName : (selectedKey != null ? selectedKey : I18n.tr("대화 선택"));
        graphics.text(f, header, rightX + WhisperBook.W / 2 - f.width(header) / 2, bookY + 12, INCOMING_COLOR, false);

        if (selectedKey == null) {
            String hint = I18n.tr("왼쪽에서 대화를 선택하세요");
            hint = WhisperBook.trimToWidth(f, hint, WhisperBook.CONTENT_WIDTH);
            graphics.text(f, hint, rightX + WhisperBook.W / 2 - f.width(hint) / 2, logTop + 30, PREVIEW_COLOR, false);
            return;
        }

        List<Line> lines = c != null ? buildLines(f, c) : List.of();
        renderLog(graphics, f, lines);
    }

    private record Line(FormattedCharSequence seq, int width, int color, int align) {
        // align: 0=left, 1=right, 2=center
    }

    private List<Line> buildLines(Font f, Conversation c) {
        List<Line> out = new ArrayList<>();
        for (WhisperMessage m : c.messages) {
            int color;
            int align;
            String body;
            switch (m.direction()) {
                case INCOMING -> {
                    color = INCOMING_COLOR;
                    align = 0;
                    body = m.text() + "  " + WhisperBook.hhmm(m.timeMillis());
                }
                case OUTGOING -> {
                    color = OUTGOING_COLOR;
                    align = 1;
                    body = WhisperBook.hhmm(m.timeMillis()) + "  " + m.text();
                }
                default -> {
                    color = SYSTEM_COLOR;
                    align = 2;
                    body = m.text();
                }
            }
            for (FormattedCharSequence seq : f.split(Component.literal(body), WhisperBook.CONTENT_WIDTH)) {
                out.add(new Line(seq, f.width(seq), color, align));
            }
        }
        return out;
    }

    private void renderLog(GuiGraphicsExtractor graphics, Font f, List<Line> lines) {
        int left = rightX + WhisperBook.INSET_X;
        int right = left + WhisperBook.CONTENT_WIDTH;
        int lineH = f.lineHeight + 1;
        int visible = Math.max(1, (logBottom - logTop) / lineH);

        int maxScroll = Math.max(0, lines.size() - visible);
        if (scroll > maxScroll) {
            scroll = maxScroll;
        }

        int firstShown = Math.max(0, lines.size() - visible - scroll);
        int lastShown = Math.min(lines.size(), firstShown + visible);
        int y = logTop;
        for (int i = firstShown; i < lastShown; i++) {
            Line ln = lines.get(i);
            int x = switch (ln.align()) {
                case 1 -> right - ln.width();
                case 2 -> left + (WhisperBook.CONTENT_WIDTH - ln.width()) / 2;
                default -> left;
            };
            graphics.text(f, ln.seq(), x, y, ln.color(), false);
            y += lineH;
        }
    }
}
