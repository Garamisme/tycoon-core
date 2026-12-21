package kr.tycoon.client.features.hud;

import kr.tycoon.client.I18n;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import kr.tycoon.client.Config;
import kr.tycoon.client.McCompat;
import kr.tycoon.client.features.Feature;
import kr.tycoon.client.features.settings.ClientModule;
import kr.tycoon.client.features.settings.Opt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** 화면 위젯 전부. 위젯별 표본·예외 격리는 {@link Widgets} 안에서 한다. */
public final class HudFeature implements Feature {

    private static final String[] DIRECTION = {"세로", "가로"};
    private static final String[] SPEED_UNITS = {"블록/초", "km/h"};
    private static final String[] HELD_PRESETS = {"자유 배치", "조준선 아래", "핫바 위"};

    @Override
    public String id() {
        return "hud";
    }

    @Override
    public void tick(Minecraft mc) {
        Widgets.tick();   // 위젯 표본(시스템·속도·아이템 개수) — 렌더에서 측정하지 않으려고
    }

    @Override
    public void hud(GuiGraphicsExtractor graphics) {
        Widgets.renderAll(graphics);
    }

    @Override
    public List<ClientModule> modules() {
        List<ClientModule> out = new ArrayList<>();
        out.add(hud(I18n.tr("FPS 표시"), I18n.tr("초당 프레임을 HUD에 표시"), InfoElement.FPS));
        out.add(hud(I18n.tr("실시간 시계"), I18n.tr("현실 시각을 HUD에 표시"), InfoElement.CLOCK));
        out.add(hud(I18n.tr("인게임 시각"), I18n.tr("게임 내 시각과 낮/밤을 HUD에 표시"), InfoElement.GAME_TIME));
        out.add(hud(I18n.tr("핑 표시"), I18n.tr("서버 응답 시간(ms)을 HUD에 표시"), InfoElement.PING));
        out.add(hud(I18n.tr("시스템 표시"), I18n.tr("메모리 사용량과 CPU 부하를 HUD에 표시"), InfoElement.SYSTEM));
        out.add(hud(I18n.tr("물약 효과"), I18n.tr("적용 중인 물약 효과와 남은 시간을 표시 (바닐라 표시는 숨김)"),
            InfoElement.POTION));
        out.add(hud(I18n.tr("장비 내구도"),
            I18n.tr("투구·흉갑·각반·부츠의 아이콘과 남은 내구도를 HUD에 표시"), InfoElement.ARMOR));
        out.add(hud(I18n.tr("도구 내구도"),
            I18n.tr("오른손·왼손에 든 도구의 아이콘과 남은 내구도를 HUD에 표시"), InfoElement.TOOL));

        // 27칸 격자와 남은 슬롯·화살만 한 모듈. 내구도·물약은 각자 따로 켜고 끈다.
        out.add(new ClientModule("inventory", I18n.tr("인벤토리 HUD"),
            I18n.tr("인벤토리 27칸과 남은 슬롯·화살 수를 HUD에 표시"), I18n.tr("정보"))
            .key(c -> c.keys.invHold)
            .toggle(HudFeature::invAnyOn, HudFeature::invSetAll)
            .opts(HudFeature::inventoryOpts));

        out.add(hud(I18n.tr("이동 속도"), I18n.tr("수평 이동 속도를 HUD에 표시 (낙하 속도는 제외)"), InfoElement.SPEED)
            .opts(() -> withHudOpts(InfoElement.SPEED,
                Opt.cycle(I18n.tr("단위"), SPEED_UNITS,
                    () -> Config.get().hud.speed.unit, v -> Config.get().hud.speed.unit = v),
                Opt.slider(I18n.tr("소수 자릿수"), 0, 2, 1,
                    () -> Config.get().hud.speed.decimals,
                    v -> Config.get().hud.speed.decimals = (int) Math.round(v), null),
                Opt.toggle(I18n.tr("단위 표시"), () -> Config.get().hud.speed.showUnit,
                    v -> Config.get().hud.speed.showUnit = v))));

        out.add(hud(I18n.tr("아이템 개수"), I18n.tr("손에 든 아이템의 인벤토리 전체 합계를 표시"), InfoElement.HELD_COUNT)
            .opts(() -> withHudOpts(InfoElement.HELD_COUNT,
                Opt.cycle(I18n.tr("기본 위치"), HELD_PRESETS,
                    () -> Config.get().hud.heldCount.preset, HudFeature::applyHeldPreset),
                Opt.toggle(I18n.tr("증감 표시 (+64 / -32)"), () -> Config.get().hud.heldCount.showDelta,
                    v -> Config.get().hud.heldCount.showDelta = v))));

        out.add(new ClientModule("hud_keystrokes", I18n.tr("키입력 표시"),
            I18n.tr("WASD·스페이스·웅크리기·달리기·마우스(CPS)를 HUD에 표시"), I18n.tr("정보"))
            .toggle(c -> c.hud.keystrokes.enabled, (c, v) -> c.hud.keystrokes.enabled = v)
            .opts(() -> keystrokeOpts()));
        return out;
    }

