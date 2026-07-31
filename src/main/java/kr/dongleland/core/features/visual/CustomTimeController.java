package kr.dongleland.core.features.visual;

import java.time.LocalTime;
import kr.dongleland.core.Config;

/**
 * 사용자 지정 시간 — <b>하늘만</b> 다른 시각으로 그린다.
 *
 * <p>동작 방식: {@code SkyRenderer.extractRenderState} 가 도는 동안에만 깃발을 세우고(H19),
 * 그 사이에 들어오는 월드 시계 조회(H20)에 우리 시각을 돌려준다. 그러면 태양·달·별 각도,
 * 별 밝기, 달 위상, 하늘 색을 <b>바닐라가 직접</b> 우리 시각으로 계산한다 — 우리가 하늘 공식을
 * 다시 구현하지 않으므로 버전이 올라도 어긋나지 않는다.
 *
 * <p><b>광원 레벨은 절대 바뀌지 않는다.</b> 밝기는 라이트맵(별도 render state)이 SKY_LIGHT_FACTOR ·
 * AMBIENT_LIGHT_COLOR 같은 다른 속성에서 가져오고, 그 계산은 이 깃발 밖에서 돈다. 구조적으로
 * 분리돼 있어 "조심해서" 지키는 것이 아니다. 서버가 보낸 시간 값도 그대로 둔다(표시용 오버라이드).
 */
public final class CustomTimeController {

    /** 하루 길이(틱). */
    public static final int DAY = 24000;

    /** 프리셋 — 이름과 시각. 바닐라 기준 0 = 일출(06:00). */
    public static final String[] PRESET_NAMES = {"일출", "정오", "일몰", "자정"};
    public static final int[] PRESET_TICKS = {0, 6000, 12000, 18000};

    /** 시간에 반응하는 렌더(하늘·라이트맵)가 도는 동안만 true. 클라 메인 스레드 전용이라 단순 필드로 충분. */
    private static boolean inTimedRender;

    private CustomTimeController() {
    }

    private static Config.Time cfg() {
        return Config.get().time;
    }

    public static boolean enabled() {
        return cfg().enabled;
    }

    /** H19·H21 HEAD — 시간에 반응하는 렌더 구간 시작(하늘 · 라이트맵). */
    public static void beginTimedRender() {
        inTimedRender = true;
    }

    /** H19·H21 TAIL — 구간 종료. */
    public static void endTimedRender() {
        inTimedRender = false;
    }

    /**
     * 프레임이 끝나면 무조건 내린다. 바닐라가 하늘 렌더 중간에 예외를 던져 TAIL 을 못 지나가면
     * 깃발이 남아 <b>게임 전체가</b> 가짜 시간을 보게 되는데, 그 사고를 프레임 단위로 막는다.
     */
    public static void clearFlag() {
        inTimedRender = false;
    }

    /**
     * H20 — 월드 시계 조회 결과. 하늘을 그리는 중이고 모듈이 켜져 있을 때만 바꾼다.
     *
     * <p>날짜(총 틱 / 24000)는 그대로 두고 <b>하루 안의 시각만</b> 갈아끼운다 — 달 위상은
     * 날짜에서 나오므로 이렇게 해야 위상이 튀지 않는다.
     */
    public static long clockTime(long vanillaTotalTicks) {
        if (!inTimedRender || !enabled()) {
            return vanillaTotalTicks;
        }
        long day = Math.floorDiv(vanillaTotalTicks, DAY);
        return day * DAY + targetTimeOfDay();
    }

    /** 지금 보여줄 하루 안의 시각(0~23999). */
    public static int targetTimeOfDay() {
        Config.Time c = cfg();
        if (c.mode == 1) {
            return realWorldTicks();
        }
        return Math.floorMod(c.fixed, DAY);
    }

    /** 현실 시각 → 게임 시각. 게임의 0틱이 06:00 이므로 6시간만큼 당긴다. */
    static int realWorldTicks() {
        LocalTime now = LocalTime.now();
        int secondsOfDay = now.toSecondOfDay();
        long ticks = Math.round(secondsOfDay / 86400.0 * DAY);
        return (int) Math.floorMod(ticks - 6000L, (long) DAY);
    }

    /** 프리셋 순환(키/모달 공용). 모듈이 꺼져 있으면 켜면서 첫 프리셋으로. */
    public static void cyclePreset() {
        Config c = Config.get();
        if (!c.time.enabled) {
            c.time.enabled = true;
            c.time.mode = 0;
            c.time.fixed = PRESET_TICKS[0];
        } else {
            c.time.mode = 0;
            c.time.fixed = PRESET_TICKS[(presetIndex() + 1) % PRESET_TICKS.length];
        }
        c.save();
    }

    /** 현재 고정 시각과 가장 가까운 프리셋. 정확히 일치하지 않으면 -1 취급해 첫 프리셋부터. */
    public static int presetIndex() {
        int t = Math.floorMod(cfg().fixed, DAY);
        for (int i = 0; i < PRESET_TICKS.length; i++) {
            if (PRESET_TICKS[i] == t) {
                return i;
            }
        }
        return -1;
    }

    /** "14:59" 형태로 보여줄 현재 대상 시각. */
    public static String display() {
        int t = targetTimeOfDay();
        int hour = (int) ((t / 1000L + 6L) % 24L);
        int minute = (int) ((t % 1000L) * 60L / 1000L);
        return String.format("%02d:%02d", hour, minute);
    }
}
