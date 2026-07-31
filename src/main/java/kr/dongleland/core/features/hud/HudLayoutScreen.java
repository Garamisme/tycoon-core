package kr.dongleland.core.features.hud;

import java.util.List;
import kr.dongleland.core.Config;
import kr.dongleland.core.features.CoreScreen;
import kr.dongleland.core.features.settings.ModuleSettingsScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * HUD 배치 — 위젯을 드래그해 위치·크기를 정한다. 실제 HUD는 이 화면에서 억제된다.
 *
 * <p>꺼진 위젯도 <b>고스트</b>로 보여 그 자리에서 켤 수 있고, 드래그는 9앵커(모서리 4·변 4·중앙)에
 * 흡착한다. 우클릭 = 해당 모듈 설정, R 두 번 = 기본 배치 리셋, ESC = 저장 후 종료.
 */
public final class HudLayoutScreen extends CoreScreen {

    private static final int PAD = 3;
    private static final int HANDLE = 4;     // 모서리 리사이즈 핸들 반지름(px)
    private static final int GLFW_KEY_R = 82;
    private static final long CONFIRM_MS = 3000;

    private final Screen parent;
    private final List<HudTarget> targets = Widgets.all();
    private HudTarget dragging;
    private double dragOffX;
    private double dragOffY;

    private HudTarget resizing;
    private double resFixedX;      // 고정(반대) 모서리 픽셀
    private double resFixedY;
    private int resSignX;          // 고정 모서리가 오른쪽(1)/왼쪽(0)
    private int resSignY;          // 고정 모서리가 아래(1)/위(0)
    private double resStartScale;
    private double resStartDist;

    private long resetConfirmUntil;

    public HudLayoutScreen(Screen parent) {
        super(Component.literal("HUD 배치"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.literal("변경 완료"), b -> onClose())
            .bounds(this.width / 2 - 50, this.height / 2 + 20, 100, 20).build());
    }

    /** [x, y, w, h]. 꺼진 위젯(고스트)은 이름이 들어갈 최소 크기를 보장한다. */
    private int[] bounds(HudTarget t) {
        int[] size = t.size(this.font);
        int w = size[0];
        int h = size[1];
        if (!t.enabled()) {
            w = Math.max(w, this.font.width(t.label()) + 8);
            h = Math.max(h, this.font.lineHeight + 2);
        }
        return new int[] {
            HudUtil.anchorX(this.width, w, t.x()),
            HudUtil.anchorY(this.height, h, t.y()),
            w, h
        };
    }

