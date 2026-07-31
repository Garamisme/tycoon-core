package kr.dongleland.core.features.hud;

import net.minecraft.world.item.ItemStack;

/** HUD 한 줄 — 아이템 아이콘(없으면 null) + 글자 + 글자 RGB(0xFFFFFF = 기본 흰색). */
public record HudRow(ItemStack icon, String text, int rgb) {

    private static final int DEFAULT_RGB = 0xFFFFFF;

    public HudRow(ItemStack icon, String text) {
        this(icon, text, DEFAULT_RGB);
    }

    /** 글자만 있는 줄. */
    public static HudRow of(String text) {
        return new HudRow(null, text, DEFAULT_RGB);
    }
}
