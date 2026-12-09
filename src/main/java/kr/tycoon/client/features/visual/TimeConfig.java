package kr.tycoon.client.features.visual;

/**
 * 사용자 지정 시간 — <b>하늘 렌더 전용</b>. 서버가 보낸 시간 값은 건드리지 않고,
 * 하늘을 그리는 동안에만 다른 시각인 척한다(광원 레벨은 그대로).
 */
public final class TimeConfig {
    public boolean enabled = false;
    public int mode = 0;          // 0 = 고정 시각, 1 = 실시간 연동
    public int fixed = 6000;      // 0 ~ 23999 (0 = 일출, 6000 = 정오, 12000 = 일몰, 18000 = 자정)

    public void normalize() {
        mode = Math.max(0, Math.min(1, mode));
        fixed = Math.floorMod(fixed, 24000);
    }
}
