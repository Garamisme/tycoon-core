package kr.tycoon.client.features.visual;

import kr.tycoon.client.I18n;
import java.util.Map;
import java.util.WeakHashMap;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.advancements.DisplayInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.advancements.AdvancementWidget;
import net.minecraft.client.gui.screens.advancements.AdvancementsScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Vector2i;

/**
 * 발전과제 자세히 보기 (H30~H35). 발전과제를 클릭하면 조건 하나하나를 보여 주는 화면을 연다 —
 * 바닐라는 "12/50" 숫자만 보여 줘서 "모험의 시간"에서 어느 바이옴이 남았는지 알 수 없다.
 * 호버 때는 한 줄 안내만 띄운다(조건 50개를 툴팁으로 띄우면 화면을 다 가린다).
 *
 * <p>제목·진행도는 위젯의 private 필드라 생성자(H33)·{@code setProgress}(H30) 때 받아 둔다.
 * 클릭은 누른 자리와 뗀 자리가 같은 위젯일 때만 연다 — 끌어서 지도를 옮기는 동작과 구분.
 */
public final class AdvancementDetails {

    private static final String[] NAME_KINDS = {"biome", "entity", "item", "block", "effect", "enchantment"};
    private static final double CLICK_SLOP = 4.0; // 이보다 많이 움직였으면 지도 끌기

    /** 발전과제 화면 → 그 화면을 연 화면(일시정지 메뉴 등, 없으면 null). */
    private static final Map<AdvancementsScreen, Screen> OPENED_FROM = new WeakHashMap<>();
    private static final Map<AdvancementWidget, DisplayInfo> DISPLAY = new WeakHashMap<>();
    private static final Map<AdvancementWidget, AdvancementProgress> PROGRESS = new WeakHashMap<>();
    private static AdvancementWidget hovered;     // 이번 프레임 (H31 이 채움)
    private static AdvancementWidget lastHovered; // 직전 프레임 — 클릭 판정용
    private static AdvancementWidget pressed;
    private static double pressX;
    private static double pressY;

    private AdvancementDetails() {
    }

    /** H36 — {@code AdvancementsScreen.<init>(ClientAdvancements, Screen)} TAIL. */
    public static void onScreenCreate(AdvancementsScreen screen, Screen openedFrom) {
        OPENED_FROM.put(screen, openedFrom);
    }

    /**
     * 자세히 보기에서 돌아갈 때 <b>새</b> 발전과제 화면을 연다. 같은 객체로 돌아가면 안 된다 —
     * 화면을 떠날 때 {@code removed()} 가 발전과제 리스너를 떼는데, 26.x 의 {@code Screen.init(w,h)} 는
     * 두 번째부터 {@code init()} 을 건너뛰어 리스너가 다시 안 붙는다. 그러면 탭을 눌러도 선택만
     * 바뀌고 화면이 따라오지 않는다(실제로 그랬다). 선택 탭은 ClientAdvancements 가 들고 있어 유지된다.
     */
    static void back(Screen previous) {
        Minecraft mc = Minecraft.getInstance();
        if (previous instanceof AdvancementsScreen old && mc.getConnection() != null) {
            McCompat.setScreen(mc, new AdvancementsScreen(mc.getConnection().getAdvancements(), OPENED_FROM.get(old)));
        } else {
            McCompat.setScreen(mc, previous);
        }
    }

    /** H33 — {@code AdvancementWidget.<init>} TAIL. */
    public static void onCreate(AdvancementWidget widget, DisplayInfo display) {
        DISPLAY.put(widget, display);
    }

    /** H30 — {@code AdvancementWidget.setProgress} HEAD. */
    public static void onProgress(AdvancementWidget widget, AdvancementProgress progress) {
        PROGRESS.put(widget, progress);
    }

    /** H31 — {@code AdvancementWidget.extractHover} TAIL. */
    public static void onHover(AdvancementWidget widget) {
        hovered = widget;
    }

