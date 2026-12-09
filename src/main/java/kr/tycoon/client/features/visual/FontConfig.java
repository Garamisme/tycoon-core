package kr.tycoon.client.features.visual;

/**
 * 글꼴 크기 조절 모듈 설정. 키 = 글꼴 파일 식별자(예: {@code minecraft:font.ttf}),
 * 값 = 리소스팩이 정한 크기에 곱할 배율. 기본값(1.0)은 저장하지 않는다.
 */
public final class FontConfig {
    public boolean enabled = false;
    public java.util.Map<String, Double> scale = new java.util.LinkedHashMap<>();

    public void normalize() {
        if (scale == null) {
            scale = new java.util.LinkedHashMap<>();
            return;
        }
        scale.entrySet().removeIf(e -> e.getValue() == null);
        scale.replaceAll((k, v) -> v < 0.5 ? 0.5 : v > 1.5 ? 1.5 : v);
    }
}