    /** 현재 화면(허브)을 부모로 배치 화면을 연다 — 닫으면 열려 있던 모달까지 그대로 복귀. */
    public static void openHudLayout() {
        Minecraft mc = Minecraft.getInstance();
        McCompat.setScreen(mc, new HudLayoutScreen(McCompat.screen(mc)));
    }

    /** 위치 프리셋: 값 자체가 배치라 고르는 순간 좌표까지 옮긴다(자유 배치는 그대로 둔다). */
    private static void applyHeldPreset(int preset) {
        HudConfig.Held c = Config.get().hud.heldCount;
        c.preset = preset;
        if (preset == 1) {          // 조준선 아래
            c.x = 0.5;
            c.y = 0.55;
        } else if (preset == 2) {   // 핫바 위
            c.x = 0.5;
            c.y = 0.86;
        }
    }

    private static List<Opt> keystrokeOpts() {
        // 설정 초기화로 Config 인스턴스가 교체될 수 있으니 항상 살아 있는 값을 읽는다.
        Supplier<HudConfig.Keystrokes> c = () -> Config.get().hud.keystrokes;
        List<Opt> out = new ArrayList<>();
        out.add(Opt.toggle("WASD", () -> c.get().wasd, v -> c.get().wasd = v));
        out.add(Opt.toggle(I18n.tr("마우스 좌·우클릭"), () -> c.get().mouse, v -> c.get().mouse = v));
        out.add(Opt.toggle(I18n.tr("CPS 숫자"), () -> c.get().cps, v -> c.get().cps = v));
        out.add(Opt.toggle(I18n.tr("스페이스"), () -> c.get().space, v -> c.get().space = v));
        out.add(Opt.toggle(I18n.tr("웅크리기"), () -> c.get().sneak, v -> c.get().sneak = v));
        out.add(Opt.toggle(I18n.tr("달리기 (달리는 중 표시)"), () -> c.get().sprint, v -> c.get().sprint = v));
        out.add(Opt.color(I18n.tr("배경색"), () -> c.get().bgColor, v -> c.get().bgColor = v));
        out.add(Opt.color(I18n.tr("눌림색"), () -> c.get().pressColor, v -> c.get().pressColor = v));
        out.add(Opt.color(I18n.tr("글자색"), () -> c.get().textColor, v -> c.get().textColor = v));
        out.addAll(elemOpts(() -> Config.get().hud.keystrokes));
        return out;
    }

    // ── 인벤토리 묶음 ──────────────────────────────────────────────────────
    /** 묶음 요소(27칸 격자 · 남은 슬롯). 모듈 ON/OFF 는 둘을 한꺼번에 켜고 끈다. */
    private static List<HudConfig.Elem> invParts() {
        HudConfig h = Config.get().hud;
        return List.of(h.inventory, h.slots);
    }

    private static boolean invAnyOn(Config c) {
        return invParts().stream().anyMatch(e -> e.enabled);
    }

    private static void invSetAll(Config c, boolean on) {
        invParts().forEach(e -> e.enabled = on);
    }

