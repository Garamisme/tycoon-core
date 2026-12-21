package kr.tycoon.client.features.hud;

import kr.tycoon.client.I18n;
import kr.tycoon.client.Config;
import kr.tycoon.client.KeyBindings;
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

    /**
     * 인벤토리(핫바 포함 36칸) 중 빈 칸 수. 칸 수를 상수로 믿지 않고 실제 크기와 견줘 자른다 —
     * 모드가 인벤토리를 줄이는 서버/환경에서 IndexOutOfBounds 로 죽지 않게.
     */
    static int emptySlots(Inventory inv) {
        int limit = Math.min(FIRST + COLS * ROWS, inv.getContainerSize());
        int n = 0;
        for (int i = 0; i < limit; i++) {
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
        protected HudConfig.Elem cfg(HudConfig hud) {
            return hud.inventory;
        }

        @Override
        public String label() {
            return I18n.tr("인벤토리 27칸");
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
            // 인벤토리 창과 같은 9열 × 3행 고정. 세로형은 실제 인벤토리와 모양이 달라 헷갈린다.
            for (int i = 0; i < COLS * ROWS; i++) {
                slotBevel(graphics, (i % COLS) * SLOT, (i / COLS) * SLOT);
            }
            // 칸 수를 상수로 믿지 않는다 — 인벤토리가 더 작은 환경에서 IndexOutOfBounds 로 죽지 않게.
            int limit = Math.min(COLS * ROWS, Math.max(0, inv.getContainerSize() - FIRST));
            for (int i = 0; i < limit; i++) {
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
         * 바닐라 인벤토리 칸의 눌린 홈 느낌 — <b>위·왼쪽은 어둡게, 아래·오른쪽은 밝게</b> 1px.
         * 이 두 방향의 대비가 마인크래프트 인벤창처럼 보이게 하는 전부다.
         *
         * <p>칸 안쪽은 칠하지 않는다. 뒤에 깔린 판이 이미 어둡고, 또 칠하면 두 겹이 되어
         * 배경 투명도를 내려도 격자만 남는다. 선도 판과 같은 <b>배경</b> 알파를 쓴다.
         */
        private void slotBevel(GuiGraphicsExtractor g, int cx, int cy) {
            int a = bgAlpha();
            if (a <= 0) {
                return;   // 배경을 끄면 칸 선도 없다(아이템만 뜬다)
            }
            int shadow = (Math.min(255, a + 40) << 24);            // 위·왼쪽
            int light = ((a * 2 / 3) << 24) | 0xFFFFFF;            // 아래·오른쪽
            g.fill(cx, cy, cx + SLOT, cy + 1, shadow);
            g.fill(cx, cy, cx + 1, cy + SLOT, shadow);
            g.fill(cx, cy + SLOT - 1, cx + SLOT, cy + SLOT, light);
            g.fill(cx + SLOT - 1, cy, cx + SLOT, cy + SLOT, light);
        }
    }
}
