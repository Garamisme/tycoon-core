package kr.dongleland.core.features.fishing;

import java.lang.reflect.Field;
import kr.dongleland.core.Config;
import kr.dongleland.core.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;

/**
 * 낚시 조절 — <b>다른 사람의 입질음({@code entity.fishing_bobber.splash})만 줄인다.</b>
 * 내 입질음은 그대로 둔다(소리 좌표가 내 찌 위치와 일치하는지로 판정 — 소리 패킷엔
 * 소유자 정보가 없어 좌표가 유일한 단서).
 *
 * <p><b>착수음·찌 파티클 조절은 제거됐다(2026-07-29).</b> 서버마다 커스텀 사운드/파티클을
 * 쓰는 경우가 있어 vanilla id 기준 필터를 신뢰할 수 없었다(실측에서 입질음만 일관되게
 * 잡혔다). 붐비는 낚시터에서 거슬리는 건 사실상 남의 입질음이라 이것만 남긴다.
 *
 * <p>적용 지점은 두 곳이다.
 * <ul>
 *   <li><b>H15</b> {@code SoundEngine.play} — 재생 <b>직전</b> 볼륨 필드를 낮춘다.
 *       일회성 소리는 이 경로로만 잡힌다.</li>
 *   <li><b>H13</b> {@code SoundEngine.calculateVolume(SoundInstance)} — 재생 중 볼륨 갱신용.</li>
 * </ul>
 * ⚠ {@code play()} 는 H13 오버로드를 호출하지 않는다(26.1 바이트코드 확인). H13 만으로는
 * 일회성 소리에 전혀 적용되지 않으므로 H15 가 반드시 필요하다.
 */
public final class FishingController {

    private static final double MINE_EPSILON_SQR = 2.25; // 내 찌 판정 반경(1.5블록)²

    private static Field soundVolume;
    private static boolean soundReflectionInit;

    private FishingController() {
    }

    public static boolean enabled() {
        return Config.get().modules.fishing;
    }

    /** 이 소리에 적용할 볼륨 배율(1 = 손대지 않음). */
    private static float volumeMultiplier(SoundInstance si) {
        Identifier id = si.getIdentifier();
        if (id == null) {
            return 1.0f;
        }
        String path = id.getPath();
        if (path == null || !path.endsWith("fishing_bobber.splash")) {
            return 1.0f;
        }
        if (isMine(si.getX(), si.getZ())) {
            return 1.0f; // 내 입질은 유지
        }
        return (float) Config.get().fishing.othersBiteVolume;
    }

    /** H13 — 재생 중 볼륨 갱신 경로. */
    public static float modifyVolume(float vanilla, SoundInstance si) {
        if (!enabled() || si == null) {
            return vanilla;
        }
        return vanilla * volumeMultiplier(si);
    }

    /** H15 — 재생 직전에 인스턴스의 volume 필드를 직접 낮춘다(일회성 소리의 실제 적용 지점). */
    public static SoundInstance prepareVolume(SoundInstance si) {
        if (!enabled() || !(si instanceof AbstractSoundInstance)) {
            return si;
        }
        float mult = volumeMultiplier(si);
        if (mult >= 1.0f) {
            return si;
        }
        initSoundReflection();
        if (soundVolume == null) {
            return si;
        }
        try {
            soundVolume.setFloat(si, soundVolume.getFloat(si) * mult);
        } catch (Throwable t) {
            CoreLog.error("fishing sound volume set failed", t);
        }
        return si;
    }

    private static void initSoundReflection() {
        if (soundReflectionInit) {
            return;
        }
        soundReflectionInit = true;
        try {
            soundVolume = AbstractSoundInstance.class.getDeclaredField("volume");
            soundVolume.setAccessible(true);
        } catch (Throwable t) {
            CoreLog.error("fishing sound reflection init failed", t);
        }
    }

    /** 소리 좌표가 내 찌 근처면 내 입질로 본다. */
    private static boolean isMine(double x, double z) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null) {
            return false;
        }
        FishingHook mine = mc.player.fishing;
        if (mine == null) {
            return false;
        }
        Vec3 p = mine.position();
        double dx = p.x - x;
        double dz = p.z - z;
        return dx * dx + dz * dz <= MINE_EPSILON_SQR;
    }
}
