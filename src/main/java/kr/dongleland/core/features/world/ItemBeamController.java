package kr.dongleland.core.features.world;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import kr.dongleland.core.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * 떨어진 아이템 광선 — <b>바닐라 파티클로만</b> 그린다.
 *
 * <p>커스텀 지오메트리나 셰이더를 쓰지 않는 이유가 이 기능의 전부다: 셰이더팩 호환이 최대 실패
 * 지점이고, 바닐라 파티클 경로는 셰이더팩이 이미 처리하는 길이라 깨질 구석이 없다. 덕분에
 * <b>월드 렌더 훅도 필요 없다</b> — 클라 틱(H2)에서 파티클만 뿌리면 렌더는 게임이 알아서 한다.
 *
 * <p>성능: 대상 목록은 몇 틱에 한 번만 다시 만들고(엔티티 질의가 비싸다), 파티클 스폰은 그
 * 캐시된 목록으로만 한다. 거리 컷오프와 개수 상한이 대량 드롭 상황을 막는다.
 */
public final class ItemBeamController {

    /** 대상 목록 갱신 주기(틱). 아이템은 빠르게 안 움직이므로 0.25초면 충분하다. */
    private static final int RESCAN_TICKS = 5;

    /** 광선 밑동을 아이템보다 살짝 위에서 시작해 바닥에 묻히지 않게. */
    private static final double BASE_Y = 0.25;

    /** 끝을 옅게 만들 때 빔을 나누는 토막 수. 많을수록 부드럽지만 제출 횟수가 그만큼 는다. */
    private static final int FADE_SEGMENTS = 6;

    /** 겹쳐 그릴 때마다 반지름을 조금씩 키운다 — 정확히 겹치면 z-파이팅이 난다. */
    private static final float PASS_STEP = 0.02f;

    /**
     * 안쪽 심지 반지름. <b>0 을 넣으면 안 된다</b> — 바닐라가 심지의 UV 를
     * {@code 0.5f / solidRadius} 로 계산해서 0 이면 Infinity 가 정점에 실린다.
     * 실제로 보이지 않을 만큼만 가늘게 주고(1/1000 블록), 눈에 보이는 빔은 알파가 먹는
     * 바깥 글로우가 담당한다.
     */
    private static final float SOLID_HAIRLINE = 0.001f;

    private static final List<ItemEntity> TARGETS = new ArrayList<>();
    /** 파티클 흩뿌림용. 월드 random 은 protected 라 우리 것을 쓴다(시각 효과라 재현성 불필요). */
    private static final java.util.random.RandomGenerator RANDOM =
        new java.util.SplittableRandom();
    private static int tickCounter;

    private ItemBeamController() {
    }

    private static Config.Beam cfg() {
        return Config.get().beam;
    }

    /** H2에서 매 틱. 모듈이 꺼져 있으면 여기서 즉시 끝난다(렌더 호출 자체가 없다). */
    public static void tick() {
        Config.Beam c = cfg();
        if (!c.enabled) {
            if (!TARGETS.isEmpty()) {
                TARGETS.clear();
            }
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.level == null) {
            TARGETS.clear();
            return;
        }
        if (tickCounter++ % RESCAN_TICKS == 0) {
            rescan(mc, c);
        }
        if (c.style == 1) {
            spawnParticles(mc, c);   // 파티클 모드일 때만. 빔 모드는 H23 에서 그린다.
        }
    }

