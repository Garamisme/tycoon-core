package kr.tycoon.client.features.emote;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import kr.tycoon.client.CoreLog;
import kr.tycoon.client.features.camera.PhotoModeController;
import kr.tycoon.client.features.emote.EmoteAnim.Bone;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.Entity;

/**
 * 이모트 재생 — 누가 무슨 이모트를 언제 시작했는지 들고 있다가, H37(HumanoidModel.setupAnim TAIL)에서
 * 그 플레이어의 뼈대 회전을 덮어쓴다. 갑옷 모델도 같은 setupAnim 을 타므로 같이 따라간다.
 *
 * <p>E4 범위: 내 이모트만(이모트 키 = 카탈로그 순서대로 하나씩). 남의 이모트는 E5 에서 {@link #playRemote}.
 */
public final class EmoteController {

    // Bedrock(Blockbench) 축 → 바닐라 ModelPart 축 부호. 인게임에서 보고 맞추는 손잡이.
    // ponytail: 추정값 — X(앞뒤로 들기)는 바닐라 좀비 팔(-90°)과 같은 부호라 확실, Y·Z 는 인게임 확인 대상.
    static final float[] ROT_SIGN = {1f, -1f, -1f};
    static final float[] POS_SIGN = {1f, -1f, 1f};
    private static final float DEG = (float) (Math.PI / 180.0);
    // 이만큼 움직이면(블록) 이모트를 끊는다. 루프 이모트는 이것으로만 끝난다.
    private static final double MOVE_CANCEL = 0.08;

    private record Playing(String id, EmoteAnim anim, long startNanos) {
        float elapsed() {
            return (System.nanoTime() - startNanos) / 1e9f;
        }
    }

    private static final Map<UUID, Playing> PLAYING = new ConcurrentHashMap<>();   // 내 이모트(키 = 내 uuid)
    // 남의 이모트 — 방은 uuid 대신 가명 tag 만 준다. 렌더할 때 월드의 플레이어 uuid 로 tag 를 계산해 맞춘다
    // (EmoteNet.tagOf). 그래서 내 월드에 실제로 있는 사람의 이모트만 재생된다.
    private static final Map<String, Playing> REMOTE = new ConcurrentHashMap<>();
    private static double startX;
    private static double startY;
    private static double startZ;
    private static CameraType savedCamera;   // 우리가 3인칭으로 바꿨을 때만 non-null

    private EmoteController() {
    }

