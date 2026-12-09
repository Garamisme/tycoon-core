package kr.tycoon.client.features.chat;

/**
 * 사용자 지정 채팅창 — <b>표시 계층 전용</b>. 크기 값은 바닐라 계산값에 곱하는 배율이라
 * 모듈을 끄면 곱이 사라져 바닐라와 완전히 같아진다(해상도·GUI 스케일과도 무관).
 */
public final class ChatConfig {
    public boolean enabled = false;
    public double width = 1.0;            // 폭 배율
    public double heightFocused = 1.0;    // 열림(채팅 입력 중) 높이 배율
    public double heightUnfocused = 1.0;  // 닫힘 높이 배율
    public double scale = 1.0;            // 글자 크기 배율
    public boolean timestamp = false;
    public int timeFormat = 0;            // 0 = 14:59, 1 = 14:59:30, 2 = 오후 2:59

    public void normalize() {
        width = clampFactor(width);
        heightFocused = clampFactor(heightFocused);
        heightUnfocused = clampFactor(heightUnfocused);
        scale = clampFactor(scale);
        timeFormat = Math.max(0, Math.min(2, timeFormat));
    }

    private static double clampFactor(double v) {
        return v >= 0.3 && v <= 2.0 ? v : 1.0;
    }
}
