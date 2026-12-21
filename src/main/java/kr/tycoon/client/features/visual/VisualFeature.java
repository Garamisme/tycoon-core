package kr.tycoon.client.features.visual;

import kr.tycoon.client.I18n;
import java.util.ArrayList;
import java.util.List;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.hud.HudFeature;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;
import kr.tycoon.client.features.world.BeamFilterScreen;
import net.minecraft.client.Minecraft;

/**
 * 시각 카테고리 카드 전부. 떨어진 아이템 광선(world 패키지)도 여기 둔다 — 허브에서 글꼴 크기와
 * 어둠 효과 제거 사이에 보이던 자리를 그대로 지키려고(카드 순서 = 이 목록 순서).
 */
public final class VisualFeature implements Feature {

    private static final String[] TIME_MODES = {"고정 시각", "실시간 연동"};
    private static final String[] BEAM_STYLES = {"신호기 빔", "파티클"};
    private static final String[] HEALTH_TARGETS = {"몹", "플레이어", "둘 다"};
    private static final String[] BEAM_COLOR_MODES = {"아이템 등급 자동", "지정 색"};
    private static final String[] BEAM_FILTERS = {"전체", "화이트리스트", "블랙리스트"};

    @Override
    public String id() {
        return "visual";
    }

    @Override
    public List<ClientModule> modules() {
        List<ClientModule> out = new ArrayList<>();

        out.add(new ClientModule("brightness", I18n.tr("밝기 조절"),
            I18n.tr("토글 키로 추가 밝기 — 과한 밝기는 서버 지침을 확인하세요"), I18n.tr("시각"))
            .key(c -> c.keys.brightness)
            // 스위치가 곧 밝기 적용 on/off.
            .toggle(c -> BrightnessController.isActive(),
                (c, v) -> BrightnessController.setActive(v))
            .opts(() -> List.of(
                Opt.slider(I18n.tr("밝기 세기"), -150, 1000, 10,
                    () -> Config.get().brightness.level,
                    v -> Config.get().brightness.level = v,
                    () -> (Config.get().brightness.level > 0 ? "+" : "")
                        + Math.round(Config.get().brightness.level))
                    .usableWhen(BrightnessController::isActive))));

        out.add(new ClientModule("time", I18n.tr("사용자 지정 시간"),
            I18n.tr("내 화면의 시간대만 바꿉니다 — 서버 시간은 그대로 (서버 규정 확인 필요)"), I18n.tr("시각"))
            .key(c -> c.keys.timePreset)
            .toggle(c -> c.time.enabled, (c, v) -> c.time.enabled = v)
            .opts(() -> List.of(
                Opt.cycle(I18n.tr("모드"), TIME_MODES,
                    () -> Config.get().time.mode, v -> Config.get().time.mode = v),
                Opt.cycle(I18n.tr("프리셋"), CustomTimeController.PRESET_NAMES,
                    () -> Math.max(0, CustomTimeController.presetIndex()),
                    v -> {
                        Config.get().time.mode = 0;
                        Config.get().time.fixed = CustomTimeController.PRESET_TICKS[v];
                    }),
                Opt.slider(I18n.tr("고정 시각"), 0, 23999, 100,
                    () -> Config.get().time.fixed,
                    v -> {
                        Config.get().time.mode = 0;
                        Config.get().time.fixed = (int) Math.round(v);
                    },
                    CustomTimeController::display))));

        out.add(new ClientModule("font", I18n.tr("글꼴 크기"),
            I18n.tr("글꼴별로 크기를 조절합니다 — 큰 글꼴 때문에 서버 UI가 밀릴 때"), I18n.tr("시각"))
            .toggle(c -> c.font.enabled, (c, v) -> c.font.enabled = v)
            .opts(VisualFeature::fontOpts));

        out.add(new ClientModule("beam", I18n.tr("떨어진 아이템 광선"),
            I18n.tr("바닥에 떨어진 아이템 위로 색 광선을 띄웁니다 (바닐라 파티클)"), I18n.tr("시각"))
            .toggle(c -> c.beam.enabled, (c, v) -> c.beam.enabled = v)
            .opts(() -> {
                List<Opt> o = new ArrayList<>();
                o.add(Opt.cycle(I18n.tr("렌더 방식"), BEAM_STYLES,
                    () -> Config.get().beam.style, v -> Config.get().beam.style = v));
                o.add(Opt.slider(I18n.tr("높이"), 0.5, 10.0, 0.1,
                    () -> Config.get().beam.height, v -> Config.get().beam.height = v,
                    () -> String.format(I18n.tr("%.1f블록"), Config.get().beam.height)));
                o.add(Opt.slider(I18n.tr("굵기"), 0.01, 0.5, 0.01,
                    () -> Config.get().beam.thickness, v -> Config.get().beam.thickness = v,
                    () -> String.format("%.2f", Config.get().beam.thickness)));
                o.add(Opt.slider(I18n.tr("진하기"), 0.2, 4.0, 0.2,
                    () -> Config.get().beam.density, v -> Config.get().beam.density = v,
                    () -> String.format("%.1f", Config.get().beam.density)));
                o.add(Opt.cycle(I18n.tr("색상"), BEAM_COLOR_MODES,
                    () -> Config.get().beam.colorMode, v -> Config.get().beam.colorMode = v));
                o.add(Opt.color(I18n.tr("지정 색"), () -> Config.get().beam.color,
                    v -> Config.get().beam.color = v));
                o.add(Opt.cycle(I18n.tr("필터"), BEAM_FILTERS,
                    () -> Config.get().beam.filterMode, v -> Config.get().beam.filterMode = v));
                o.add(Opt.action(I18n.tr("필터 목록 편집"), () -> {
                    Minecraft mc = Minecraft.getInstance();
                    McCompat.setScreen(mc, new BeamFilterScreen(McCompat.screen(mc)));
                }));
                o.add(Opt.toggle(I18n.tr("아이템 이름 표시 (바라보거나 웅크릴 때)"),
                    () -> Config.get().hud.itemName.enabled,
                    v -> Config.get().hud.itemName.enabled = v));
                o.add(Opt.slider(I18n.tr("거리 컷오프"), 4, 96, 4,
                    () -> Config.get().beam.distance,
                    v -> Config.get().beam.distance = (int) Math.round(v),
                    () -> Config.get().beam.distance + I18n.tr("블록")));
                o.add(Opt.slider(I18n.tr("개수 상한"), 4, 256, 4,
                    () -> Config.get().beam.maxItems,
                    v -> Config.get().beam.maxItems = (int) Math.round(v),
                    () -> Config.get().beam.maxItems + I18n.tr("개")));
                o.add(Opt.action(I18n.tr("이름 위치·크기 조절"), HudFeature::openHudLayout));
                return o;
            }));

        out.add(new ClientModule("noDarkness", I18n.tr("어둠 효과 제거"),
            I18n.tr("워든·스컬크 비명체의 어둠 효과(화면 맥동·짙은 안개)를 지웁니다 — 서버 규정 확인"), I18n.tr("시각"))
            .toggle(c -> c.visual.noDarkness, (c, v) -> c.visual.noDarkness = v));

        out.add(new ClientModule("enchantColors", I18n.tr("인챈트 만렙 색상"),
            I18n.tr("아이템 설명의 인챈트 이름: 최대 레벨은 노랑, 그 외 초록 (저주는 빨강 그대로)"), I18n.tr("시각"))
            .toggle(c -> c.visual.enchantColors, (c, v) -> c.visual.enchantColors = v));

        out.add(new ClientModule("advancementDetails", I18n.tr("발전과제 자세히 보기"),
            I18n.tr("발전과제를 클릭하면 조건마다 완료/남음을 보여 줍니다 (예: 모험의 시간 남은 바이옴)"), I18n.tr("시각"))
            .toggle(c -> c.visual.advancementDetails, (c, v) -> c.visual.advancementDetails = v));

        out.add(new ClientModule("healthTag", I18n.tr("남은 체력 표시"),
            I18n.tr("엔티티 머리 위에 남은 체력을 띄웁니다 (서버 점수 줄이 있으면 그쪽 우선)"), I18n.tr("시각"))
            .toggle(c -> c.healthTag.enabled, (c, v) -> c.healthTag.enabled = v)
            .opts(() -> List.of(
                Opt.cycle(I18n.tr("대상"), HEALTH_TARGETS,
                    () -> Config.get().healthTag.target, v -> Config.get().healthTag.target = v),
                Opt.slider(I18n.tr("거리"), 4, 64, 4,
                    () -> Config.get().healthTag.distance,
                    v -> Config.get().healthTag.distance = (int) Math.round(v),
                    () -> Config.get().healthTag.distance + I18n.tr("블록")))));
        return out;
    }

