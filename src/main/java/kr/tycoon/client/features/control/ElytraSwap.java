package kr.tycoon.client.features.control;

import java.util.List;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.equipment.Equippable;

/**
 * 겉날개 ↔ 흉갑 맞바꾸기. 인벤토리에서 손으로 하는 클릭을 그대로 보낸다(서버 쪽 지원 불필요).
 * 겉날개를 입고 있으면 가장 좋은 흉갑으로, 그 외에는 가장 튼튼한 겉날개로 바꾼다.
 * 흉갑 칸이 비었는데 겉날개가 없으면 흉갑을 입는다.
 */
public final class ElytraSwap {

    /** 인벤토리 화면의 흉갑 칸(투구 다음). */
    private static final int CHEST_SLOT = InventoryMenu.ARMOR_SLOT_START + 1;

    private ElytraSwap() {
    }

    public static void swap() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gameMode == null || player.isSpectator()) {
            return;
        }
        InventoryMenu menu = player.inventoryMenu;
        // 다른 창이 열려 있거나 커서에 아이템을 들고 있으면 클릭이 엉뚱하게 먹는다.
        if (player.containerMenu != menu || !menu.getCarried().isEmpty()) {
            return;
        }

        ItemStack worn = player.getItemBySlot(EquipmentSlot.CHEST);
        List<ItemStack> items = player.getInventory().getNonEquipmentItems();
        int from;
        if (worn.has(DataComponents.GLIDER)) {
            from = best(items, ElytraSwap::chestplateScore);
        } else {
            from = best(items, ElytraSwap::elytraScore);
            if (from < 0 && worn.isEmpty()) {
                from = best(items, ElytraSwap::chestplateScore);
            }
        }
        if (from < 0) {
            player.sendOverlayMessage(Component.literal(worn.has(DataComponents.GLIDER)
                ? "인벤토리에 흉갑이 없습니다" : "인벤토리에 쓸 수 있는 겉날개가 없습니다"));
            return;
        }
        if (!worn.isEmpty() && !menu.getSlot(CHEST_SLOT).mayPickup(player)) {
            player.sendOverlayMessage(Component.literal("귀속 저주로 벗을 수 없습니다"));
            return;
        }
        for (int slot : ElytraSwapLogic.clicks(ElytraSwapLogic.menuSlot(from), !worn.isEmpty())) {
            mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.PICKUP, player);
        }
    }

    /** 점수가 가장 높은 칸의 인벤토리 번호. 음수 점수는 후보가 아니다. 없으면 -1. */
    private static int best(List<ItemStack> items, ToDoubleFunction<ItemStack> score) {
        int best = -1;
        double top = -1;
        for (int i = 0; i < items.size(); i++) {
            double s = score.applyAsDouble(items.get(i));
            if (s > top) {
                top = s;
                best = i;
            }
        }
        return best;
    }

    private static double elytraScore(ItemStack stack) {
        return LivingEntity.canGlideUsing(stack, EquipmentSlot.CHEST)
            ? stack.getMaxDamage() - stack.getDamageValue() : -1;
    }

    private static double chestplateScore(ItemStack stack) {
        Equippable equippable = stack.get(DataComponents.EQUIPPABLE);
        if (equippable == null || equippable.slot() != EquipmentSlot.CHEST
            || stack.has(DataComponents.GLIDER)) {
            return -1;
        }
        ItemAttributeModifiers mods =
            stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        return ElytraSwapLogic.armorScore(mods.compute(Attributes.ARMOR, 0, EquipmentSlot.CHEST),
            mods.compute(Attributes.ARMOR_TOUGHNESS, 0, EquipmentSlot.CHEST), stack.isEnchanted());
    }
}
