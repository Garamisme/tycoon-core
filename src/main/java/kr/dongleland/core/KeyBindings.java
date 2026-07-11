package kr.dongleland.core;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.util.Arrays;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;

/**
 * 퀵메뉴(C)·셀프 카메라(Left Alt) 키를 바닐라 설정 화면(조작 설정)에 등록해 리바인딩 가능하게 한다.
 *
 * <p>agent는 Options 로드(options.txt) 이후에야 게임 스레드에 진입하므로, 바닐라의 키 저장에
 * 의존하지 않고 <b>우리 mod_config.json 에 바인딩을 영속화</b>한다: 등록 시 config 값을 적용하고,
 * 매 틱 변경을 감지해 config에 반영한다.
 */
public final class KeyBindings {

    private static KeyMapping quickmenu;
    private static KeyMapping photoToggle;
    private static String lastQuickmenuSave = "";
    private static String lastPhotoSave = "";
    private static boolean registered = false;

    private KeyBindings() {
    }

    /** H2(클라 틱)에서 매 틱 호출: 최초 1회 등록 + 리바인드 변경 감지·저장. */
    public static void tick(Minecraft mc) {
        try {
            if (!registered) {
                register(mc);
                return;
            }
            // 설정 화면에서 리바인드되면 config에 반영 (재기동 후에도 유지)
            String q = quickmenu.saveString();
            if (!q.equals(lastQuickmenuSave)) {
                lastQuickmenuSave = q;
                Config c = Config.get();
                c.keys.quickmenu = q;
                c.save();
            }
            String p = photoToggle.saveString();
            if (!p.equals(lastPhotoSave)) {
                lastPhotoSave = p;
                Config c = Config.get();
                c.keys.photoToggle = p;
                c.save();
            }
        } catch (Throwable t) {
            CoreLog.error("KeyBindings.tick failed", t);
        }
    }

    private static void register(Minecraft mc) {
        registered = true; // 실패해도 재시도 폭주 방지 (폴백: config 키 직접 비교)
        try {
            quickmenu = new KeyMapping("동글랜드: 퀵메뉴", 67, KeyMapping.Category.MISC); // C
            photoToggle = new KeyMapping("동글랜드: 셀프 카메라", 342, KeyMapping.Category.MISC); // LEFT_ALT

            applySaved(quickmenu, Config.get().keys.quickmenu);
            applySaved(photoToggle, Config.get().keys.photoToggle);
            lastQuickmenuSave = quickmenu.saveString();
            lastPhotoSave = photoToggle.saveString();

            // Options.keyMappings(final 인스턴스 필드) 배열을 확장 배열로 교체 → 설정 화면에 노출
            Field field = mc.options.getClass().getField("keyMappings");
            field.setAccessible(true);
            KeyMapping[] current = (KeyMapping[]) field.get(mc.options);
            KeyMapping[] extended = Arrays.copyOf(current, current.length + 2);
            extended[current.length] = quickmenu;
            extended[current.length + 1] = photoToggle;
            field.set(mc.options, extended);
            CoreLog.info("key bindings registered in vanilla controls (quickmenu, photoToggle)");
        } catch (Throwable t) {
            quickmenu = null;
            photoToggle = null;
            CoreLog.error("key binding registration failed; falling back to config keys", t);
        }
    }

    private static void applySaved(KeyMapping mapping, String saved) {
        try {
            if (saved != null && !saved.isBlank()) {
                mapping.setKey(InputConstants.getKey(saved));
            }
        } catch (Throwable ignored) {
            // 형식이 다르면 기본 키 유지
        }
    }

    /** H1에서 사용: 등록됐으면 바닐라 매핑으로, 아니면 config 키코드로 판정. */
    public static boolean matchesQuickmenu(KeyEvent event) {
        KeyMapping m = quickmenu;
        if (m != null) {
            return m.matches(event);
        }
        return event.key() == Hooks.quickmenuGlfwKey();
    }

    public static boolean matchesPhotoToggle(KeyEvent event) {
        KeyMapping m = photoToggle;
        if (m != null) {
            return m.matches(event);
        }
        return event.key() == Hooks.photoToggleGlfwKey();
    }
}
