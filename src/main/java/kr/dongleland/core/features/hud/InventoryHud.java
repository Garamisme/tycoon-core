package kr.dongleland.core.features.hud;

import kr.dongleland.core.Config;
import kr.dongleland.core.KeyBindings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix3x2fStack;

/**
 * 인벤토리 묶음 — 27칸 격자 위젯 + 묶음 공통 규칙(홀드 키 모드, 빈 슬롯·화살 집계).
 *
 * <p>장비 내구도·도구 내구도·물약 효과·남은 슬롯은 각각 {@link InfoElement} 위젯이고, 27칸만
 * 아이템 격자라 여기서 그린다. 다섯 개 모두 <b>독립 위젯 인스턴스</b>라 배치는 따로,
 * 켜고 끄기와 홀드 키는 하나의 모듈에서 묶어 다룬다.
 */
public final class InventoryHud {

    private static final int SLOT = 18;
    private static final int COLS = 9;
    private static final int ROWS = 3;
    /** 핫바(0~8) 다음부터가 인벤토리 27칸. */
    private static final int FIRST = 9;

    private InventoryHud() {
    }

    /** 홀드 키 모드일 때, 지금은 감출 프레임인가. */
    public static boolean hidden() {
        return Config.get().hud.invHoldOnly && !KeyBindings.invHoldActive();
    }

    /** 인벤토리(핫바 포함 36칸) 중 빈 칸 수. */
    static int emptySlots(Inventory inv) {
        int n = 0;
        for (int i = 0; i < FIRST + COLS * ROWS; i++) {
            if (inv.getItem(i).isEmpty()) {
                n++;
            }
        }
        return n;
    }

    /** 소지 중인 화살 총합(일반·발광·효과 화살 전부). */
    static int arrows(Inventory inv) {
        int n = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() instanceof ArrowItem) {
                n += s.getCount();
            }
        }
        return n;
    }

    /** 인벤토리 27칸 격자. 아이템은 바닐라 렌더 경로({@code item} + {@code itemDecorations})로 그린다. */
    static final class Grid extends Widget {

        @Override
        protected Config.Hud.Elem cfg(Config.Hud hud) {
            return hud.inventory;
        }

        @Override
        public String label() {
            return "인벤토리 27칸";
        }

        @Override
        public String moduleId() {
            return "inventory";
        }

        @Override
        public boolean visibleNow() {
            return !hidden();
        }

        @Override
        public int[] size(Font font) {
            float s = drawScale();
            return new int[] {Math.round(COLS * SLOT * s), Math.round(ROWS * SLOT * s)};
        }

        @Override
        public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null) {
                return;
            }
            Inventory inv = mc.player.getInventory();
            int[] size = size(font);
            HudUtil.background(graphics, cfg(), x, y, size[0], size[1]);   // 뒤에 깔리는 검은 판

            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            float s = drawScale();
            if (s != 1.0f) {
                pose.scale(s);
            }
            gridLines(graphics);
            // 인벤토리 창과 같은 9열 × 3행 고정. 세로형은 실제 인벤토리와 모양이 달라 헷갈린다.
            for (int i = 0; i < COLS * ROWS; i++) {
                ItemStack stack = inv.getItem(FIRST + i);
                if (!stack.isEmpty()) {
                    int cx = (i % COLS) * SLOT;
                    int cy = (i / COLS) * SLOT;
                    graphics.item(stack, cx + 1, cy + 1);
                    graphics.itemDecorations(font, stack, cx + 1, cy + 1);
                }
            }
            pose.popMatrix();
        }

        /**
         * 검은 판 위에 칸 경계선만 얹는다. 칸마다 사각형을 따로 칠하면 판과 두 겹이 되어
         * 배경 투명도를 내려도 격자가 그대로 남는다 — 판과 선 모두 <b>배경</b> 투명도를 따른다.
         */
        private void gridLines(GuiGraphicsExtractor g) {
            int a = bgAlpha();
            if (a <= 0) {
                return;   // 배경을 끄면 선도 없다(아이템만 뜬다)
            }
            int line = ((a / 2) << 24) | 0xFFFFFF;
            int w = COLS * SLOT;
            int h = ROWS * SLOT;
            for (int c = 0; c <= COLS; c++) {
                int cx = Math.min(c * SLOT, w - 1);
                g.fill(cx, 0, cx + 1, h, line);
            }
            for (int r = 0; r <= ROWS; r++) {
                int cy = Math.min(r * SLOT, h - 1);
                g.fill(0, cy, w, cy + 1, line);
            }
        }
    }
}
