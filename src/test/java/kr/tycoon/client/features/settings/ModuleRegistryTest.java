package kr.tycoon.client.features.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class ModuleRegistryTest {

    /** 카테고리 순으로 묶되, 같은 카테고리 안에서는 들어온 순서(= 기능 등록 순서)를 지킨다. */
    @Test
    void byCategoryIsStable() {
        List<String> in = List.of("정보:a", "도구:b", "편의:c", "정보:d", "도구:e", "새것:f", "편의:g");
        List<String> out = ModuleRegistry.byCategory(in, s -> s.substring(0, s.indexOf(':')));
        assertEquals(List.of("도구:b", "도구:e", "편의:c", "편의:g", "정보:a", "정보:d", "새것:f"), out);
    }
}
