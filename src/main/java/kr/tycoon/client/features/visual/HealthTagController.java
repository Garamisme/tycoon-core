package kr.tycoon.client.features.visual;

import kr.tycoon.client.Config;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityAttachment;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * 머리 위 남은 체력 (H27). 새로 그리지 않는다 — 스코어보드 "이름 아래 점수" 줄
 * ({@link EntityRenderState#scoreText})을 채우면 바닐라가 이름표 자리에 그려 준다.
 * 서버가 그 줄을 이미 쓰고 있으면 건드리지 않는다.
 */
public final class HealthTagController {

    private HealthTagController() {
    }

    public static void apply(Entity entity, EntityRenderState state, float partialTick) {
        Config.HealthTag c = Config.get().healthTag;
        if (!c.enabled || !(entity instanceof LivingEntity living) || entity instanceof ArmorStand
                || state.scoreText != null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (entity == mc.player || mc.player == null || entity.isInvisibleTo(mc.player)) {
            return;
        }
        boolean player = entity instanceof Player;
        if (player ? c.target == 0 : c.target == 1) { // 0 몹 · 1 플레이어 · 2 둘 다
            return;
        }
        if (state.distanceToCameraSq > (double) c.distance * c.distance) {
            return;
        }
        float hp = living.getHealth();
        if (hp <= 0.0F) {
            return;
        }
        // 이름표가 안 보이는 몹은 바닐라가 위치를 비워 둔다 — 바닐라와 같은 호출로 채운다.
        if (state.nameTagAttachment == null) {
            Vec3 at = entity.getAttachments().getNullable(EntityAttachment.NAME_TAG, 0,
                entity.getYRot(partialTick));
            if (at == null) {
                return; // 위치 없이 scoreText 만 두면 바닐라 제출 경로가 null 을 받는다
            }
            state.nameTagAttachment = at;
        }
        state.scoreText = text(hp, living.getMaxHealth(), living.getAbsorptionAmount());
    }

    static Component text(float hp, float max, float absorption) {
        int cur = (int) Math.ceil(hp);
        int top = (int) Math.ceil(max);
        float ratio = max > 0.0F ? hp / max : 1.0F;
        ChatFormatting color = ratio > 0.5F ? ChatFormatting.GREEN
            : ratio > 0.25F ? ChatFormatting.YELLOW : ChatFormatting.RED;
        String s = "♥ " + cur + (absorption > 0.0F ? "+" + (int) Math.ceil(absorption) : "") + "/" + top;
        return Component.literal(s).withStyle(color);
    }
}
