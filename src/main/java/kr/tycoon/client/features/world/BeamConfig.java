package kr.tycoon.client.features.world;

public final class BeamConfig {
    public boolean enabled = false;
    public int style = 0;             // 0 = 신호기 빔(바닐라 에셋), 1 = 파티클
    public double height = 1.7;       // 광선 높이(블록) 0.5~10
    public double thickness = 0.03;   // 반지름(블록) 0.01~0.5
    public double density = 1.0;      // 틱당 파티클 수 0.2~4
    public int distance = 32;         // 거리 컷오프(블록)
    public int maxItems = 64;         // 개수 상한 — 대량 드롭 상황 대비
    public int colorMode = 0;         // 0 = 아이템 등급 자동, 1 = 지정 색
    public int color = 0xFFFFFF55;
    public int filterMode = 0;        // 0 = 전체, 1 = 화이트리스트, 2 = 블랙리스트
    public String filter = "";        // 쉼표로 구분한 아이템 id (diamond, netherite_ingot)

    public void normalize() {
        style = Math.max(0, Math.min(1, style));
        height = clamp(height, 0.5, 10.0);
        thickness = clamp(thickness, 0.01, 0.5);
        density = clamp(density, 0.2, 4.0);
        distance = Math.max(4, Math.min(96, distance));
        maxItems = Math.max(4, Math.min(256, maxItems));
        colorMode = Math.max(0, Math.min(1, colorMode));
        filterMode = Math.max(0, Math.min(2, filterMode));
        if (filter == null) {
            filter = "";
        }
    }

    private static double clamp(double v, double lo, double hi) {
        return v < lo ? lo : v > hi ? hi : v;
    }
}