    /** 내 이모트 재생(이모트 휠에서). 같은 방의 타이쿤 사용자에게도 보낸다. */
    public static void playLocal(Minecraft mc, EmoteCatalog.Entry e) {
        LocalPlayer p = mc.player;
        if (p == null || e == null) {
            return;
        }
        PLAYING.put(p.getUUID(), new Playing(e.id(), e.anim(), System.nanoTime()));
        startX = p.getX();
        startY = p.getY();
        startZ = p.getZ();
        // 내 이모트는 내가 봐야 한다 → 1인칭이면 3인칭으로. 포토 모드가 카메라를 쥐고 있으면 건드리지 않는다.
        if (savedCamera == null && !PhotoModeController.isActive()
                && mc.options.getCameraType() == CameraType.FIRST_PERSON) {
            savedCamera = CameraType.FIRST_PERSON;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
        EmoteNet.sendPlay(e.id());
        CoreLog.info("emote play: " + e.id());
    }

    /** 방이 바뀌거나 끊겼을 때 — 남의 이모트만 지운다(내 것은 계속). */
    public static void clearRemote() {
        REMOTE.clear();
    }

    /** 방에서 남의 재생 소식을 받았을 때. tag = 방 가명. */
    public static void playRemote(String tag, EmoteCatalog.Entry e, long startedAgoMillis) {
        if (e != null) {
            REMOTE.put(tag, new Playing(e.id(), e.anim(), System.nanoTime() - startedAgoMillis * 1_000_000L));
        }
    }

    public static void stopRemote(String tag) {
        REMOTE.remove(tag);
    }

    public static boolean isPlaying(UUID who) {
        return PLAYING.containsKey(who);
    }

    /** H2(클라 틱): 끝난 이모트 정리 + 내 이모트 취소 규칙. */
    public static void tick(Minecraft mc) {
        REMOTE.values().removeIf(pl -> pl.anim.finished(pl.elapsed()));
        if (PLAYING.isEmpty()) {
            return;
        }
        PLAYING.values().removeIf(pl -> pl.anim.finished(pl.elapsed()));
        LocalPlayer p = mc.player;
        if (p == null) {
            PLAYING.clear();
            restoreCamera(mc);
            return;
        }
        if (PLAYING.containsKey(p.getUUID())) {
            double dx = p.getX() - startX;
            double dz = p.getZ() - startZ;
            boolean moved = dx * dx + dz * dz > MOVE_CANCEL * MOVE_CANCEL || Math.abs(p.getY() - startY) > 0.5;
            // 1인칭으로 돌아가면 끊는다 — 1인칭 손 그리기도 setupAnim 을 타서 팔이 화면 밖으로 꺾인다.
            boolean firstPerson = mc.options.getCameraType() == CameraType.FIRST_PERSON;
            if (moved || firstPerson || mc.options.keyAttack.isDown() || mc.options.keyUse.isDown()) {
                PLAYING.remove(p.getUUID());
                EmoteNet.sendStop();   // 루프 이모트는 이걸로만 남들 화면에서도 끝난다
            }
        }
        if (!PLAYING.containsKey(p.getUUID())) {
            restoreCamera(mc);
        }
    }

    private static void restoreCamera(Minecraft mc) {
        if (savedCamera == null) {
            return;
        }
        // 사용자가 그 사이 직접 시점을 바꿨으면(F5) 그 선택을 존중한다.
        if (mc.options.getCameraType() == CameraType.THIRD_PERSON_BACK) {
            mc.options.setCameraType(savedCamera);
        }
        savedCamera = null;
    }

    /** H37 — 그 렌더 상태가 이모트 중인 플레이어면 뼈대를 덮어쓴다. 이모트 없으면 첫 줄에서 끝. */
    public static void apply(HumanoidModel<?> model, HumanoidRenderState state) {
        if ((PLAYING.isEmpty() && REMOTE.isEmpty()) || !(state instanceof AvatarRenderState avatar)) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }
        Entity e = mc.level.getEntity(avatar.id);
        Playing pl = e == null ? null : PLAYING.get(e.getUUID());
        if (pl == null && e != null && !REMOTE.isEmpty()) {
            String tag = EmoteNet.tagOf(e.getUUID());
            pl = tag == null ? null : REMOTE.get(tag);
        }
        if (pl == null) {
            return;
        }
        float t = pl.anim.localTime(pl.elapsed());
        pose(model.head, pl.anim, Bone.HEAD, t);
        pose(model.body, pl.anim, Bone.BODY, t);
        pose(model.rightArm, pl.anim, Bone.RIGHT_ARM, t);
        pose(model.leftArm, pl.anim, Bone.LEFT_ARM, t);
        pose(model.rightLeg, pl.anim, Bone.RIGHT_LEG, t);
        pose(model.leftLeg, pl.anim, Bone.LEFT_LEG, t);
    }

    /** 애니가 건드리는 뼈대만 — 초기 자세 + 애니 값(바닐라 걷기·숨쉬기 흔들림은 그 뼈대에서 사라진다). */
    private static void pose(ModelPart part, EmoteAnim anim, Bone bone, float t) {
        PartPose init = part.getInitialPose();
        float[] r = anim.rotation(bone, t);
        if (r != null) {
            part.xRot = init.xRot() + ROT_SIGN[0] * r[0] * DEG;
            part.yRot = init.yRot() + ROT_SIGN[1] * r[1] * DEG;
            part.zRot = init.zRot() + ROT_SIGN[2] * r[2] * DEG;
        }
        float[] p = anim.position(bone, t);
        if (p != null) {
            part.x = init.x() + POS_SIGN[0] * p[0];
            part.y = init.y() + POS_SIGN[1] * p[1];
            part.z = init.z() + POS_SIGN[2] * p[2];
        }
    }
}
