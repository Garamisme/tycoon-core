package kr.tycoon.client.features.fishing;

import java.lang.reflect.Field;
import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.projectile.FishingHook;

/**
 * 낚시 조절 — <b>입질음(첨벙)을 전부 죽이고, 내 입질만 다시 들려준다.</b>
 *
 * <p><b>왜 이렇게 하나.</b> "내 소리 vs 남의 소리"를 <b>소리로</b> 구분하려던 앞선 두 방식은
 * 둘 다 샜다. 소리 패킷에는 주인 정보가 없기 때문이다.
 * <ul>
 *   <li>좌표 매칭(1.5블록): 붐비는 낚시터에서 남의 찌가 내 찌 옆에 떨어지면 내 것으로 오판.</li>
 *   <li>찌 엔티티 반경: 오판은 줄지만 여전히 "소리가 어디서 났나"를 추측하는 방식이다.</li>
 * </ul>
 * 지금은 <b>추측을 없앴다.</b> 내 찌의 입질은 소리가 아니라 <b>동기화되는 엔티티 상태</b>
 * ({@code FishingHook.biting} ← {@code DATA_BITING})로 알 수 있다. 그래서
 * <b>입질음은 전부 음소거</b>하고, 내 찌가 무는 순간에만 <b>로컬 사운드로 직접 재생</b>한다.
 * 오판이 원리적으로 불가능하고, 덤으로 <b>내 입질음은 찌를 멀리 던져도 항상 같은 크기</b>다
 * (위치 기반이 아니라 로컬 재생이라서).
 *
 * <p>같은 기법을 쓰는 선행 모드: Quiet Fishing (MIT, mighty-Jun/QuiteFishing). 그쪽은 Mixin 으로
 * {@code ClientPacketListener.handleSoundEvent} 를 취소하고 {@code FishingHook.tick} 에서 재생하는데,
 * 우리는 모드로더가 없으므로 <b>기존 훅 그대로</b> — 음소거는 H15/H13(사운드), 감지는 H2(클라 틱)
 * 에서 {@code mc.player.fishing} 을 보는 것으로 같은 결과를 낸다(신규 ASM 훅 0개).
 *
 * <p><b>안전장치</b>: {@code biting} 을 못 읽으면(버전 변경 등) 내 입질을 되살릴 수 없으므로
 * <b>음소거 자체를 하지 않는다</b> — 조용해지는 대신 내 입질을 놓치는 일은 없어야 한다(규칙 R1).
 */
public final class FishingController {

    private static Field soundVolume;
    private static Field bitingField;
    private static boolean reflectionInit;
    /** biting 을 못 읽는 환경 = 되살릴 수 없으니 음소거도 하지 않는다. */
    private static boolean replayBroken;
    private static boolean loggedFirstMute;
    private static boolean loggedFirstReplay;
    /**
     * 우리가 방금 재생한 내 입질음. ⚠ 이게 없으면 <b>우리 음소거가 우리 소리를 죽인다</b> —
     * 같은 {@code fishing_bobber.splash} id 라 필터에 그대로 걸린다(실제로 그렇게 안 들렸다).
     * 인스턴스 동일성으로 비켜 준다(타이밍에 의존하는 플래그보다 안전).
     */
    private static volatile SoundInstance myReplay;

    private static final BiteEdge EDGE = new BiteEdge();

    private FishingController() {
    }

    public static boolean enabled() {
        return Config.get().modules.fishing;
    }

    /** 음소거해도 되는 상태인가(= 내 입질을 다시 들려줄 수 있는가). */
    private static boolean active() {
        if (!enabled()) {
            return false;
        }
        initReflection();
        return !replayBroken;
    }

