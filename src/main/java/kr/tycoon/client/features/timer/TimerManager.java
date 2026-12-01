package kr.tycoon.client.features.timer;

import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;

/** 동시 실행 타이머 목록(최대 4개) + 최근 사용 목록. H2에서 매 틱 {@link #update()}. */
public final class TimerManager {

    public static final int MAX = 4;
    private static final int MAX_RECENTS = 8;
    private static final List<Timer> active = new ArrayList<>();

    private TimerManager() {
    }

    public static synchronized List<Timer> timers() {
        return active;
    }

    public static synchronized boolean canAdd() {
        return active.size() < MAX;
    }

    /** 타이머 시작. 4개 초과면 가장 오래된 것을 밀어낸다. 최근 목록에 기록. */
    public static synchronized Timer add(boolean countdown, long durationNanos, String name, int color) {
        Timer t = new Timer(countdown, durationNanos, name, color);
        if (active.size() >= MAX) {
            active.remove(0);
        }
        active.add(t);
        recordRecent(name, countdown ? durationNanos / 1_000_000_000L : 0, color, countdown);
        return t;
    }

    public static synchronized void remove(Timer t) {
        active.remove(t);
    }

    /** H2 매 틱. 완료·점멸 끝난 타이머 자동 제거. */
    public static synchronized void update() {
        long now = System.nanoTime();
        active.removeIf(t -> t.update(now));
    }

    public static synchronized List<Config.Timer.Recent> recents() {
        return Config.get().timer.recents;
    }

    /** 가장 최근에 쓴 설정으로 하나 더 시작한다(지정 키용). 기록이 없으면 아무 일도 안 한다. */
    public static synchronized boolean startRecent() {
        List<Config.Timer.Recent> list = recents();
        if (list.isEmpty()) {
            return false;
        }
        Config.Timer.Recent r = list.get(0);
        add(r.countdown, r.seconds * 1_000_000_000L, r.name, r.color);
        return true;
    }

    private static void recordRecent(String name, long seconds, int color, boolean countdown) {
        Config c = Config.get();
        List<Config.Timer.Recent> list = c.timer.recents;
        String nm = name == null ? "" : name;
        // 시간 설정(초+모드)이 같은 기록이 있으면: 새로 추가하지 않고 이름/색만 갱신.
        Config.Timer.Recent existing = null;
        for (Config.Timer.Recent r : list) {
            if (r.seconds == seconds && r.countdown == countdown) {
                existing = r;
                break;
            }
        }
        if (existing != null) {
            existing.name = nm;
            existing.color = color;
            list.remove(existing);
            list.add(0, existing);
        } else {
            Config.Timer.Recent r = new Config.Timer.Recent();
            r.name = nm;
            r.seconds = seconds;
            r.color = color;
            r.countdown = countdown;
            list.add(0, r);
            while (list.size() > MAX_RECENTS) {
                list.remove(list.size() - 1);
            }
        }
        c.save();
    }
}
