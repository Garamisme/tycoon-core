package kr.tycoon.client.features.hud;

import kr.tycoon.client.I18n;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.joml.Matrix3x2fStack;

/**
 * 키입력 HUD — WASD·Space·웅크리기·달리기·좌우클릭(안에 CPS).
 *
 * <p>키 상태는 <b>바인딩 객체({@code Options.keyXxx.isDown()})에서 읽는다</b> — 키코드를 박아두면
 * ESDF·방향키로 재바인딩한 사람에게 전부 어긋난다. "달리기" 칸은 Ctrl 키가 아니라
 * <b>실제로 달리는 중인지</b>를 표시한다(토글 스프린트와 어긋나지 않게).
 */
final class KeystrokesWidget extends Widget {

    private static final int BOX = 16;
    private static final int GAP = 2;
    private static final int W = BOX * 3 + GAP * 2;   // 52
    private static final int BAR_H = 12;              // 스페이스·웅크리기·달리기 줄
    private static final int MOUSE_H = 20;            // 라벨 + CPS 두 줄
    private static final int MOUSE_W = (W - GAP) / 2;

    /** 한 줄(들)의 종류. 켜진 것만 위에서부터 쌓인다. */
    private enum Row { WASD, MOUSE, SPACE, SNEAK, SPRINT }

    @Override
    protected HudConfig.Elem cfg(HudConfig hud) {
        return hud.keystrokes;
    }

    private HudConfig.Keystrokes ks() {
        return Config.get().hud.keystrokes;
    }

    @Override
    public String label() {
        return I18n.tr("키입력");
    }

    @Override
    public String moduleId() {
        return "hud_keystrokes";
    }

    private List<Row> rows() {
        HudConfig.Keystrokes c = ks();
        List<Row> out = new ArrayList<>();
        if (c.wasd) {
            out.add(Row.WASD);
        }
        if (c.mouse) {
            out.add(Row.MOUSE);
        }
        if (c.space) {
            out.add(Row.SPACE);
        }
        if (c.sneak) {
            out.add(Row.SNEAK);
        }
        if (c.sprint) {
            out.add(Row.SPRINT);
        }
        return out;
    }

    private static int rowH(Row r) {
        return switch (r) {
            case WASD -> BOX * 2 + GAP;
            case MOUSE -> MOUSE_H;
            default -> BAR_H;
        };
    }

    @Override
    public int[] size(Font font) {
        List<Row> rows = rows();
        if (rows.isEmpty()) {
            return new int[] {0, 0};
        }
        int h = -GAP;
        for (Row r : rows) {
            h += rowH(r) + GAP;
        }
        float s = drawScale();
        return new int[] {Math.round(W * s), Math.round(h * s)};
    }

    /**
     * 화면(채팅·설정 등)이 열려 있으면 어떤 칸도 켜지 않는다 — 채팅 입력 중 글자가 점등으로 보이는 것을
     * 막는다. 바닐라 바인딩은 화면이 열리면 눌림이 풀리지만, 열리는 순간 남는 값까지 확실히 끈다.
     */
    private static boolean blocked(Minecraft mc) {
        return mc == null || mc.options == null || McCompat.screen(mc) != null || mc.player == null;
    }

    @Override
    public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        List<Row> rows = rows();
        if (rows.isEmpty()) {
            return;
        }
        boolean off = blocked(mc);
        Options o = mc == null ? null : mc.options;

        int[] size = size(font);
        HudUtil.background(graphics, cfg(), x, y, size[0], size[1]);

        Matrix3x2fStack pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        float s = drawScale();
        if (s != 1.0f) {
            pose.scale(s);
        }
        int cy = 0;
        for (Row r : rows) {
            switch (r) {
                case WASD -> {
                    key(graphics, font, BOX + GAP, cy, BOX, BOX, "W", !off && o.keyUp.isDown());
                    int y2 = cy + BOX + GAP;
                    key(graphics, font, 0, y2, BOX, BOX, "A", !off && o.keyLeft.isDown());
                    key(graphics, font, BOX + GAP, y2, BOX, BOX, "S", !off && o.keyDown.isDown());
                    key(graphics, font, (BOX + GAP) * 2, y2, BOX, BOX, "D", !off && o.keyRight.isDown());
                }
                case MOUSE -> {
                    mouse(graphics, font, 0, cy, "LMB", 0, !off && o.keyAttack.isDown());
                    mouse(graphics, font, MOUSE_W + GAP, cy, "RMB", 1, !off && o.keyUse.isDown());
                }
                case SPACE -> key(graphics, font, 0, cy, W, BAR_H, "SPACE", !off && o.keyJump.isDown());
                case SNEAK -> key(graphics, font, 0, cy, W, BAR_H, I18n.tr("웅크리기"), !off && o.keyShift.isDown());
                // 키 눌림이 아니라 "달리는 중" 상태 — 토글 스프린트에서도 표시가 맞는다.
                case SPRINT -> key(graphics, font, 0, cy, W, BAR_H, I18n.tr("달리기"),
                    !off && mc.player.isSprinting());
                default -> { }
            }
            cy += rowH(r) + GAP;
        }
        pose.popMatrix();
    }

    /** 마우스 칸: 위에 라벨, 아래에 CPS(끄면 라벨만 가운데). */
    private void mouse(GuiGraphicsExtractor g, Font font, int x, int y, String label,
                       int button, boolean pressed) {
        if (!ks().cps) {
            key(g, font, x, y, MOUSE_W, MOUSE_H, label, pressed);
            return;
        }
        box(g, x, y, MOUSE_W, MOUSE_H, pressed);
        int fg = fg(pressed);
        text(g, font, label, x, y + 2, MOUSE_W, fg);
        text(g, font, CpsCounter.cps(button) + " CPS", x, y + 11, MOUSE_W, fg);
    }

    private void key(GuiGraphicsExtractor g, Font font, int x, int y, int w, int h,
                     String label, boolean pressed) {
        box(g, x, y, w, h, pressed);
        text(g, font, label, x, y + (h - font.lineHeight) / 2 + 1, w, fg(pressed));
    }

    private void box(GuiGraphicsExtractor g, int x, int y, int w, int h, boolean pressed) {
        HudConfig.Keystrokes c = ks();
        int rgb = (pressed ? c.pressColor : c.bgColor) & 0xFFFFFF;
        HudUtil.roundedRect(g, x, y, w, h, (alpha() << 24) | rgb);
    }

    /** 눌린 칸은 배경색이 글자색이 된다(밝은 칸 위에 밝은 글자가 겹치지 않게). */
    private int fg(boolean pressed) {
        HudConfig.Keystrokes c = ks();
        return 0xFF000000 | ((pressed ? c.bgColor : c.textColor) & 0xFFFFFF);
    }

    private static void text(GuiGraphicsExtractor g, Font font, String s, int x, int y, int w, int argb) {
        g.text(font, s, x + (w - font.width(s)) / 2, y, argb);
    }
}