    /**
     * H23 — 엔티티 제출 직후. <b>바닐라 신호기 빔을 그대로 재사용</b>한다
     * ({@code BeaconRenderer.submitBeaconBeam} 공개 API + 바닐라 빔 텍스처). 우리 지오메트리도
     * 셰이더도 만들지 않으므로 셰이더팩은 이걸 그냥 신호기 빔으로 취급한다.
     *
     * <p>PoseStack 은 카메라 원점 기준이라 아이템 위치에서 카메라 위치를 빼서 옮긴다.
     * 빔 그리기가 내부에서 (0.5, 0, 0.5) 만큼 블록 중앙으로 옮기므로 그만큼 미리 빼 둔다.
     */
    public static void submitBeams(PoseStack pose, SubmitNodeCollector collector) {
        Config.Beam c = cfg();
        if (!c.enabled || c.style != 0 || TARGETS.isEmpty() || pose == null || collector == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameRenderer == null) {
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().position();
        float anim = (System.currentTimeMillis() % 100000L) / 50.0f;   // 텍스처 스크롤
        float segH = (float) (c.height / FADE_SEGMENTS);
        for (ItemEntity e : TARGETS) {
            if (e.isRemoved()) {
                continue;
            }
            int rgb = colorOf(c, e.getItem());
            pose.pushPose();
            pose.translate(e.getX() - 0.5 - cam.x, e.getY() + BASE_Y - cam.y, e.getZ() - 0.5 - cam.z);
            // 위아래 끝으로 갈수록 투명해지게 — 빔을 토막 내 토막마다 알파를 다르게 준다.
            //
            // 바닐라 빔은 두 번 그려진다: 안쪽 심지는 beaconBeam(texture, false) = 불투명 렌더
            // 타입이라 알파를 무시하고, 바깥 글로우는 beaconBeam(texture, true) = 반투명
            // (BlendFunction.TRANSLUCENT) 이라 우리가 넘긴 알파를 그대로 쓴다.
            // 그래서 심지는 안 보일 만큼 가늘게(SOLID_HAIRLINE) 두고 글로우만 눈에 보이게 한다.
            // 굵기는 끝까지 일정하고 투명도만 변한다.
            //
            // 글로우 한 겹은 심지보다 흐리다. 같은 굵기로 여러 겹 포개면 심지처럼 진해지면서도
            // 알파는 그대로 살아 있다(겹칠수록 1-(1-a)^n 로 짙어지고, 끝은 a→0 이라 그대로 사라진다).
            // 높이 인자가 int 라 소수 높이는 Y 스케일로 만든다(반지름은 X·Z 라 영향 없음).
            int passes = passCount(c);
            for (int i = 0; i < FADE_SEGMENTS; i++) {
                int argb = (fadeAlpha(i) << 24) | rgb;
                pose.pushPose();
                pose.translate(0.0f, i * segH, 0.0f);
                pose.scale(1.0f, segH, 1.0f);
                for (int p = 0; p < passes; p++) {
                    BeaconRenderer.submitBeaconBeam(pose, collector, BeaconRenderer.BEAM_LOCATION,
                        1.0f, anim, 0, 1, argb,
                        SOLID_HAIRLINE, (float) (c.thickness * (1.0 + PASS_STEP * p)));
                }
                pose.popPose();
            }
            pose.popPose();
        }
    }

    /** 진하기 설정 → 겹쳐 그릴 횟수. 1이면 바닐라 글로우 한 겹만큼 흐리다. */
    private static int passCount(Config.Beam c) {
        return Math.max(1, Math.min(6, (int) Math.round(c.density * 3.0)));
    }

    /** 가운데가 가장 진하고 양 끝이 0 에 가까운 알파(0~255). */
    private static int fadeAlpha(int segment) {
        double t = (segment + 0.5) / FADE_SEGMENTS;
        double w = Math.pow(Math.sin(Math.PI * t), 1.5);
        return Math.max(0, Math.min(255, (int) Math.round(255 * w)));
    }

    /** 거리 안의 아이템을 모아 가까운 순으로 자른다. */
    private static void rescan(Minecraft mc, Config.Beam c) {
        Player player = mc.player;
        double r = c.distance;
        AABB box = player.getBoundingBox().inflate(r);
        List<ItemEntity> found = mc.level.getEntitiesOfClass(ItemEntity.class, box,
            e -> !e.isRemoved() && passesFilter(c, e.getItem()));
        Vec3 eye = player.getEyePosition();
        found.sort((a, b) -> Double.compare(a.distanceToSqr(eye), b.distanceToSqr(eye)));

        TARGETS.clear();
        double maxSqr = r * r;
        for (ItemEntity e : found) {
            if (TARGETS.size() >= c.maxItems) {
                break;   // 개수 상한 — 가까운 순으로 잘린다
            }
            if (e.distanceToSqr(eye) <= maxSqr) {
                TARGETS.add(e);
            }
        }
    }

    private static void spawnParticles(Minecraft mc, Config.Beam c) {
        int perTick = Math.max(1, (int) Math.round(c.density));
        for (ItemEntity e : TARGETS) {
            if (e.isRemoved()) {
                continue;   // 습득된 아이템은 다음 갱신 때 목록에서 빠진다
            }
            int rgb = colorOf(c, e.getItem());
            for (int i = 0; i < perTick; i++) {
                double h = RANDOM.nextDouble() * c.height;
                double dx = (RANDOM.nextDouble() - 0.5) * 2 * c.thickness;
                double dz = (RANDOM.nextDouble() - 0.5) * 2 * c.thickness;
                // 파티클 색은 RGB — 빔과 달리 알파 바이트를 넣으면 안 된다.
                mc.level.addParticle(new DustParticleOptions(rgb & 0xFFFFFF, 1.0f),
                    e.getX() + dx, e.getY() + BASE_Y + h, e.getZ() + dz, 0.0, 0.0, 0.0);
            }
        }
    }

    /**
     * 지정 색이면 그대로, 아니면 아이템 등급 색(바닐라 툴팁과 같은 색). <b>RGB 만</b> 돌려준다 —
     * 알파는 부르는 쪽에서 붙인다(빔은 ARGB, 파티클은 RGB 라 요구가 다르다).
     */
    static int colorOf(Config.Beam c, ItemStack stack) {
        if (c.colorMode == 1) {
            return c.color & 0xFFFFFF;
        }
        Rarity rarity = stack.getRarity();
        ChatFormatting fmt = rarity == null ? null : rarity.color();
        Integer col = fmt == null ? null : fmt.getColor();
        return col == null ? 0xFFFFFF : col;
    }

    /**
     * 화이트/블랙리스트 판정. 목록은 쉼표로 구분한 아이템 id 이고, 네임스페이스는 생략할 수 있다
     * ({@code diamond} = {@code minecraft:diamond}).
     */
    static boolean passesFilter(Config.Beam c, ItemStack stack) {
        if (c.filterMode == 0) {
            return true;
        }
        boolean listed = BeamFilter.matches(c.filter, itemId(stack));
        return c.filterMode == 1 ? listed : !listed;
    }

    private static String itemId(ItemStack stack) {
        try {
            return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        } catch (Throwable t) {
            return "";
        }
    }

    /** 지금 보고 있는(웅크리면 가장 가까운) 아이템. 없으면 null. */
    public static ItemEntity focused() {
        Minecraft mc = Minecraft.getInstance();
        if (!cfg().enabled || mc == null || mc.player == null || TARGETS.isEmpty()) {
            return null;
        }
        if (mc.player.isShiftKeyDown()) {
            return TARGETS.get(0);   // 목록은 가까운 순 정렬
        }
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        ItemEntity best = null;
        double bestDot = 0.99;   // 조준선에 거의 정확히 걸린 것만
        for (ItemEntity e : TARGETS) {
            if (e.isRemoved()) {
                continue;
            }
            Vec3 to = e.position().add(0, BASE_Y, 0).subtract(eye);
            double len = to.length();
            if (len < 0.1) {
                continue;
            }
            double dot = to.scale(1.0 / len).dot(look);
            if (dot > bestDot) {
                bestDot = dot;
                best = e;
            }
        }
        return best;
    }

    /** 지금 추적 중인 아이템 수(상한 동작 확인용). */
    public static int trackedCount() {
        return TARGETS.size();
    }
}
