package kr.dongleland.core.features.hud;

import kr.dongleland.core.Config;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * 손에 든 아이템의 <b>인벤토리 전체 합계</b>. 바닐라가 이미 스택 수를 그려주므로 합계여야 의미가 있다.
 *
 * <p>집계는 H2(틱, 20Hz)에서만 한다 — 렌더는 캐시된 숫자를 읽기만 한다(매 프레임 인벤토리 순회 금지).
 */
public final class HeldCountTracker {

    /** 증감 표시 유지 시간. */
    private static final long DELTA_NANOS = 1_500_000_000L;

    private static Item item;
    private static int total;
    private static int delta;
    private static long deltaAt;

    private HeldCountTracker() {
    }

    /** H2에서 매 틱. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            item = null;
            total = 0;
            return;
        }
        ItemStack held = mc.player.getInventory().getSelectedItem();
        if (held == null || held.isEmpty()) {
            item = null;
            total = 0;
            return;
        }
        Item now = held.getItem();
        int sum = count(mc.player.getInventory(), now);
        if (now != item) {
            // 아이템이 바뀐 것은 증감이 아니다(다른 물건의 개수).
            item = now;
            delta = 0;
        } else if (sum != total) {
            delta = sum - total;
            deltaAt = System.nanoTime();
        }
        total = sum;
    }

    private static int count(Inventory inv, Item want) {
        int sum = 0;
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack s = inv.getItem(i);
            if (!s.isEmpty() && s.getItem() == want) {
                sum += s.getCount();
            }
        }
        return sum;
    }

    /** 손에 든 아이템이 있는가(없으면 위젯을 숨긴다). */
    public static boolean hasItem() {
        return item != null;
    }

    public static int total() {
        return total;
    }

    /** 지금 표시할 증감(없으면 0). */
    public static int recentDelta() {
        if (delta == 0 || !Config.get().hud.heldCount.showDelta) {
            return 0;
        }
        return System.nanoTime() - deltaAt < DELTA_NANOS ? delta : 0;
    }
}
