package kr.tycoon.client.features.visual;

/** 밝기 조절 모듈 설정. */
public final class BrightnessConfig {
    // 스위치 = 기능 자체의 on/off. 꺼져 있으면 라이트맵도 감마도 손대지 않는다.
    // 세션 상태가 아니라 설정에 남긴다 — "껐다 켜는 스위치"는 재시작해도 그대로여야 한다.
    public boolean enabled = false;
    public double level = 300.0; // -150(어둡게) ~ +1000(밝게). 활성 시 감마 = 1 + level/100
}
