package kr.dongleland.core.features.world;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * 필터 목록 판정. 여기가 틀리면 화이트리스트가 조용히 전부 통과시키거나 전부 막는다 —
 * 광선이 "안 뜬다"로만 보여서 원인을 찾기 어려운 종류의 버그다.
 */
class BeamFilterTest {

    @Test
    void matchesWithAndWithoutNamespace() {
        assertTrue(BeamFilter.matches("diamond", "minecraft:diamond"));
        assertTrue(BeamFilter.matches("minecraft:diamond", "minecraft:diamond"));
        assertTrue(BeamFilter.matches("tycoon:ruby", "tycoon:ruby"));
    }

    @Test
    void toleratesSpacingAndCase() {
        assertTrue(BeamFilter.matches("  diamond ,netherite_ingot  ", "minecraft:netherite_ingot"));
        assertTrue(BeamFilter.matches("DIAMOND", "minecraft:diamond"));
    }

    @Test
    void doesNotMatchPartialNames() {
        // 'diamond' 목록이 diamond_sword 까지 잡으면 화이트리스트가 의도보다 넓어진다.
        assertFalse(BeamFilter.matches("diamond", "minecraft:diamond_sword"));
        assertFalse(BeamFilter.matches("diamond_sword", "minecraft:diamond"));
    }

    @Test
    void emptyListMatchesNothing() {
        assertFalse(BeamFilter.matches("", "minecraft:diamond"));
        assertFalse(BeamFilter.matches("   ", "minecraft:diamond"));
        assertFalse(BeamFilter.matches(null, "minecraft:diamond"));
        assertFalse(BeamFilter.matches(",,,", "minecraft:diamond"));
    }
}
