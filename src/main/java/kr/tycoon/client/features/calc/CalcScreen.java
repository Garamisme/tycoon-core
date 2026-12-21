package kr.tycoon.client.features.calc;

import kr.tycoon.client.I18n;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.CoreScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * 계산기 화면. EditBox(수식) + 4×5 키패드 + 키보드 직접 입력. Enter/= 로 계산하면
 * <b>수식 자리가 결과값으로 대체</b>된다. 잘못된 수식은 아래 빨간 오류 텍스트로 표시.
 */
public final class CalcScreen extends CoreScreen {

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
    private String errorText = "";
    private int inputTop;

    public CalcScreen(Screen parent) {
        super(Component.literal(I18n.tr("계산기")));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int panelW = 200;
        int left = this.width / 2 - panelW / 2;
        int top = this.height / 2 - 60;
        inputTop = top;

        input = new EditBox(this.font, left, top, panelW, 20, Component.literal(I18n.tr("수식")));
        input.setMaxLength(256);
        input.setHint(Component.literal(I18n.tr("예: 1.5M*3")));
        input.setResponder(s -> {
            currentExpr = s;
            errorText = "";
        });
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

        int closeY = gridTop + KEYPAD.length * (btnH + gap);
        addRenderableWidget(Button.builder(Component.literal(I18n.tr("닫기")), b -> onClose())
            .bounds(left, closeY, panelW, btnH).build());
    }

    private void onKey(String label) {
        switch (label) {
            case "C" -> {
                input.setValue("");
                errorText = "";
            }
            case "=" -> compute();
            default -> input.setValue(input.getValue() + label);
        }
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        boolean handled = super.mouseReleased(event);
        // 컨테이너가 클릭된 버튼으로 옮긴 포커스를 여기서(모든 처리 후) 입력창으로 되돌린다.
        // → 키패드 클릭 후에도 재클릭 없이 키보드 입력이 계속된다.
        setFocused(input);
        return handled;
    }

    private void compute() {
        CalcResult r = CalcEngine.evaluate(input.getValue());
        if (r.ok) {
            input.setValue(format(r.value)); // 수식 자리를 결과값으로 대체
            errorText = "";
        } else {
            errorText = r.errorMessage;
        }
    }

    private String format(BigDecimal value) {
        BigDecimal v = value.stripTrailingZeros();
        if (!Config.get().calc.thousandsSeparator) {
            return v.toPlainString();
        }
        return new DecimalFormat("#,##0.##############").format(v);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;
        String title = getTitle().getString();
        graphics.text(f, title, this.width / 2 - f.width(title) / 2, this.height / 2 - 88, 0xFFFFFFFF);
        if (!errorText.isEmpty()) {
            // 계산기 창 안(입력창 바로 위, 중앙)에 오류 표시
            graphics.text(f, errorText, this.width / 2 - f.width(errorText) / 2, inputTop - 14, 0xFFFF5555);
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
        McCompat.setScreen(Minecraft.getInstance(), parent);
    }
}
