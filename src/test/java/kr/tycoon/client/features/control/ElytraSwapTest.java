package kr.tycoon.client.features.control;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class ElytraSwapTest {

    @Test
    void inventoryIndexMapsToMenuSlot() {
        assertEquals(36, ElytraSwapLogic.menuSlot(0));
        assertEquals(44, ElytraSwapLogic.menuSlot(8));
        assertEquals(9, ElytraSwapLogic.menuSlot(9));
        assertEquals(35, ElytraSwapLogic.menuSlot(35));
    }

    @Test
    void wearingNeedsThirdClickToEmptyCursor() {
        assertArrayEquals(new int[] {20, 6, 20}, ElytraSwapLogic.clicks(20, true));
        assertArrayEquals(new int[] {20, 6}, ElytraSwapLogic.clicks(20, false));
    }

    @Test
    void armorBeatsToughnessBeatsEnchant() {
        double netherite = ElytraSwapLogic.armorScore(8, 3, false);
        double enchantedDiamond = ElytraSwapLogic.armorScore(8, 2, true);
        double diamond = ElytraSwapLogic.armorScore(8, 2, false);
        double enchantedIron = ElytraSwapLogic.armorScore(6, 0, true);
        assertTrue(netherite > enchantedDiamond);
        assertTrue(enchantedDiamond > diamond);
        assertTrue(diamond > enchantedIron);
    }
}
