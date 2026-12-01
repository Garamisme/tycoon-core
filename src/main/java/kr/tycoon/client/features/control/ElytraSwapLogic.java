package kr.tycoon.client.features.control;

/** {@link ElytraSwap} 의 계산만 따로 — 게임 클래스 없이 테스트하려고 분리했다. */
final class ElytraSwapLogic {

    /** InventoryMenu 칸 번호: 5~8 갑옷(흉갑은 6), 36~44 단축바. */
    private static final int CHEST_SLOT = 6;
    private static final int HOTBAR_START = 36;

    private ElytraSwapLogic() {
    }

    /** 방어력 → 방어 강도 → 인챈트 순으로 비교한다. */
    static double armorScore(double armor, double toughness, boolean enchanted) {
        return armor * 100 + toughness * 10 + (enchanted ? 1 : 0);
    }

    /** 인벤토리 번호(0~8 단축바, 9~35 위 칸) → 인벤토리 화면의 칸 번호. */
    static int menuSlot(int inventoryIndex) {
        return inventoryIndex < 9 ? HOTBAR_START + inventoryIndex : inventoryIndex;
    }

    /** 집기 → 흉갑 칸에 놓기 → (입던 게 커서로 왔으면) 빈 원래 칸에 놓기. */
    static int[] clicks(int from, boolean wearing) {
        return wearing ? new int[] {from, CHEST_SLOT, from} : new int[] {from, CHEST_SLOT};
    }
}
