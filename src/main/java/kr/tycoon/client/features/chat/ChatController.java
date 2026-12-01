package kr.tycoon.client.features.chat;

import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;

/**
 * 사용자 지정 채팅창 — <b>표시 계층 전용</b>.
 *
 * <p><b>전송 경로는 건드리지 않는다</b>(HANDOFF 규칙 9). 메시지 생성·서명·전송에 일절 개입하지
 * 않고, 이미 화면에 들어온 줄의 크기와 앞머리만 바꾼다.
 *
 * <p>크기는 절대 픽셀이 아니라 <b>바닐라 계산값에 곱하는 배율</b>이다 — 모듈을 끄면 곱이 사라져
 * 바닐라와 픽셀 단위로 같아지고, 해상도·GUI 스케일이 바뀌어도 바닐라 규칙을 그대로 따라간다.
 *
 * <p>배경·글자 불투명도는 바닐라에 이미 있는 설정(설정 &gt; 채팅)이라 여기서 중복해 만들지 않는다.
 */
public final class ChatController {

    /** 채팅창이 이 이하로 줄면 못 읽는다 — 배율을 잘못 줘도 사라지지는 않게. */
    private static final int MIN_WIDTH = 40;
    private static final int MIN_HEIGHT = 20;

    private ChatController() {
    }

    private static Config.Chat cfg() {
        return Config.get().chat;
    }

    public static boolean enabled() {
        return cfg().enabled;
    }

    /** 채팅 입력창이 열려 있는가 — 바닐라 {@code isChatFocused()} 와 같은 판정. */
    private static boolean focused() {
        Minecraft mc = Minecraft.getInstance();
        return mc != null && McCompat.screen(mc) instanceof ChatScreen;
    }

    public static int width(int vanilla) {
        if (!enabled()) {
            return vanilla;
        }
        return Math.max(MIN_WIDTH, (int) Math.round(vanilla * cfg().width));
    }

    public static int height(int vanilla) {
        if (!enabled()) {
            return vanilla;
        }
        double f = focused() ? cfg().heightFocused : cfg().heightUnfocused;
        return Math.max(MIN_HEIGHT, (int) Math.round(vanilla * f));
    }

    public static double scale(double vanilla) {
        if (!enabled()) {
            return vanilla;
        }
        return Math.max(0.1, vanilla * cfg().scale);
    }

    /** 화면에 들어가는 줄 앞에 시각을 붙인다. 저장·전송이 아니라 표시용 Component 만 바꾼다. */
    public static Component decorate(Component line) {
        Config.Chat c = cfg();
        if (line == null || !c.enabled || !c.timestamp) {
            return line;
        }
        return Component.empty()
            .append(Component.literal(ChatStamp.prefix(c.timeFormat)).withStyle(ChatFormatting.DARK_GRAY))
            .append(line);
    }

    /** 우리가 붙인 시각 앞머리를 뗀 원문. 귓속말 파서(H11)가 이걸 본다. */
    public static String undecorate(String text) {
        if (text == null || !cfg().enabled || !cfg().timestamp) {
            return text;
        }
        return ChatStamp.strip(text);
    }
}