    private static List<Opt> inventoryOpts() {
        List<Opt> out = new ArrayList<>();
        out.add(Opt.toggle(I18n.tr("인벤토리 27칸"),
            () -> Config.get().hud.inventory.enabled, v -> Config.get().hud.inventory.enabled = v));
        out.add(Opt.toggle(I18n.tr("남은 슬롯 · 화살 수"),
            () -> Config.get().hud.slots.enabled, v -> Config.get().hud.slots.enabled = v));
        out.add(Opt.toggle(I18n.tr("홀드 키 모드 (조작 설정에서 키 지정)"),
            () -> Config.get().hud.invHoldOnly, v -> Config.get().hud.invHoldOnly = v));
        // 묶음 공통값: 대표값(27칸)을 읽고 두 요소에 함께 쓴다. 개별 크기는 배치 화면 모서리 드래그로.
        // 배치(가로/세로) 선택은 두지 않는다 — 27칸은 실제 인벤토리와 같은 9열 고정이라야 읽힌다.
        out.add(Opt.slider(I18n.tr("글자 투명도"), 0.1, 1.0, 0.0,
            () -> Config.get().hud.inventory.opacity,
            v -> invParts().forEach(e -> e.opacity = HudUtil.clampOpacity(v)),
            () -> Math.round(HudUtil.clampOpacity(Config.get().hud.inventory.opacity) * 100.0) + "%"));
        out.add(Opt.toggle(I18n.tr("배경"),
            () -> Config.get().hud.inventory.bgEnabled,
            v -> invParts().forEach(e -> e.bgEnabled = v)));
        out.add(Opt.slider(I18n.tr("배경 투명도"), 0.0, 1.0, 0.0,
            () -> Config.get().hud.inventory.bgOpacity,
            v -> invParts().forEach(e -> e.bgOpacity = v),
            () -> Math.round(Config.get().hud.inventory.bgOpacity * 100.0) + "%"));
        out.add(Opt.action(I18n.tr("위치·크기 조절"), HudFeature::openHudLayout));
        return out;
    }

    /** 모듈 고유 항목 + HUD 요소 공통 항목(투명도·크기·방향·배치). */
    private static List<Opt> withHudOpts(InfoElement e, Opt... own) {
        List<Opt> out = new ArrayList<>(List.of(own));
        out.addAll(hudOpts(e));
        return out;
    }

    /** 정보 HUD 요소 모듈 — 표시 on/off 가 곧 모듈 on/off, 설정은 전부 공통 스키마. */
    private static ClientModule hud(String name, String desc, InfoElement e) {
        return new ClientModule(e.moduleId(), name, desc, I18n.tr("정보"))
            .toggle(c -> e.cfg().enabled, (c, v) -> e.cfg().enabled = v)
            .onEnable(() -> {
                // 기본 위치 규칙: 수치형은 왼쪽 위, 이미 있는 HUD 아래에 생성.
                if (e.autoStacks()) {
                    InfoHud.autoPlace(e);
                }
            })
            .opts(() -> hudOpts(e));
    }

    private static List<Opt> hudOpts(InfoElement e) {
        List<Opt> out = new ArrayList<>(elemOpts(e::cfg));
        if (e.supportsLayout()) {
            out.add(out.size() - 1, Opt.cycle(I18n.tr("방향"), DIRECTION,
                () -> e.cfg().horizontal ? 1 : 0, v -> e.cfg().horizontal = v == 1));
        }
        return out;
    }

    /**
     * 모든 HUD 위젯이 공유하는 항목 — 글자 투명도·배경·배경 투명도·배치 화면 열기.
     * 크기 슬라이더는 두지 않는다(배치 화면에서 모서리를 끄는 쪽이 결과를 보면서 맞출 수 있다).
     */
    private static List<Opt> elemOpts(Supplier<HudConfig.Elem> cfg) {
        List<Opt> out = new ArrayList<>();
        out.add(Opt.slider(I18n.tr("글자 투명도"), 0.1, 1.0, 0.0,
            () -> cfg.get().opacity, v -> cfg.get().opacity = HudUtil.clampOpacity(v),
            () -> Math.round(HudUtil.clampOpacity(cfg.get().opacity) * 100.0) + "%"));
        out.add(Opt.toggle(I18n.tr("배경"), () -> cfg.get().bgEnabled, v -> cfg.get().bgEnabled = v));
        out.add(Opt.slider(I18n.tr("배경 투명도"), 0.0, 1.0, 0.0,
            () -> cfg.get().bgOpacity, v -> cfg.get().bgOpacity = v,
            () -> Math.round(cfg.get().bgOpacity * 100.0) + "%"));
        out.add(Opt.action(I18n.tr("위치·크기 조절"), HudFeature::openHudLayout));
        return out;
    }
}
