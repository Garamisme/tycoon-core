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

        /** 세로형은 격자를 눕힌다(3열 × 9행). */
        private boolean vertical() {
            return !cfg().horizontal;
        }

        @Override
        public int[] size(Font font) {
            float s = drawScale();
            int cols = vertical() ? ROWS : COLS;
            int rows = vertical() ? COLS : ROWS;
            return new int[] {Math.round(cols * SLOT * s), Math.round(rows * SLOT * s)};
        }

        @Override
        public void draw(GuiGraphicsExtractor graphics, Font font, int x, int y) {
            Minecraft mc = Minecraft.getInstance();
            if (mc == null || mc.player == null) {
                return;
            }
            Inventory inv = mc.player.getInventory();
            int[] size = size(font);
            HudUtil.background(graphics, cfg(), x, y, size[0], size[1]);

            Matrix3x2fStack pose = graphics.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            float s = drawScale();
            if (s != 1.0f) {
                pose.scale(s);
            }
            boolean vert = vertical();
            for (int i = 0; i < COLS * ROWS; i++) {
                int col = vert ? i / COLS : i % COLS;
                int row = vert ? i % COLS : i / COLS;
                int cx = col * SLOT;
                int cy = row * SLOT;
                slotFrame(graphics, cx, cy);
                ItemStack stack = inv.getItem(FIRST + i);
                if (!stack.isEmpty()) {
                    graphics.item(stack, cx + 1, cy + 1);
                    graphics.itemDecorations(font, stack, cx + 1, cy + 1);
                }
            }
            pose.popMatrix();
        }

        /**
         * 바닐라 인벤토리 칸을 흑백·반투명으로 옮긴 것. 진짜 인벤토리 칸은 눌린 홈처럼 보이는데,
         * 그 느낌은 <b>위·왼쪽은 어둡게, 아래·오른쪽은 밝게</b> 1px 테두리를 두르는 데서 나온다.
         * 이게 있어야 칸 경계가 구분된다.
         */
        private void slotFrame(GuiGraphicsExtractor g, int cx, int cy) {
            int a = alpha();
            int inner = ((a / 3) << 24);                          // 칸 안쪽(검정)
            int shadow = ((Math.min(255, a * 2 / 3) << 24));      // 위·왼쪽 그림자
            int light = ((a / 4) << 24) | 0xFFFFFF;               // 아래·오른쪽 하이라이트
            g.fill(cx, cy, cx + SLOT, cy + SLOT, inner);
            g.fill(cx, cy, cx + SLOT, cy + 1, shadow);            // 위
            g.fill(cx, cy, cx + 1, cy + SLOT, shadow);            // 왼쪽
            g.fill(cx, cy + SLOT - 1, cx + SLOT, cy + SLOT, light);   // 아래
            g.fill(cx + SLOT - 1, cy, cx + SLOT, cy + SLOT, light);   // 오른쪽
        }
    }
}