    /** H32 — {@code AdvancementsScreen.extractRenderState} TAIL. 호버 위젯에 한 줄 안내. */
    public static void onScreenRender(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        lastHovered = hovered;
        hovered = null; // 다음 프레임에 다시 올라가 있어야만 유효
        AdvancementProgress p = detailable(lastHovered);
        if (p == null) {
            return;
        }
        int done = count(p.getCompletedCriteria());
        int total = done + count(p.getRemainingCriteria());
        Component hint = Component.literal(I18n.tr("조건 ") + done + " / " + total + " · ")
            .withStyle(ChatFormatting.GOLD)
            .append(Component.literal(I18n.tr("클릭해서 자세히")).withStyle(ChatFormatting.YELLOW));
        // 커서 반대쪽 화면 아래에 붙인다 — 바닐라 호버 상자(커서 근처)를 가리지 않게.
        g.setTooltipForNextFrame(Minecraft.getInstance().font, java.util.List.of(hint.getVisualOrderText()),
            (sw, sh, x, y, tw, th) -> new Vector2i(x < sw / 2 ? sw - tw - 8 : 8, sh - th - 8),
            mouseX, mouseY, false);
    }

    /** H34 — {@code AdvancementsScreen.mouseClicked} RETURN. 누른 자리만 기억한다(결과는 그대로). */
    public static boolean onMouseClicked(boolean handled, MouseButtonEvent e) {
        pressed = e.button() == 0 ? lastHovered : null;
        pressX = e.x();
        pressY = e.y();
        return handled;
    }

    /** H35 — {@code AdvancementsScreen.mouseReleased} RETURN. 제자리 클릭이면 자세히 보기 화면. */
    public static boolean onMouseReleased(boolean handled, MouseButtonEvent e) {
        AdvancementWidget w = pressed;
        pressed = null;
        if (w == null || e.button() != 0 || w != lastHovered
                || Math.abs(e.x() - pressX) > CLICK_SLOP || Math.abs(e.y() - pressY) > CLICK_SLOP) {
            return handled;
        }
        AdvancementProgress p = detailable(w);
        DisplayInfo d = DISPLAY.get(w);
        if (p == null || d == null) {
            return handled;
        }
        Minecraft mc = Minecraft.getInstance();
        McCompat.setScreen(mc, new AdvancementDetailScreen(McCompat.screen(mc), d, p));
        return true;
    }

    /** 자세히 볼 만한(조건 2개 이상) 위젯의 진행도. 기능이 꺼져 있거나 아니면 null. */
    private static AdvancementProgress detailable(AdvancementWidget w) {
        if (w == null || !Config.get().visual.advancementDetails) {
            return null;
        }
        AdvancementProgress p = PROGRESS.get(w);
        return p != null && count(p.getCompletedCriteria()) + count(p.getRemainingCriteria()) > 1 ? p : null;
    }

    private static int count(Iterable<String> it) {
        int n = 0;
        for (String ignored : it) {
            n++;
        }
        return n;
    }

    /**
     * 조건 키를 사람이 읽는 이름으로. 바닐라 조건 키는 대부분 바이옴·엔티티·아이템 id
     * ({@code minecraft:plains}, {@code apple})라 번역 키가 있으면 그 이름, 없으면 키 그대로.
     */
    static Component displayName(String key) {
        Identifier id = Identifier.tryParse(key);
        if (id != null) {
            Language lang = Language.getInstance();
            String suffix = id.getNamespace() + "." + id.getPath().replace('/', '.');
            for (String kind : NAME_KINDS) {
                if (lang.has(kind + "." + suffix)) {
                    return Component.translatable(kind + "." + suffix);
                }
            }
            if ("minecraft".equals(id.getNamespace())) {
                return Component.literal(id.getPath()); // 번역 없는 바닐라 키(고양이 품종 등): 접두어만 뗀다
            }
        }
        return Component.literal(key);
    }
}