    private boolean hit(int[] b, double mx, double my) {
        return mx >= b[0] - PAD && mx <= b[0] + b[2] + PAD
            && my >= b[1] - PAD && my <= b[1] + b[3] + PAD;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        // 우클릭 = 그 위젯을 담당하는 모듈 설정 열기.
        if (event.button() == 1) {
            for (HudTarget t : targets) {
                if (hit(bounds(t), event.x(), event.y())) {
                    Config.get().save();
                    Minecraft.getInstance().setScreen(new ModuleSettingsScreen(t.moduleId()));
                    return true;
                }
            }
        }
        if (event.button() == 0) {
            // 1순위: 네 모서리 핸들 → 리사이즈. (본체 드래그보다 먼저 검사)
            for (HudTarget t : targets) {
                if (t.enabled() && startResizeIfCorner(t, event.x(), event.y())) {
                    return true;
                }
            }
            // 2순위: 본체 → 이동.
            for (HudTarget t : targets) {
                if (t.enabled() && hit(bounds(t), event.x(), event.y())) {
                    int[] b = bounds(t);
                    dragging = t;
                    dragOffX = event.x() - b[0];
                    dragOffY = event.y() - b[1];
                    return true;
                }
            }
            // 3순위: 고스트(꺼진 위젯) → 그 자리에서 켜기.
            for (HudTarget t : targets) {
                if (!t.enabled() && hit(bounds(t), event.x(), event.y())) {
                    t.setEnabled(true);
                    Config.get().save();
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** 클릭이 t의 네 모서리 중 하나에 닿으면 리사이즈를 시작한다(반대 모서리 고정). */
    private boolean startResizeIfCorner(HudTarget t, double mx, double my) {
        int[] b = bounds(t);
        // 모서리 index: 0=TL,1=TR,2=BL,3=BR. 좌표는 [x, y].
        int[][] corner = {
            {b[0], b[1]}, {b[0] + b[2], b[1]}, {b[0], b[1] + b[3]}, {b[0] + b[2], b[1] + b[3]}
        };
        for (int i = 0; i < 4; i++) {
            if (mx >= corner[i][0] - HANDLE && mx <= corner[i][0] + HANDLE
                && my >= corner[i][1] - HANDLE && my <= corner[i][1] + HANDLE) {
                int[] fixed = corner[3 - i]; // 대각 반대 모서리 = 고정점
                resizing = t;
                resFixedX = fixed[0];
                resFixedY = fixed[1];
                resSignX = fixed[0] == b[0] + b[2] ? 1 : 0; // 고정점이 오른쪽이면 topLeft = fixed - w
                resSignY = fixed[1] == b[1] + b[3] ? 1 : 0; // 고정점이 아래면   topLeft = fixed - h
                resStartScale = t.scale();
                resStartDist = Math.max(HANDLE, Math.hypot(mx - resFixedX, my - resFixedY));
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (resizing != null) {
            // 고정 모서리로부터의 거리 비율로 균등 스케일(가로세로 비율 유지).
            double dist = Math.hypot(event.x() - resFixedX, event.y() - resFixedY);
            resizing.setScale(HudUtil.clampScale(resStartScale * dist / resStartDist));
            // 스케일이 바뀌면 크기가 달라지므로, 고정 모서리가 제자리에 남도록 위치를 재계산.
            int[] s = resizing.size(this.font);
            double topLeftX = resFixedX - resSignX * s[0];
            double topLeftY = resFixedY - resSignY * s[1];
            resizing.setPos(
                HudUtil.clamp01((topLeftX - HudUtil.MARGIN) / Math.max(1, HudUtil.span(this.width, s[0]))),
                HudUtil.clamp01((topLeftY - HudUtil.MARGIN) / Math.max(1, HudUtil.span(this.height, s[1]))));
            return true;
        }
        if (dragging != null) {
            int[] b = bounds(dragging);
            int spanX = Math.max(1, HudUtil.span(this.width, b[2]));
            int spanY = Math.max(1, HudUtil.span(this.height, b[3]));
            dragging.setPos(
                HudUtil.snapToAnchor((event.x() - dragOffX - HudUtil.MARGIN) / spanX, spanX),
                HudUtil.snapToAnchor((event.y() - dragOffY - HudUtil.MARGIN) / spanY, spanY));
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (resizing != null) {
            resizing = null;
            Config.get().save();
            return true;
        }
        if (dragging != null) {
            dragging = null;
            Config.get().save();
            return true;
        }
        return super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == GLFW_KEY_R) {
            long now = System.currentTimeMillis();
            if (now < resetConfirmUntil) {
                for (HudTarget t : targets) {
                    t.resetLayout();
                }
                Config.get().save();
                resetConfirmUntil = 0;
            } else {
                resetConfirmUntil = now + CONFIRM_MS;   // 확인 1회
            }
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        Font f = this.font;

        for (HudTarget t : targets) {
            int[] b = bounds(t);
            if (t.enabled()) {
                graphics.fill(b[0] - PAD, b[1] - PAD, b[0] + b[2] + PAD, b[1] + b[3] + PAD, 0x33FFFFFF);
                t.draw(graphics, f, b[0], b[1]);
                drawHandles(graphics, b, t == resizing);
            } else {
                // 고스트: 꺼져 있는 위젯도 자리를 보여주고, 클릭하면 그 자리에서 켜진다.
                graphics.fill(b[0] - PAD, b[1] - PAD, b[0] + b[2] + PAD, b[1] + b[3] + PAD, 0x18FFFFFF);
                graphics.text(f, "+ " + t.label(), b[0], b[1], 0x66FFFFFF);
            }
        }

        String hint;
        if (resizing != null) {
            hint = "크기 " + Math.round(resizing.scale() * 100.0) + "%";
        } else if (System.currentTimeMillis() < resetConfirmUntil) {
            hint = "R 을 한 번 더 누르면 기본 배치로 되돌립니다";
        } else {
            hint = "드래그=위치(앵커 흡착) · 모서리=크기 · 우클릭=설정 · R=기본 배치 · ESC=완료";
        }
        graphics.text(f, hint, this.width / 2 - f.width(hint) / 2, this.height / 2 - 10, 0xFFFFFFFF);
    }

    /** 박스 네 모서리에 리사이즈 핸들(작은 사각형)을 그린다. active면 강조. */
    private void drawHandles(GuiGraphicsExtractor g, int[] b, boolean active) {
        int col = active ? 0xFFFFFFFF : 0xAAFFFFFF;
        int[][] corner = {
            {b[0], b[1]}, {b[0] + b[2], b[1]}, {b[0], b[1] + b[3]}, {b[0] + b[2], b[1] + b[3]}
        };
        for (int[] c : corner) {
            g.fill(c[0] - HANDLE, c[1] - HANDLE, c[0] + HANDLE, c[1] + HANDLE, col);
        }
    }

    @Override
    public void onClose() {
        Config.get().save();
        Minecraft.getInstance().setScreen(parent);
    }
}
