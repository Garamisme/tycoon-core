package kr.tycoon.client.features.timer;

import java.util.ArrayList;
import java.util.List;

public final class TimerConfig {
    public String hudCorner = "TOP_RIGHT"; // 레거시(하위호환), 위치는 hudX/hudY 사용
    public boolean sound = true;
    public String soundId = "block.note_block.bell";
    public int alarmSeconds = 5;        // 종료 알림(점멸·반복음) 길이, 1 ~ 60초
    public double alarmVolume = 0.25;   // 0 ~ 1.0 (바닐라 forUI 기본값이 0.25)
    public boolean hudEnabled = true;
    public double hudOpacity = 1.0; // 0.1 ~ 1.0
    public double hudScale = 1.0; // 0.5 ~ 3.0 (HUD 글자 크기 배율)
    public double hudX = 1.0; // 0=좌, 1=우 (기본 우)
    public double hudY = 0.0; // 0=상, 1=하 (기본 상)
    public List<Recent> recents = new ArrayList<>(); // 최근 사용 타이머(재사용용)

    /** 최근 사용 타이머 프리셋. */
    public static final class Recent {
        public String name = "";
        public long seconds = 0;    // 0 = 스톱워치
        public int color = 0xFFFFFF;
        public boolean countdown = true;
    }
}
