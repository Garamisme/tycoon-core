package kr.dongleland.core.features.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

/**
 * 이동 속도 표본기. H2(클라 틱)에서 위치 델타를 모아 블록/초로 환산한다.
 *
 * <p>세 가지가 이 클래스의 존재 이유다:
 * <ul>
 *   <li><b>수평 성분만</b> — Y를 넣으면 낙하 종단속도가 수치를 지배해 무의미해진다.</li>
 *   <li><b>이동평균</b> — 틱당 원값은 눈으로 못 읽을 만큼 떨린다.</li>
 *   <li><b>탑승 기준</b> — 보트·광산수레 위에서는 탈것의 이동이 실제 속도다.</li>
 * </ul>
 */
public final class SpeedTracker {

    /** 이동평균 창(틱). 4틱 = 0.2초 — 반응성과 안정성의 타협점. */
    private static final int WINDOW = 4;

    /** 1틱에 이 이상 움직였으면 텔레포트·랙 → 표본 폐기. (엘리트라 최고속도도 2블록/틱 미만) */
    private static final double MAX_TICK_DELTA = 5.0;

    private static final double[] SAMPLES = new double[WINDOW];

    private static int index;
    private static int filled;
    private static int lastEntityId = Integer.MIN_VALUE;
    private static double lastX;
    private static double lastZ;

    private SpeedTracker() {
    }

    /** H2에서 매 틱. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            reset();
            return;
        }
        // 탑승 중이면 탈것 기준(보트·광산수레·말). 플레이어 좌표는 탈것에 종속돼 델타가 같지만,
        // 탈것이 바뀌는 순간 기준점을 새로 잡아야 순간 폭주값이 안 나온다.
        Entity e = mc.player.isPassenger() ? mc.player.getVehicle() : mc.player;
        if (e == null) {
            e = mc.player;
        }
        if (e.getId() != lastEntityId) {
            lastEntityId = e.getId();
            lastX = e.getX();
            lastZ = e.getZ();
            reset();
            return;
        }
        double dx = e.getX() - lastX;
        double dz = e.getZ() - lastZ;
        lastX = e.getX();
        lastZ = e.getZ();
        double d = Math.sqrt(dx * dx + dz * dz);
        if (d > MAX_TICK_DELTA) {
            return;   // 이상치 폐기(순간이동·랙 보정)
        }
        SAMPLES[index] = d;
        index = (index + 1) % WINDOW;
        if (filled < WINDOW) {
            filled++;
        }
    }

    /** 블록/초 (수평). */
    public static double blocksPerSecond() {
        if (filled == 0) {
            return 0.0;
        }
        double sum = 0.0;
        for (int i = 0; i < filled; i++) {
            sum += SAMPLES[i];
        }
        return sum / filled * 20.0;
    }

    private static void reset() {
        index = 0;
        filled = 0;
    }
}
