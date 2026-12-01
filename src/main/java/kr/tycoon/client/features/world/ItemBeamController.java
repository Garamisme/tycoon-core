package kr.tycoon.client.features.world;

import java.util.ArrayList;
import java.util.List;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.TextColor;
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

    /** 빔은 스스로 빛나야 한다 — 바닐라 신호기 빔과 같은 최대 광원값. */
    private static final int FULL_BRIGHT = 15728880;

    /**
     * 바닐라 신호기 빔 텍스처 + <b>반투명</b> 렌더 타입. 우리 셰이더는 만들지 않으므로
     * 셰이더팩 입장에서는 평범한 신호기 빔 드로우다(규칙 8).
     *
     * <p>클래스 로드 시점이 아니라 처음 그릴 때 만든다 — 렌더 타입 준비 전에 건드리지 않으려고.
     */
    private static RenderType beamType;

    private static RenderType beamType() {
        if (beamType == null) {
            beamType = RenderTypes.beaconBeam(BeaconRenderer.BEAM_LOCATION, true);
        }
        return beamType;
    }

    /**
     * 추적 중인 아이템 + <b>그때 계산해 둔 색</b>. 색은 등급 조회와 레지스트리 조회를 거치므로
     * 매 프레임 다시 구하지 않는다(스캔 주기마다 한 번).
     */
    private record Target(ItemEntity entity, int rgb) {
    }

    private static final List<Target> TARGETS = new ArrayList<>();
    /** 파티클 흩뿌림용. 월드 random 은 protected 라 우리 것을 쓴다(시각 효과라 재현성 불필요). */
    private static final java.util.random.RandomGenerator RANDOM =
        new java.util.SplittableRandom();
    private static int tickCounter;
    /** 차원 이동 감지용(참조 비교만 한다). */
    private static Object lastLevel;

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
        // 차원을 옮기면 옛 월드의 엔티티가 목록에 남아 엉뚱한 좌표에 빔이 선다 — 즉시 비운다.
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            TARGETS.clear();
            tickCounter = 0;
        }
        if (tickCounter++ % RESCAN_TICKS == 0) {
            rescan(mc, c);
        }
        if (c.style == 1) {
            spawnParticles(mc, c);   // 파티클 모드일 때만. 빔 모드는 H23 에서 그린다.
        }
    }

    /**
     * H23 — 엔티티 제출 직후(월드 렌더 말미). 빔 정점을 직접 찍는다.
     *
     * <p>바닐라 헬퍼({@code submitBeaconBeam})로는 두께와 알파 페이드를 동시에 낼 수 없다 —
     * 눈에 보이는 두께를 내는 심지가 {@code BEACON_BEAM_OPAQUE}(블렌드 단계 자체가 없는
     * 파이프라인)로 그려지기 때문이다. 텍스처와 렌더 타입은 바닐라 것을 그대로 쓰므로
     * 셰이더팩에는 평범한 신호기 빔 드로우다(규칙 8: 커스텀 셰이더 없음).
     *
     * <p><b>PoseStack 은 건드리지 않는다.</b> push/pop 이 하나라도 어긋나면 바닐라가
     * {@code checkPoseStack} 에서 "Pose stack not empty" 로 게임을 죽인다(실제로 그렇게 죽었다).
     * 위치는 카메라 기준 오프셋으로 계산해 정점 좌표에 직접 더한다.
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
        Vec3 cam = McCompat.mainCamera(mc.gameRenderer).position();
        float anim = (System.currentTimeMillis() % 100000L) / 1000.0f;   // 텍스처 스크롤
        float r = (float) c.thickness;
        float h = (float) c.height;
        int peak = peakAlpha(c);
        for (Target t : TARGETS) {
            ItemEntity e = t.entity();
            if (e.isRemoved()) {
                continue;
            }
            int rgb = t.rgb();
            float dx = (float) (e.getX() - cam.x);
            float dy = (float) (e.getY() + BASE_Y - cam.y);
            float dz = (float) (e.getZ() - cam.z);
            collector.submitCustomGeometry(pose, beamType(),
                (p, vc) -> emitBeam(p, vc, dx, dy, dz, r, h, rgb, anim, peak));
        }
    }

    /**
     * 세로 기둥 4면. 각 면을 위·아래 두 띠로 나눠 <b>정점 알파</b>를 0 → 진하게 → 0 으로 준다.
     * GPU 가 정점 사이를 보간하므로 계단이 아니라 매끄러운 그러데이션이 된다.
     */
    private static void emitBeam(PoseStack.Pose p, VertexConsumer vc, float ox, float oy, float oz,
                                 float r, float h, int rgb, float scroll, int peak) {
        float mid = h * 0.5f;
        // 면마다 (x0,z0)→(x1,z1). 네 면이 기둥을 두른다. 좌표는 카메라 기준 오프셋을 더한 값.
        float[][] faces = {
            {ox - r, oz - r, ox - r, oz + r}, {ox - r, oz + r, ox + r, oz + r},
            {ox + r, oz + r, ox + r, oz - r}, {ox + r, oz - r, ox - r, oz - r},
        };
        for (float[] f : faces) {
            band(p, vc, f, oy, oy + mid, 0, peak, rgb, scroll);
            band(p, vc, f, oy + mid, oy + h, peak, 0, rgb, scroll);
        }
    }

    /** 진하기 설정 → 가운데 최대 알파. 낮추면 빔 전체가 옅어진다. */
    private static int peakAlpha(Config.Beam c) {
        return Math.max(20, Math.min(255, (int) Math.round(255 * Math.min(1.0, c.density))));
    }

    /** 한 띠(사각형). 아래 알파 a0 → 위 알파 a1. 양면으로 찍어 어느 쪽에서 봐도 보이게 한다. */
    private static void band(PoseStack.Pose p, VertexConsumer vc, float[] f,
                             float y0, float y1, int a0, int a1, int rgb, float scroll) {
        float v0 = y0 + scroll;
        float v1 = y1 + scroll;
        int c0 = (a0 << 24) | rgb;
        int c1 = (a1 << 24) | rgb;
        vertex(p, vc, f[0], y1, f[1], c1, 1.0f, v1);
        vertex(p, vc, f[0], y0, f[1], c0, 1.0f, v0);
        vertex(p, vc, f[2], y0, f[3], c0, 0.0f, v0);
        vertex(p, vc, f[2], y1, f[3], c1, 0.0f, v1);
        // 뒷면(감김 반대) — 컬링이 켜져 있어도 한쪽만 사라지지 않게.
        vertex(p, vc, f[2], y1, f[3], c1, 0.0f, v1);
        vertex(p, vc, f[2], y0, f[3], c0, 0.0f, v0);
        vertex(p, vc, f[0], y0, f[1], c0, 1.0f, v0);
        vertex(p, vc, f[0], y1, f[1], c1, 1.0f, v1);
    }

    /** 바닐라 빔이 정점을 찍는 순서 그대로(색 → UV → 오버레이 → 광원 → 법선). */
    private static void vertex(PoseStack.Pose p, VertexConsumer vc,
                               float x, float y, float z, int argb, float u, float v) {
        vc.addVertex(p, x, y, z)
            .setColor(argb)
            .setUv(u, v)
            .setOverlay(OverlayTexture.NO_OVERLAY)
            .setLight(FULL_BRIGHT)
            .setNormal(p, 0.0f, 1.0f, 0.0f);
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
                TARGETS.add(new Target(e, colorOf(c, e.getItem())));
            }
        }
    }

    private static void spawnParticles(Minecraft mc, Config.Beam c) {
        int perTick = Math.max(1, (int) Math.round(c.density));
        for (Target t : TARGETS) {
            ItemEntity e = t.entity();
            if (e.isRemoved()) {
                continue;   // 습득된 아이템은 다음 갱신 때 목록에서 빠진다
            }
            int rgb = t.rgb();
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
        // 26.2 에서 ChatFormatting 이 색을 안 들고 있다. TextColor 쪽 변환은 두 버전에 다 있다.
        TextColor col = fmt == null ? null : TextColor.fromLegacyFormat(fmt);
        return col == null ? 0xFFFFFF : col.getValue() & 0xFFFFFF;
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
            return TARGETS.get(0).entity();   // 목록은 가까운 순 정렬
        }
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        ItemEntity best = null;
        double bestDot = 0.99;   // 조준선에 거의 정확히 걸린 것만
        for (Target t : TARGETS) {
            ItemEntity e = t.entity();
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