    /**
     * 글꼴 목록은 <b>실행 중에 실제로 로드된 것</b>이라 고정 스키마로 못 적는다 — 모달을 열 때마다
     * 만든다. 크기 반영은 리소스를 다시 읽어야 하므로 [적용]을 따로 둔다(슬라이더마다 리로드하면
     * 게임이 멎는다).
     */
    private static List<Opt> fontOpts() {
        List<Opt> out = new ArrayList<>();
        for (String id : FontScaleController.knownFonts()) {
            out.add(Opt.slider(shortFontName(id),
                FontScaleController.min(), FontScaleController.max(), 0.05,
                () -> FontScaleController.scaleOf(id),
                v -> FontScaleController.setScale(id, v),
                () -> Math.round(FontScaleController.scaleOf(id) * 100.0) + "%"));
        }
        if (out.isEmpty()) {
            // 리소스를 한 번도 안 읽었을 리 없으니 사실상 안 오지만, 빈 모달은 막는다.
            out.add(Opt.action(I18n.tr("아직 인식된 글꼴이 없습니다"), () -> { }));
        }
        out.add(Opt.action(I18n.tr("적용 (리소스 다시 읽기)"), FontScaleController::applyNow));
        return out;
    }

    /** {@code minecraft:font.ttf} → {@code font.ttf}. 슬라이더 라벨이 넘치지 않게. */
    private static String shortFontName(String id) {
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(i + 1);
    }
}
