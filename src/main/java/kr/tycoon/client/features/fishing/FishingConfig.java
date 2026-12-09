package kr.tycoon.client.features.fishing;

/** 낚시 조절 모듈 설정. 각 값은 배율 0.0~1.0 (1.0 = 바닐라 그대로, 조절 없음). */
public final class FishingConfig {
    // 모듈이 켜져 있으면 입질음(첨벙)은 전부 음소거되고, 내 입질만 로컬로 다시 재생된다.
    // 이 값은 그 '내 입질음' 볼륨(0~1). 위치 기반이 아니라 로컬 재생이므로 찌를 멀리
    // 던져도 크기가 일정하다. 0 = 내 입질음도 끔.
    public double myBiteVolume = 1.0;

    public void normalize() {
        myBiteVolume = clamp01(myBiteVolume);
    }

    private static double clamp01(double v) {
        return v < 0.0 ? 0.0 : v > 1.0 ? 1.0 : v;
    }
}
