package kr.tycoon.client.features.settings;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.Features;

/**
 * 허브 카드 목록. 카드 정의는 각 기능의 {@link Feature#modules()} 에 있다 — 새 모듈은 그 기능
 * 파일에(새 기능이면 {@link Features#ALL} 에 한 줄도).
 */
final class ModuleRegistry {

    /** 허브 칩·"전체" 목록의 카테고리 순서. 여기 없는 카테고리는 맨 뒤. */
    static final List<String> CATEGORY_ORDER = List.of("도구", "채팅", "카메라", "조작", "편의", "시각", "정보");

    private ModuleRegistry() {
    }

    static List<ClientModule> all() {
        List<ClientModule> out = new ArrayList<>();
        for (Feature f : Features.ALL) {
            out.addAll(f.modules());
        }
        return byCategory(out, m -> m.category);
    }

    /** 카테고리 순으로 <b>안정</b> 정렬 — 같은 카테고리 안에서는 기능 등록 순서를 지킨다. */
    static <T> List<T> byCategory(List<T> items, java.util.function.Function<T, String> category) {
        List<T> sorted = new ArrayList<>(items);
        sorted.sort(Comparator.comparingInt(t -> rank(category.apply(t))));  // List.sort 는 안정 정렬
        return sorted;
    }

    private static int rank(String category) {
        int i = CATEGORY_ORDER.indexOf(category);
        return i < 0 ? CATEGORY_ORDER.size() : i;
    }
}
