package kr.dongleland.core.features.calc;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * 계산기 화면. EditBox(수식) + 4×5 키패드 + 키보드 직접 입력(포커스된 EditBox가 처리) +
 * Enter=계산 + 결과/오류 표시 + 결과 복사 + 최근 5건 히스토리(클릭 시 수식 복원).
 */
public final class CalcScreen extends Screen {

    private static final int GLFW_KEY_ENTER = 257;
    private static final int GLFW_KEY_KP_ENTER = 335;

    private static final String[][] KEYPAD = {
        {"7", "8", "9", "/"},
        {"4", "5", "6", "*"},
        {"1", "2", "3", "-"},
        {"0", ".", "(", "+"},
        {")", "%", "C", "="},
    };

    private final Screen parent;
    private EditBox input;
    private String currentExpr = "";
    private String resultText = "";
    private boolean resultError = false;
    private int panelLeft;
    private int resultY;

    public CalcScreen(Screen parent) {
        super(Component.literal("계산기"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int panelW = 200;
        int left = this.width / 2 - panelW / 2;
        int top = this.height / 2 - 70;
        panelLeft = left;

        input = new EditBox(this.font, left, top, panelW, 20, Component.literal("수식"));
        input.setMaxLength(256);
        input.setHint(Component.literal("예: 1.5M*3"));
        input.setResponder(s -> currentExpr = s);
        input.setValue(currentExpr);
        addRenderableWidget(input);
        setInitialFocus(input);

        int gap = 4;
        int cols = 4;
        int btnW = (panelW - gap * (cols - 1)) / cols;
        int btnH = 20;
        int gridTop = top + 26;
        for (int r = 0; r < KEYPAD.length; r++) {
            for (int c = 0; c < cols; c++) {
                String label = KEYPAD[r][c];
                int x = left + c * (btnW + gap);
                int y = gridTop + r * (btnH + gap);
                addRenderableWidget(Button.builder(Component.literal(label), b -> onKey(label))
                    .bounds(x, y, btnW, btnH).build());
            }
        }

        int belowGrid = gridTop + KEYPAD.length * (btnH + gap) + 4;
        resultY = belowGrid;

        addRenderableWidget(Button.builder(Component.literal("복사"), b -> copyResult())
            .bounds(left, belowGrid + 12, 60, 20).build());

        int hy = belowGrid + 38;
        for (CalcHistory.Entry e : CalcHistory.get().recent()) {
            String expr = e.expression();
            String label = trimToWidth(expr + " = " + e.result(), panelW);
            addRenderableWidget(Button.builder(Component.literal(label), b -> restore(expr))
                .bounds(left, hy, panelW, 16).build());
            hy += 18;
        }
    }

    private void onKey(String label) {
        switch (label) {
            case "C" -> {
                input.setValue("");
                resultText = "";
                resultError = false;
            }
            case "=" -> compute();
            default -> input.setValue(input.getValue() + label);
        }
    }

    private void compute() {
        String expr = input.getValue();
        CalcResult r = CalcEngine.evaluate(expr);
        if (r.ok) {
            resultText = format(r.value);
            resultError = false;
            CalcHistory.get().add(expr, resultText);
            rebuildWidgets(); // 히스토리 버튼 갱신 (currentExpr 로 입력 복원됨)
        } else {
            resultText = r.errorMessage;
            resultError = true;
        }
    }

    private void restore(String expr) {
        input.setValue(expr);
    }

    private void copyResult() {
        if (!resultText.isEmpty() && !resultError) {
            Minecraft.getInstance().keyboardHandler.setClipboard(resultText);
        }
    }

    private String format(BigDecimal value) {
        BigDecimal v = value.stripTrailingZeros();
        if (!Config.get().calc.thousandsSeparator) {
            return v.toPlainString();
        }
        return new DecimalFormat("#,##0.##############").format(v);
    }

    private String trimToWidth(String text, int maxWidth) {
        if (this.font.width(text) <= maxWidth - 8) {
            return text;
        }
        String s = text;
        while (s.length() > 1 && this.font.width(s + "…") > maxWidth - 8) {
            s = s.substring(0, s.length() - 1);
        }
        return s + "…";
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, this.height / 2 - 88, 0xFFFFFFFF);
        if (!resultText.isEmpty()) {
            int color = resultError ? 0xFFFF5555 : 0xFF55FF55;
            graphics.text(f, resultText, panelLeft + 66, resultY + 18, color);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == GLFW_KEY_ENTER || key == GLFW_KEY_KP_ENTER) {
            compute();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreen(parent);
    }
}
