package kr.tycoon.client.features.visual;

/** 떨어진 아이템 광선. 바닐라 파티클로만 그린다(셰이더팩 호환). */
public final class VisualConfig {
    public boolean noDarkness = false;     // 어둠(Darkness) 효과의 맥동·안개 제거
    public boolean enchantColors = false;  // 인챈트 이름: 만렙 노랑 / 그 외 초록
    public boolean advancementDetails = true; // 발전과제 화면: 조건별 완료/남음 목록 (표시 전용)
}
