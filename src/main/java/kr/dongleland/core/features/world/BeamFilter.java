package kr.dongleland.core.features.world;

/**
 * 광선 필터 목록 판정 — 쉼표로 나열한 아이템 id 와 대조한다.
 * <b>마인크래프트 클래스를 참조하지 않는다</b>: 목록을 잘못 읽으면 화이트리스트가 조용히
 * 전부 통과시키거나 전부 막으므로 게임 없이 단위 테스트로 잠가둔다.
 */
final class BeamFilter {

    private static final String VANILLA = "minecraft:";

    private BeamFilter() {
    }

    /** id 가 목록에 있는가. 항목은 앞뒤 공백과 네임스페이스 생략을 허용한다. */
    static boolean matches(String filter, String id) {
        if (filter == null || filter.isBlank() || id == null || id.isEmpty()) {
            return false;
        }
        String full = id.toLowerCase();
        String shortId = full.startsWith(VANILLA) ? full.substring(VANILLA.length()) : full;
        for (String raw : filter.split(",")) {
            String s = raw.trim().toLowerCase();
            if (s.isEmpty()) {
                continue;
            }
            if (s.equals(full) || s.equals(shortId)) {
                return true;
            }
        }
        return false;
    }
}
