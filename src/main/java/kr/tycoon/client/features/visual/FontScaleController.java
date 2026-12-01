package kr.tycoon.client.features.visual;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import kr.tycoon.client.Config;
import kr.tycoon.client.CoreLog;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/**
 * 글꼴 크기 조절 — <b>리소스팩이 정한 ttf 크기에 글꼴별 배율을 곱한다.</b>
 *
 * <p>글꼴 크기는 리소스팩 안의 값({@code {"type":"ttf","size":9.0,...}})이라 인게임에서 바꿀
 * 방법이 없다. 그래서 그 값을 <b>만들어지는 순간</b> 가로챈다 — H24 가
 * {@code TrueTypeGlyphProviderDefinition} 생성자의 size 인자를 이 클래스로 통과시킨다.
 *
 * <p><b>왜 필요한가.</b> 글꼴마다 같은 pt 값에서도 실제 글자 크기가 제각각이다. 서버 커스텀 GUI 는
 * 글자 폭에 기대어 배치되므로, 큰 글꼴을 쓰면 UI 가 밀린다. 팩을 만들 때 글꼴마다 맞는 크기를
 * 미리 알 수 없으니 사용자가 인게임에서 맞추게 한다.
 *
 * <p><b>적용은 리소스 리로드가 필요하다</b>(생성자는 리소스를 읽을 때만 돈다). 슬라이더를 놓을
 * 때마다 리로드하면 게임이 멎으므로 허브의 <b>[적용]</b> 버튼에서 한 번만 한다.
 *
 * <p>⚠ 키는 글꼴 <b>파일 식별자</b>(예: {@code minecraft:font.ttf})다. 서로 다른 팩이 같은
 * 경로를 쓰면 하나로 취급된다 — 팩끼리 파일명이 겹치는 건 우리가 어쩌지 못한다.
 */
public final class FontScaleController {

    private static final double MIN = 0.5;
    private static final double MAX = 1.5;

    /** 이번 실행에서 실제로 본 글꼴들(설정 화면이 목록을 만들 때 쓴다). */
    private static final Set<String> seen = new LinkedHashSet<>();

    private FontScaleController() {
    }

    private static Config.Font cfg() {
        return Config.get().font;
    }

    /** H24 — 리소스팩이 지정한 크기에 배율을 적용한다. */
    public static float apply(float size, Identifier location) {
        String id = location == null ? "?" : location.toString();
        synchronized (seen) {
            seen.add(id);
        }
        if (!cfg().enabled) {
            return size;
        }
        double f = scaleOf(id);
        return f == 1.0 ? size : (float) (size * f);
    }

    /** 이 글꼴의 배율(설정에 없으면 1.0). */
    public static double scaleOf(String fontId) {
        Double v = cfg().scale.get(fontId);
        return v == null ? 1.0 : clamp(v);
    }

    public static void setScale(String fontId, double value) {
        double v = clamp(value);
        if (v == 1.0) {
            cfg().scale.remove(fontId);   // 기본값은 저장하지 않는다(설정 파일이 안 불어난다)
        } else {
            cfg().scale.put(fontId, v);
        }
    }

    /** 설정 화면에 보여줄 글꼴 목록 — 이번 실행에서 본 것 + 설정에 저장된 것. */
    public static List<String> knownFonts() {
        Set<String> all = new LinkedHashSet<>();
        synchronized (seen) {
            all.addAll(seen);
        }
        all.addAll(cfg().scale.keySet());
        return new ArrayList<>(all);
    }

    /** 배율을 실제 화면에 반영 — 글꼴은 리소스를 다시 읽을 때만 새로 구워진다. */
    public static void applyNow() {
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null) {
                CoreLog.info("font scale: 리소스 리로드 요청");
                mc.reloadResourcePacks();
            }
        } catch (Throwable t) {
            CoreLog.error("font reload failed", t);
        }
    }

    static double clamp(double v) {
        return v < MIN ? MIN : v > MAX ? MAX : v;
    }

    public static double min() {
        return MIN;
    }

    public static double max() {
        return MAX;
    }
}