    /** H2(클라 틱) — 내 찌가 무는 순간을 잡아 로컬 사운드로 재생한다. */
    public static void tick(Minecraft mc) {
        if (!active() || mc == null || mc.player == null) {
            return;
        }
        FishingHook mine = mc.player.fishing;
        boolean biting = mine != null && readBiting(mine);
        if (!EDGE.shouldPlay(mine != null, biting)) {
            return;
        }
        float volume = (float) Config.get().fishing.myBiteVolume;
        if (volume <= 0.0f) {
            return; // 내 입질음까지 끈 경우
        }
        try {
            // 바닐라 낚시 소리와 같은 NEUTRAL 채널로 낸다(forLocalAmbience 는 AMBIENT —
            // '주변 환경' 볼륨을 낮춰 둔 사람에게는 안 들린다).
            // Attenuation.NONE + relative=true → 리스너 기준이라 찌를 멀리 던져도 크기가 같다.
            SoundInstance sound = new SimpleSoundInstance(
                SoundEvents.FISHING_BOBBER_SPLASH.location(), SoundSource.NEUTRAL,
                volume, 1.0f, SoundInstance.createUnseededRandom(),
                false, 0, SoundInstance.Attenuation.NONE, 0.0, 0.0, 0.0, true);
            myReplay = sound;
            mc.getSoundManager().play(sound);
            if (!loggedFirstReplay) {
                loggedFirstReplay = true;
                CoreLog.info("fishing: 내 입질음 로컬 재생 (volume=" + volume + ")");
            }
        } catch (Throwable t) {
            CoreLog.error("fishing my-bite replay failed", t);
        }
    }

    private static boolean readBiting(FishingHook hook) {
        if (bitingField == null) {
            return false;
        }
        try {
            return bitingField.getBoolean(hook);
        } catch (Throwable t) {
            replayBroken = true; // 이후로는 음소거도 멈춘다(바닐라가 이긴다)
            CoreLog.error("fishing biting read failed — 입질음 음소거를 끕니다", t);
            return false;
        }
    }

    /** 이 소리에 적용할 볼륨 배율(1 = 손대지 않음). 입질음이면 전부 0. */
    private static float volumeMultiplier(SoundInstance si) {
        if (si != null && si == myReplay) {
            return 1.0f; // 우리가 낸 내 입질음 — 절대 죽이면 안 된다
        }
        if (!active() || !isBiteSplash(si)) {
            return 1.0f;
        }
        if (!loggedFirstMute) {
            loggedFirstMute = true;
            CoreLog.info("fishing: 입질음 음소거 시작 (" + si.getIdentifier() + ")");
        }
        return 0.0f;
    }

    private static boolean isBiteSplash(SoundInstance si) {
        if (si == null) {
            return false;
        }
        Identifier id = si.getIdentifier();
        if (id == null) {
            return false;
        }
        String path = id.getPath();
        return path != null && path.endsWith("fishing_bobber.splash");
    }

    /** H13 — 재생 중 볼륨 갱신 경로. */
    public static float modifyVolume(float vanilla, SoundInstance si) {
        return vanilla * volumeMultiplier(si);
    }

    /** H15 — 재생 직전에 인스턴스의 volume 필드를 직접 낮춘다(일회성 소리의 실제 적용 지점). */
    public static SoundInstance prepareVolume(SoundInstance si) {
        if (!(si instanceof AbstractSoundInstance) || volumeMultiplier(si) >= 1.0f) {
            return si;
        }
        if (soundVolume == null) {
            return si;
        }
        try {
            soundVolume.setFloat(si, 0.0f); // 0 이면 엔진이 채널을 아예 안 잡는다(NOT_STARTED)
        } catch (Throwable t) {
            CoreLog.error("fishing sound volume set failed", t);
        }
        return si;
    }

    private static void initReflection() {
        if (reflectionInit) {
            return;
        }
        reflectionInit = true;
        try {
            soundVolume = AbstractSoundInstance.class.getDeclaredField("volume");
            soundVolume.setAccessible(true);
        } catch (Throwable t) {
            replayBroken = true;
            CoreLog.error("fishing sound reflection init failed", t);
            return;
        }
        try {
            bitingField = FishingHook.class.getDeclaredField("biting");
            bitingField.setAccessible(true);
        } catch (Throwable t) {
            replayBroken = true;
            CoreLog.error("fishing biting field not found — 입질음 음소거를 끕니다", t);
        }
    }
}
