package kr.tycoon.client.features.visual;

import kr.tycoon.client.I18n;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.CriterionProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/**
 * 발전과제 하나의 조건 목록. 남은 조건 → 완료 순, 이름을 여러 열로 깔고 휠로 스크롤한다.
 * ESC·뒤로 → 새 발전과제 화면으로 돌아간다({@link AdvancementDetails#back} — 같은 객체로 돌아가면 탭이 안 눌린다).
 */
public final class AdvancementDetailScreen extends CoreScreen {

    private static final int ROW_H = 11;
    private static final int COL_GAP = 12;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        .withZone(ZoneId.systemDefault());

    /** 목록 한 줄: 머리줄(header) 이거나 이름 칸들(cells). */
    private record Row(Component header, List<Component> cells) {
    }

    private final Screen parent;
    private final DisplayInfo display;
    private final List<Component> left = new ArrayList<>();
    private final List<Component> done = new ArrayList<>();
    private final Instant achievedAt;
    private final List<Row> rows = new ArrayList<>();
    private List<FormattedCharSequence> descLines = List.of();
    private int panelLeft;
    private int panelWidth;
    private int colWidth;
    private int listTop;
    private int listBottom;
    private int scroll;

    AdvancementDetailScreen(Screen parent, DisplayInfo display, AdvancementProgress progress) {
        super(kr.tycoon.client.McCompat.advancementTitle(display));
        this.parent = parent;
        this.display = display;
        progress.getRemainingCriteria().forEach(k ->
            left.add(AdvancementDetails.displayName(k).copy().withStyle(ChatFormatting.WHITE)));
        Instant last = null;
        for (String k : progress.getCompletedCriteria()) {
            done.add(Component.literal("✔ ").append(AdvancementDetails.displayName(k))
                .withStyle(ChatFormatting.DARK_GRAY));
            CriterionProgress c = progress.getCriterion(k);
            Instant t = c == null ? null : c.getObtained();
            if (t != null && (last == null || t.isAfter(last))) {
                last = t;
            }
        }
        this.achievedAt = left.isEmpty() ? last : null;
    }

    @Override
    protected void init() {
        Font f = this.font;
        panelWidth = Math.min(this.width - 40, 440);
        panelLeft = (this.width - panelWidth) / 2;
        descLines = f.split(kr.tycoon.client.McCompat.advancementDescription(display), panelWidth);
        listTop = 20 + 14 + descLines.size() * 10 + 6 + 14;
        listBottom = this.height - 34;

        int widest = 0;
        for (Component c : left) {
            widest = Math.max(widest, f.width(c));
        }
        for (Component c : done) {
            widest = Math.max(widest, f.width(c));
        }
        colWidth = Math.min(panelWidth, widest + COL_GAP);
        int cols = Math.max(1, panelWidth / colWidth);
        rows.clear();
        addSection(Component.literal(I18n.tr("남은 조건 (%d)", left.size())).withStyle(ChatFormatting.YELLOW), left, cols);
        addSection(Component.literal(I18n.tr("완료 (%d)", done.size())).withStyle(ChatFormatting.GREEN), done, cols);
        scroll = Math.min(scroll, maxScroll());

        addRenderableWidget(Button.builder(Component.literal(I18n.tr("뒤로")), b -> onClose())
            .bounds(this.width / 2 - 50, this.height - 26, 100, 20).build());
    }

    private void addSection(Component header, List<Component> names, int cols) {
        if (names.isEmpty()) {
            return;
        }
        if (!rows.isEmpty()) {
            rows.add(new Row(null, List.of())); // 섹션 사이 빈 줄
        }
        rows.add(new Row(header, List.of()));
        for (int i = 0; i < names.size(); i += cols) {
            rows.add(new Row(null, names.subList(i, Math.min(names.size(), i + cols))));
        }
    }

    private int visibleRows() {
        return Math.max(1, (listBottom - listTop) / ROW_H);
    }

    private int maxScroll() {
        return Math.max(0, rows.size() - visibleRows());
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.signum(scrollY) * 3));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        Font f = this.font;
        int y = 20;
        g.centeredText(f, getTitle().copy().withStyle(ChatFormatting.GOLD), this.width / 2, y, 0xFFFFFFFF);
        y += 14;
        for (FormattedCharSequence line : descLines) {
            g.text(f, line, panelLeft, y, 0xFFAAAAAA);
            y += 10;
        }
        y += 6;
        String status = I18n.tr("조건 ") + done.size() + " / " + (done.size() + left.size())
            + (achievedAt != null ? I18n.tr("   달성: ") + DATE.format(achievedAt) : "");
        g.text(f, status, panelLeft, y, 0xFFFFFFFF);

        int visible = visibleRows();
        for (int i = 0; i < visible && scroll + i < rows.size(); i++) {
            Row r = rows.get(scroll + i);
            int ry = listTop + i * ROW_H;
            if (r.header() != null) {
                g.text(f, r.header(), panelLeft, ry, 0xFFFFFFFF);
            }
            for (int c = 0; c < r.cells().size(); c++) {
                g.text(f, r.cells().get(c), panelLeft + c * colWidth, ry, 0xFFFFFFFF);
            }
        }
        if (maxScroll() > 0) { // 스크롤바
            int trackH = listBottom - listTop;
            int barH = Math.max(10, trackH * visible / rows.size());
            int barY = listTop + (trackH - barH) * scroll / maxScroll();
            int x = panelLeft + panelWidth + 6;
            g.fill(x, listTop, x + 2, listBottom, 0x40FFFFFF);
            g.fill(x, barY, x + 2, barY + barH, 0xC0FFFFFF);
        }
    }

    @Override
    public void onClose() {
        AdvancementDetails.back(parent);
    }
}
