package kr.dongleland.core.features.whisper;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import kr.dongleland.core.CoreLog;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * 바닐라 책 GUI({@code textures/gui/book.png}) 배경과 공용 상수·포맷 헬퍼. 두 책을 나란히 그리는
 * {@link WhisperScreen} 이 쓴다. blit 좌표/UV는 바닐라 {@code BookViewScreen} 실측값(192×192, 256 텍스처).
 */
final class WhisperBook {

    static final int W = 192;
    static final int H = 192;

    /** 페이지 안 글자 영역(스파인/페이지컬을 피해 좁게 — 글자 넘침 방지). */
    static final int INSET_X = 34;
    static final int CONTENT_WIDTH = 112;

    private WhisperBook() {
    }

    /** (x, y)를 좌상단으로 책 배경 1장을 그린다. 실패해도 나머지 렌더는 계속. */
    static void drawAt(GuiGraphicsExtractor graphics, int x, int y) {
        try {
            graphics.blit(RenderPipelines.GUI_TEXTURED, BookViewScreen.BOOK_LOCATION,
                x, y, 0f, 0f, W, H, 256, 256);
        } catch (Throwable t) {
            CoreLog.error("book background blit failed (continuing without it)", t);
        }
    }

    private static final DateTimeFormatter HHMM = DateTimeFormatter.ofPattern("HH:mm");

    static String hhmm(long millis) {
        return HHMM.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    /** 폭을 넘으면 말줄임(…)으로 자른다. */
    static String trimToWidth(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) {
            return s;
        }
        String ellipsis = "…";
        int limit = maxWidth - font.width(ellipsis);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            if (font.width(sb.toString() + s.charAt(i)) > limit) {
                break;
            }
            sb.append(s.charAt(i));
        }
        return sb + ellipsis;
    }
}
